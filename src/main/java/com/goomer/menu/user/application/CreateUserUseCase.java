package com.goomer.menu.user.application;

import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.Password;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserErrors.EmailAlreadyTakenException;
import com.goomer.menu.user.domain.UserRepository;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cadastra um usuário no restaurante. Pela rota, o ator é quem está logado; no seed e no
 * create-admin não há ninguém logado, então o próprio usuário criado assina a entrada do log.
 */
public final class CreateUserUseCase {
  private final UserRepository users;
  private final PasswordHasher hasher;
  private final Auditor auditor;

  public CreateUserUseCase(UserRepository users, PasswordHasher hasher, Auditor auditor) {
    this.users = users;
    this.hasher = hasher;
    this.auditor = auditor;
  }

  public record NewUser(String name, String email, String password) {}

  /** Sem ninguém logado (seed e create-admin). */
  public UserOutput execute(long restaurantId, NewUser input) {
    return execute(restaurantId, input, null);
  }

  public UserOutput execute(long restaurantId, NewUser input, Actor actor) {
    Email email = Email.fromString(input.email());
    String passwordHash = hasher.hash(Password.fromString(input.password()));
    long id = users.nextId();
    Actor signer = actor != null ? actor : new Actor(id, email.value(), restaurantId, null);
    return auditor.run(
        signer,
        () -> {
          if (users.findByEmail(email).isPresent()) {
            throw new EmailAlreadyTakenException(email);
          }
          User user = User.register(id, restaurantId, input.name(), email, passwordHash);
          users.save(user);
          return Audit.audited(
              UserOutput.of(user),
              "user.created",
              Audit.EntityType.USER,
              id,
              Audit.onlyAfter(summary(user)));
        });
  }

  static Map<String, Object> summary(User user) {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("name", user.name());
    fields.put("email", user.email().value());
    return fields;
  }
}
