package com.goomer.menu.auth.http;

import static com.goomer.menu.shared.http.HttpKit.REQUIRED;

import com.goomer.menu.auth.application.ForgotPasswordUseCase;
import com.goomer.menu.auth.application.LoginUseCase;
import com.goomer.menu.auth.application.LoginUseCase.LoginOutput;
import com.goomer.menu.auth.application.ResetPasswordUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Rotas sem token: servem justamente a quem ainda não tem um. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação")
public class AuthController {
  private final LoginUseCase login;
  private final ForgotPasswordUseCase forgotPassword;
  private final ResetPasswordUseCase resetPassword;

  public AuthController(
      LoginUseCase login,
      ForgotPasswordUseCase forgotPassword,
      ResetPasswordUseCase resetPassword) {
    this.login = login;
    this.forgotPassword = forgotPassword;
    this.resetPassword = resetPassword;
  }

  public record LoginBody(
      @NotNull(message = REQUIRED) String email, @NotNull(message = REQUIRED) String password) {}

  public record ForgotBody(@NotNull(message = REQUIRED) String email) {}

  /**
   * Token do link do e-mail e a nova senha.
   *
   * @param token valor de token= do link do e-mail
   * @param password nova senha, com pelo menos 8 caracteres
   */
  public record ResetBody(
      @NotNull(message = REQUIRED) String token, @NotNull(message = REQUIRED) String password) {}

  @PostMapping("/login")
  @Operation(summary = "Troca e-mail e senha por um JWT de 1 hora")
  public LoginOutput login(@Valid @RequestBody LoginBody body) {
    return login.execute(body.email(), body.password());
  }

  @PostMapping("/forgot-password")
  @Operation(summary = "Envia o link de redefinição (responde sempre 202)")
  public ResponseEntity<Map<String, String>> forgotPassword(
      @Valid @RequestBody ForgotBody body, HttpServletRequest request) {
    forgotPassword.execute(body.email(), request.getRemoteAddr());
    return ResponseEntity.accepted()
        .body(
            Map.of(
                "message",
                "Se o e-mail estiver cadastrado, você vai receber um link para redefinir a senha."));
  }

  @PostMapping("/reset-password")
  @Operation(summary = "Define a nova senha com o token do e-mail")
  public ResponseEntity<Void> resetPassword(
      @Valid @RequestBody ResetBody body, HttpServletRequest request) {
    resetPassword.execute(body.token(), body.password(), request.getRemoteAddr());
    return ResponseEntity.noContent().build();
  }
}
