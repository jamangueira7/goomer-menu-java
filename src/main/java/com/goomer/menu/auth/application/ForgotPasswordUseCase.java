package com.goomer.menu.auth.application;

import com.goomer.menu.auth.application.AuthPorts.Mailer;
import com.goomer.menu.auth.application.AuthPorts.ResetRequestThrottle;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.auth.domain.PasswordResetTokenRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.application.TooManyRequestsException;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Envia o link de redefinição. A resposta é a mesma exista ou não o e-mail; o limite vale para
 * ambos.
 */
public final class ForgotPasswordUseCase {
  public static final int MAX_REQUESTS = 5;
  public static final Duration WINDOW = Duration.ofMinutes(15);

  private final UserRepository users;
  private final PasswordResetTokenRepository tokens;
  private final ResetRequestThrottle throttle;
  private final Mailer mailer;
  private final Clock clock;
  private final Auditor auditor;
  private final String resetUrl;

  public ForgotPasswordUseCase(
      UserRepository users,
      PasswordResetTokenRepository tokens,
      ResetRequestThrottle throttle,
      Mailer mailer,
      Clock clock,
      Auditor auditor,
      String resetUrl) {
    this.users = users;
    this.tokens = tokens;
    this.throttle = throttle;
    this.mailer = mailer;
    this.clock = clock;
    this.auditor = auditor;
    this.resetUrl = resetUrl;
  }

  public void execute(String email, String ip) {
    Email address = Email.fromString(email);
    Instant now = clock.now();
    Instant since = now.minus(WINDOW);
    if (throttle.countByEmailSince(address.value(), since) >= MAX_REQUESTS
        || throttle.countByIpSince(ip, since) >= MAX_REQUESTS) {
      throw new TooManyRequestsException(
          "Muitos pedidos de recuperação. Tente de novo em alguns minutos.", WINDOW.toSeconds());
    }
    throttle.record(address.value(), ip, now);
    Optional<User> found = users.findByEmail(address);
    if (found.isEmpty()) {
      return; // sem usuário a quem atribuir: não há log (o limite continua contando)
    }
    User user = found.get();
    String plain = ResetTokens.generate();
    auditor.run(
        selfActor(user, ip),
        () -> {
          tokens.invalidateOpenTokensOf(user.id(), now);
          tokens.save(PasswordResetToken.issue(user.id(), ResetTokens.hash(plain), now));
          return passwordAudit("auth.password_reset_requested", user);
        });
    // O e-mail sai depois do commit: se o SMTP falhar, o token e o log continuam gravados.
    String separator = resetUrl.contains("?") ? "&" : "?";
    mailer.sendPasswordReset(
        user.email().value(), user.name(), resetUrl + separator + "token=" + plain);
  }

  /** Nas rotas sem token, quem age é o próprio dono da conta. */
  static Actor selfActor(User user, String ip) {
    return new Actor(user.id(), user.email().value(), user.restaurantId(), ip);
  }

  static Audit.Audited<Void> passwordAudit(String action, User user) {
    return Audit.audited(null, action, Audit.EntityType.USER, user.id(), Map.of());
  }
}
