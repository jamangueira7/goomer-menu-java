package com.goomer.menu.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.auth.application.ResetTokens;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.auth.infrastructure.JdbcAuthStores;
import com.goomer.menu.auth.infrastructure.JwtAccessTokens;
import com.goomer.menu.auth.infrastructure.SmtpMailer;
import com.goomer.menu.shared.application.UnauthenticatedException;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.TestDatabase;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.Password;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserErrors.EmailAlreadyTakenException;
import com.goomer.menu.user.infrastructure.Argon2idPasswordHasher;
import com.goomer.menu.user.infrastructure.JdbcUserRepository;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Repositórios de usuários e de autenticação no Postgres, Argon2id, JWT e SMTP de verdade. */
class UserAndAuthRepositoryTest {
  private JdbcClient jdbc;
  private JdbcUserRepository users;

  @BeforeEach
  void setUp() {
    jdbc = TestDatabase.reset();
    users = new JdbcUserRepository(jdbc);
  }

  private User user(long restaurant, String email) {
    User created =
        User.register(users.nextId(), restaurant, "Pessoa", Email.fromString(email), "hash");
    users.save(created);
    return created;
  }

  @Test
  void cumpreOContratoDoRepositorioDeUsuarios() {
    User ana = user(1, "ana@bar.com");
    user(2, "bia@rest.com");

    assertThat(users.findByEmail(Email.fromString("ANA@bar.com")).orElseThrow().id())
        .isEqualTo(ana.id());
    assertThat(users.find(1, ana.id())).isPresent();
    assertThat(users.find(2, ana.id())).isEmpty();
    assertThat(users.ofRestaurant(1)).hasSize(1);

    ana.changePassword("novo-hash");
    users.save(ana);
    assertThat(users.findById(ana.id()).orElseThrow().passwordHash()).isEqualTo("novo-hash");
    users.delete(ana.id());
    assertThat(users.findById(ana.id())).isEmpty();
  }

  @Test
  void oBancoGaranteOEmailUnico() {
    user(1, "ana@bar.com");

    assertThatThrownBy(() -> user(2, "ana@bar.com")).isInstanceOf(EmailAlreadyTakenException.class);
  }

  @Test
  void tokensGuardamSoOHashEOLimiteContaPorEmailEPorIp() {
    JdbcAuthStores stores = new JdbcAuthStores(jdbc);
    User ana = user(1, "ana@bar.com");
    Instant now = Instant.parse("2026-12-02T12:00:00Z");

    stores.save(PasswordResetToken.issue(ana.id(), ResetTokens.hash("abc"), now));
    PasswordResetToken found = stores.findByHash(ResetTokens.hash("abc")).orElseThrow();
    assertThat(found.isUsableAt(Instant.parse("2026-12-02T12:29:00Z"))).isTrue();
    assertThat(found.expiresAt()).isEqualTo(Instant.parse("2026-12-02T12:30:00Z"));
    assertThat(
            TestDatabase.count(
                "SELECT count(*) FROM password_reset_tokens WHERE token_hash = 'abc'"))
        .isZero();

    stores.invalidateOpenTokensOf(ana.id(), now);
    assertThat(stores.findByHash(ResetTokens.hash("abc")).orElseThrow().isUsableAt(now)).isFalse();
    assertThat(stores.findByHash("nada")).isEmpty();

    stores.record("ana@bar.com", "10.0.0.1", now);
    stores.record("ana@bar.com", "10.0.0.2", Instant.parse("2026-12-02T11:40:00Z"));
    Instant since = Instant.parse("2026-12-02T11:45:00Z");
    assertThat(stores.countByEmailSince("ana@bar.com", since)).isEqualTo(1);
    assertThat(stores.countByIpSince("10.0.0.1", since)).isEqualTo(1);
  }

  @Test
  void argon2idDeVerdade() {
    Argon2idPasswordHasher hasher = new Argon2idPasswordHasher();
    String hash = hasher.hash(Password.fromString("senha-forte"));

    assertThat(hash).startsWith("$argon2id$");
    assertThat(hasher.verify("senha-forte", hash)).isTrue();
    assertThat(hasher.verify("errada", hash)).isFalse();
    assertThat(hasher.verify("qualquer", "hash-corrompido")).isFalse();
    assertThat(hasher.verify("qualquer", null)).isFalse();
  }

  @Test
  void jwtHs256LevaUsuarioERestauranteEVenceEm1Hora() {
    FixedClock clock = new FixedClock("2026-12-02T12:00:00Z");
    JwtAccessTokens jwt = new JwtAccessTokens("s".repeat(32), clock);
    String token = jwt.issue(5, 1, "ana@bar.com");

    assertThat(jwt.verify(token)).isEqualTo(new AuthContext(5, 1, "ana@bar.com"));
    assertThatThrownBy(() -> jwt.verify(token + "x")).isInstanceOf(UnauthenticatedException.class);
    assertThatThrownBy(() -> new JwtAccessTokens("o".repeat(32), clock).verify(token))
        .isInstanceOf(UnauthenticatedException.class);
    clock.advanceMinutes(61);
    assertThatThrownBy(() -> jwt.verify(token)).hasMessage("Token inválido ou vencido.");
    assertThatThrownBy(() -> new JwtAccessTokens("curto", clock))
        .hasMessageContaining("32 caracteres");
  }

  @Test
  void falhaDeSmtpVaiParaOLogSemExcecao() {
    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost("127.0.0.1");
    sender.setPort(1);
    SmtpMailer mailer = new SmtpMailer(sender, "Goomer <no-reply@goomer.local>");

    assertThatCode(() -> mailer.sendPasswordReset("ana@bar.com", "Ana", "http://x/?token=1"))
        .doesNotThrowAnyException();
  }
}
