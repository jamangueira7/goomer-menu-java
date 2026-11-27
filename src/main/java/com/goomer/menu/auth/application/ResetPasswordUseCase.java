package com.goomer.menu.auth.application;

import com.goomer.menu.auth.domain.InvalidResetTokenException;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.auth.domain.PasswordResetTokenRepository;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.user.application.PasswordHasher;
import com.goomer.menu.user.domain.Password;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserRepository;
import java.time.Instant;

/**
 * Troca a senha com o token do e-mail. JWTs já emitidos continuam valendo até vencer (no máximo 1
 * hora).
 */
public final class ResetPasswordUseCase {
  private final UserRepository users;
  private final PasswordResetTokenRepository tokens;
  private final PasswordHasher hasher;
  private final Clock clock;
  private final Auditor auditor;

  public ResetPasswordUseCase(
      UserRepository users,
      PasswordResetTokenRepository tokens,
      PasswordHasher hasher,
      Clock clock,
      Auditor auditor) {
    this.users = users;
    this.tokens = tokens;
    this.hasher = hasher;
    this.clock = clock;
    this.auditor = auditor;
  }

  /**
   * @param ip IP da requisição, ou {@code null}
   */
  public void execute(String plainToken, String newPassword, String ip) {
    Password password = Password.fromString(newPassword);
    Instant now = clock.now();
    PasswordResetToken token =
        tokens
            .findByHash(ResetTokens.hash(plainToken))
            .orElseThrow(InvalidResetTokenException::new);
    token.consume(now);
    User user = users.findById(token.userId()).orElseThrow(InvalidResetTokenException::new);
    String passwordHash = hasher.hash(password);
    auditor.run(
        ForgotPasswordUseCase.selfActor(user, ip),
        () -> {
          user.changePassword(passwordHash);
          users.save(user);
          tokens.save(token);
          return ForgotPasswordUseCase.passwordAudit("auth.password_reset", user);
        });
  }
}
