package com.goomer.menu.auth.application;

import java.time.Instant;

/** Portas da autenticação; as implementações ficam na infraestrutura. */
public final class AuthPorts {
  private AuthPorts() {}

  /**
   * Quem está chamando: o restaurante das rotas protegidas vem sempre daqui, nunca da URL.
   *
   * @param email cópia do e-mail no token, para o log de auditoria não precisar de outra consulta
   */
  public record AuthContext(long userId, long restaurantId, String email) {}

  /** Emissão e verificação do token de acesso (JWT HS256 na infraestrutura). */
  public interface AccessTokens {
    long TTL_SECONDS = 3600;
    String CLAIM_RESTAURANT = "rid";
    String CLAIM_EMAIL = "email";

    String issue(long userId, long restaurantId, String email);

    /** Lança {@code UnauthenticatedException} se o token for inválido ou estiver vencido. */
    AuthContext verify(String token);
  }

  /**
   * Envio de e-mail. A implementação registra falhas de SMTP no log e não lança exceção, para que
   * forgot-password continue respondendo 202.
   */
  @FunctionalInterface
  public interface Mailer {
    void sendPasswordReset(String toEmail, String toName, String resetLink);
  }

  /** Registro dos pedidos de recuperação, para o limite por e-mail e por IP. */
  public interface ResetRequestThrottle {
    long countByEmailSince(String email, Instant since);

    long countByIpSince(String ip, Instant since);

    void record(String email, String ip, Instant at);
  }
}
