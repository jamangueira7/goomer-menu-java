package com.goomer.menu.auth.application;

import com.goomer.menu.auth.application.AuthPorts.AccessTokens;
import com.goomer.menu.shared.application.UnauthenticatedException;
import com.goomer.menu.shared.domain.ValidationException;
import com.goomer.menu.user.application.PasswordHasher;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserRepository;
import java.util.Optional;

/** Troca e-mail e senha por um JWT de 1 hora; qualquer falha é o mesmo 401. */
public final class LoginUseCase {
  private final UserRepository users;
  private final PasswordHasher hasher;
  private final AccessTokens tokens;

  public LoginUseCase(UserRepository users, PasswordHasher hasher, AccessTokens tokens) {
    this.users = users;
    this.hasher = hasher;
    this.tokens = tokens;
  }

  public record LoginOutput(String accessToken, String tokenType, long expiresIn) {}

  public LoginOutput execute(String email, String password) {
    Optional<User> user;
    try {
      user = users.findByEmail(Email.fromString(email));
    } catch (ValidationException malformed) {
      user = Optional.empty();
    }
    if (user.isEmpty() || !hasher.verify(password, user.get().passwordHash())) {
      throw new UnauthenticatedException("E-mail ou senha inválidos.");
    }
    User found = user.get();
    return new LoginOutput(
        tokens.issue(found.id(), found.restaurantId(), found.email().value()),
        "Bearer",
        AccessTokens.TTL_SECONDS);
  }
}
