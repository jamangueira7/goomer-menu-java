package com.goomer.menu.unit.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.auth.domain.InvalidResetTokenException;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.menu.domain.RestaurantNotFoundException;
import com.goomer.menu.user.domain.Email;
import com.goomer.menu.user.domain.Password;
import com.goomer.menu.user.domain.User;
import com.goomer.menu.user.domain.UserErrors.CannotDeleteSelfException;
import com.goomer.menu.user.domain.UserErrors.EmailAlreadyTakenException;
import com.goomer.menu.user.domain.UserErrors.UserNotFoundException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserDomainTest {

  @Test
  void emailNormalizaEValida() {
    assertThat(Email.fromString("  Ana@Bar.COM ").value()).isEqualTo("ana@bar.com");
    assertThatThrownBy(() -> Email.fromString("sem-arroba")).hasMessage("E-mail inválido.");
    assertThatThrownBy(() -> Email.fromString("a@b")).hasMessage("E-mail inválido.");
    assertThatThrownBy(() -> Email.fromString("a".repeat(250) + "@bar.com"))
        .hasMessage("E-mail inválido.");
    assertThatThrownBy(() -> Email.fromString(null)).hasMessage("E-mail inválido.");
  }

  @Test
  void senhaTemDe8A128CaracteresENaoSeMostra() {
    Password password = Password.fromString("segredo123");

    assertThat(password.plain()).isEqualTo("segredo123");
    assertThat(password).hasToString("***");
    assertThat(String.valueOf(password)).doesNotContain("segredo123");
    assertThatThrownBy(() -> Password.fromString("1234567")).hasMessageContaining("mínimo 8");
    assertThatThrownBy(() -> Password.fromString(null)).hasMessageContaining("mínimo 8");
    assertThatThrownBy(() -> Password.fromString("x".repeat(129)))
        .hasMessageContaining("máximo 128");
  }

  @Test
  void usuarioCadastraComNomeAparadoETrocaASenha() {
    User user = User.register(1, 1, " Ana ", Email.fromString("ana@bar.com"), "hash-1");
    user.changePassword("hash-2");

    assertThat(user.name()).isEqualTo("Ana");
    assertThat(user.passwordHash()).isEqualTo("hash-2");
    assertThat(user.restaurantId()).isEqualTo(1);
    assertThatThrownBy(() -> User.register(1, 1, " ", Email.fromString("ana@bar.com"), "h"))
        .hasMessageContaining("nome é obrigatório");
    assertThatThrownBy(() -> User.register(1, 1, null, Email.fromString("ana@bar.com"), "h"))
        .hasMessageContaining("nome é obrigatório");
    assertThatThrownBy(
            () -> User.register(1, 1, "x".repeat(121), Email.fromString("ana@bar.com"), "h"))
        .hasMessageContaining("120 caracteres");
    assertThat(User.restore(2, 1, "Bia", Email.fromString("bia@bar.com"), "h").id()).isEqualTo(2);
  }

  @Test
  void errosDeDominioComMensagensClaras() {
    assertThat(new UserNotFoundException(9)).hasMessage("Usuário 9 não encontrado.");
    assertThat(new EmailAlreadyTakenException(Email.fromString("ana@bar.com")))
        .hasMessageContaining("ana@bar.com");
    assertThat(new CannotDeleteSelfException().field()).isEqualTo("id");
    assertThat(new RestaurantNotFoundException(99)).hasMessage("Restaurante 99 não encontrado.");
  }

  @Test
  void tokenDeRedefinicaoVale30MinutosEUmaUnicaVez() {
    Instant now = Instant.parse("2026-12-02T12:00:00Z");
    PasswordResetToken token = PasswordResetToken.issue(1, "hash", now);

    assertThat(token.expiresAt()).isEqualTo(Instant.parse("2026-12-02T12:30:00Z"));
    assertThat(token.tokenHash()).isEqualTo("hash");
    assertThat(token.userId()).isEqualTo(1);
    assertThat(token.isUsableAt(Instant.parse("2026-12-02T12:29:59Z"))).isTrue();
    assertThat(token.isUsableAt(Instant.parse("2026-12-02T12:30:00Z"))).isFalse();

    token.consume(now);
    assertThat(token.usedAt()).isEqualTo(now);
    assertThatThrownBy(() -> token.consume(now)).isInstanceOf(InvalidResetTokenException.class);
    assertThat(PasswordResetToken.restore("h", 1, now, null).isUsableAt(now)).isFalse();
  }
}
