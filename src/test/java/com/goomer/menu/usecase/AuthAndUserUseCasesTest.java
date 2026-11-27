package com.goomer.menu.usecase;

import static com.goomer.menu.support.Fixtures.actor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.auth.application.ForgotPasswordUseCase;
import com.goomer.menu.auth.application.LoginUseCase;
import com.goomer.menu.auth.application.LoginUseCase.LoginOutput;
import com.goomer.menu.auth.application.ResetPasswordUseCase;
import com.goomer.menu.auth.application.ResetTokens;
import com.goomer.menu.auth.domain.InvalidResetTokenException;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.TooManyRequestsException;
import com.goomer.menu.shared.application.UnauthenticatedException;
import com.goomer.menu.shared.domain.ValidationException;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.InMemory;
import com.goomer.menu.user.application.CreateUserUseCase;
import com.goomer.menu.user.application.CreateUserUseCase.NewUser;
import com.goomer.menu.user.application.DeleteUserUseCase;
import com.goomer.menu.user.application.ListUsersUseCase;
import com.goomer.menu.user.application.UserOutput;
import com.goomer.menu.user.domain.UserErrors.CannotDeleteSelfException;
import com.goomer.menu.user.domain.UserErrors.EmailAlreadyTakenException;
import com.goomer.menu.user.domain.UserErrors.UserNotFoundException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthAndUserUseCasesTest {
  private InMemory.Users users;
  private InMemory.AuthFakes fakes;
  private FixedClock clock;
  private InMemory.FakeHasher hasher;
  private InMemory.AuditTrail audit;
  private long adminId;

  @BeforeEach
  void setUp() {
    users = new InMemory.Users();
    fakes = new InMemory.AuthFakes();
    clock = new FixedClock();
    hasher = new InMemory.FakeHasher();
    audit = new InMemory.AuditTrail(clock);
    adminId =
        createUser().execute(1, new NewUser("Admin", "Admin@BarDoJoao.com", "goomer123")).id();
  }

  private CreateUserUseCase createUser() {
    return new CreateUserUseCase(users, hasher, audit.auditor());
  }

  private ForgotPasswordUseCase forgot() {
    return forgot("http://localhost:8092/reset-password");
  }

  private ForgotPasswordUseCase forgot(String url) {
    return new ForgotPasswordUseCase(users, fakes, fakes, fakes, clock, audit.auditor(), url);
  }

  private ResetPasswordUseCase reset() {
    return new ResetPasswordUseCase(users, fakes, hasher, clock, audit.auditor());
  }

  private LoginUseCase login() {
    return new LoginUseCase(users, hasher, fakes);
  }

  @Test
  void loginDevolveTokenComUsuarioERestaurante() {
    LoginOutput result = login().execute("admin@bardojoao.com", "goomer123");

    assertThat(result)
        .isEqualTo(new LoginOutput("token-" + adminId + "-1-admin@bardojoao.com", "Bearer", 3600));
    assertThat(fakes.verify(result.accessToken()))
        .isEqualTo(new AuthContext(adminId, 1, "admin@bardojoao.com"));
  }

  @Test
  void falhasDeLoginSao401InclusiveEmailMalFormado() {
    assertThatThrownBy(() -> login().execute("admin@bardojoao.com", "errada"))
        .isInstanceOf(UnauthenticatedException.class);
    assertThatThrownBy(() -> login().execute("ninguem@bardojoao.com", "goomer123"))
        .hasMessage("E-mail ou senha inválidos.");
    assertThatThrownBy(() -> login().execute("sem-arroba", "goomer123"))
        .isInstanceOf(UnauthenticatedException.class);
    assertThatThrownBy(() -> fakes.verify("lixo")).isInstanceOf(UnauthenticatedException.class);
  }

  @Test
  void usuariosFicamNoRestauranteEOEmailEUnico() {
    UserOutput bia =
        createUser().execute(1, new NewUser("Bia", "bia@bardojoao.com", "senha-da-bia"));
    createUser().execute(2, new NewUser("Caio", "caio@izakaya.jp", "senha-do-caio"));

    assertThat(bia).isEqualTo(new UserOutput(bia.id(), 1, "Bia", "bia@bardojoao.com"));
    assertThat(new ListUsersUseCase(users).execute(1)).hasSize(2);
    assertThatThrownBy(
            () -> createUser().execute(2, new NewUser("Bia", "BIA@bardojoao.com", "outra-senha")))
        .isInstanceOf(EmailAlreadyTakenException.class);
    assertThatThrownBy(() -> createUser().execute(1, new NewUser("X", "x@bar.com", "123")))
        .isInstanceOf(ValidationException.class);
  }

  @Test
  void regrasDeExclusaoDeUsuario() {
    DeleteUserUseCase remove = new DeleteUserUseCase(users, audit.auditor());
    UserOutput bia =
        createUser().execute(1, new NewUser("Bia", "bia@bardojoao.com", "senha-da-bia"));
    Actor admin = actor(1, adminId);

    assertThatThrownBy(() -> remove.execute(admin, adminId))
        .isInstanceOf(CannotDeleteSelfException.class);
    assertThatThrownBy(() -> remove.execute(actor(2, 99), bia.id()))
        .isInstanceOf(UserNotFoundException.class);
    remove.execute(admin, bia.id());
    assertThatThrownBy(() -> remove.execute(admin, bia.id()))
        .isInstanceOf(UserNotFoundException.class);
    assertThat(audit.last().actor()).isEqualTo(admin);
    assertThat(audit.last().action()).isEqualTo("user.deleted");
    assertThat(audit.last().entityId()).isEqualTo(bia.id());
    assertThat(audit.last().changes())
        .isEqualTo(Map.of("before", Map.of("name", "Bia", "email", "bia@bardojoao.com")));
  }

  @Test
  void esqueciASenhaERedefinicao() {
    forgot().execute("admin@bardojoao.com", "10.0.0.1");

    assertThat(fakes.sent).hasSize(1);
    assertThat(fakes.sent.get(0).link())
        .matches("^http://localhost:8092/reset-password\\?token=[a-f0-9]{64}$");
    assertThat(fakes.sent.get(0).name()).isEqualTo("Admin");
    String token = fakes.lastToken();
    assertThat(fakes.tokens).doesNotContainKey(token); // só o hash fica guardado
    assertThat(fakes.tokens).containsKey(ResetTokens.hash(token));

    assertThatThrownBy(() -> reset().execute(token, "curta", null))
        .isInstanceOf(ValidationException.class);
    reset().execute(token, "senha-nova-123", null);
    assertThatThrownBy(() -> reset().execute(token, "outra-senha-123", null))
        .isInstanceOf(InvalidResetTokenException.class);
    assertThatThrownBy(() -> login().execute("admin@bardojoao.com", "goomer123"))
        .isInstanceOf(UnauthenticatedException.class);
    assertThat(login().execute("admin@bardojoao.com", "senha-nova-123").tokenType())
        .isEqualTo("Bearer");
  }

  @Test
  void linkQueJaTemQueryStringGanhaEComercialToken() {
    forgot("http://front/reset?from=email").execute("admin@bardojoao.com", "10.0.0.1");

    assertThat(fakes.sent.get(0).link()).contains("?from=email&token=");
  }

  @Test
  void emailDesconhecidoNaoEnviaNadaMasContaParaOLimite() {
    forgot().execute("ninguem@bardojoao.com", "10.0.0.1");

    assertThat(fakes.sent).isEmpty();
    assertThat(fakes.requests).hasSize(1);
  }

  @Test
  void novoPedidoInvalidaOTokenAnterior() {
    forgot().execute("admin@bardojoao.com", "10.0.0.1");
    String first = fakes.lastToken();
    forgot().execute("admin@bardojoao.com", "10.0.0.1");

    assertThatThrownBy(() -> reset().execute(first, "senha-nova-123", null))
        .isInstanceOf(InvalidResetTokenException.class);
    assertThatCode(() -> reset().execute(fakes.lastToken(), "senha-nova-123", null))
        .doesNotThrowAnyException();
  }

  @Test
  void tokenVencidoDesconhecidoOuDeUsuarioRemovidoERecusado() {
    forgot().execute("admin@bardojoao.com", "10.0.0.1");
    String token = fakes.lastToken();
    clock.advanceMinutes(31);

    assertThatThrownBy(() -> reset().execute(token, "senha-nova-123", null))
        .isInstanceOf(InvalidResetTokenException.class);
    assertThatThrownBy(() -> reset().execute("desconhecido", "senha-nova-123", null))
        .isInstanceOf(InvalidResetTokenException.class);

    fakes.save(PasswordResetToken.issue(999, ResetTokens.hash("orfao"), clock.now()));
    assertThatThrownBy(() -> reset().execute("orfao", "senha-nova-123", null))
        .isInstanceOf(InvalidResetTokenException.class);
  }

  @Test
  void limiteDe5PedidosPorEmailEPorIpEm15Minutos() {
    for (int i = 0; i < 5; i++) {
      forgot().execute("admin@bardojoao.com", "10.0.0." + i);
    }
    assertThatThrownBy(() -> forgot().execute("admin@bardojoao.com", "10.9.9.9"))
        .isInstanceOf(TooManyRequestsException.class);

    for (int i = 0; i < 5; i++) {
      forgot().execute("x" + i + "@bardojoao.com", "10.1.1.1");
    }
    assertThatThrownBy(() -> forgot().execute("y@bardojoao.com", "10.1.1.1"))
        .isInstanceOfSatisfying(
            TooManyRequestsException.class, e -> assertThat(e.retryAfterSeconds()).isEqualTo(900));

    clock.advanceMinutes(16);
    assertThatCode(() -> forgot().execute("admin@bardojoao.com", "10.1.1.1"))
        .doesNotThrowAnyException();
  }

  @Test
  void tokensDeRedefinicaoTem64CaracteresEOHashEDeterministico() {
    assertThat(ResetTokens.generate()).matches("[a-f0-9]{64}").isNotEqualTo(ResetTokens.generate());
    assertThat(ResetTokens.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
