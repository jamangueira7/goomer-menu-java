package com.goomer.menu.user.application;

import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserErrors.CannotDeleteSelfException;
import com.goomer.menu.user.domain.UserErrors.UserNotFoundException;
import com.goomer.menu.user.domain.UserRepository;

/** Remove um usuário do restaurante; ninguém remove a si mesmo. O log dele continua. */
public final class DeleteUserUseCase {
  private final UserRepository users;
  private final Auditor auditor;

  public DeleteUserUseCase(UserRepository users, Auditor auditor) {
    this.users = users;
    this.auditor = auditor;
  }

  public void execute(Actor actor, long id) {
    if (id == actor.userId()) {
      throw new CannotDeleteSelfException();
    }
    auditor.run(
        actor,
        () -> {
          User user =
              users.find(actor.restaurantId(), id).orElseThrow(() -> new UserNotFoundException(id));
          users.delete(user.id());
          return Audit.audited(
              null,
              "user.deleted",
              Audit.EntityType.USER,
              id,
              Audit.onlyBefore(CreateUserUseCase.summary(user)));
        });
  }
}
