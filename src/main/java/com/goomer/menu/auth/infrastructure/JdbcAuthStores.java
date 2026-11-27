package com.goomer.menu.auth.infrastructure;

import com.goomer.menu.auth.application.AuthPorts.ResetRequestThrottle;
import com.goomer.menu.auth.domain.PasswordResetToken;
import com.goomer.menu.auth.domain.PasswordResetTokenRepository;
import com.goomer.menu.shared.infrastructure.Sql;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Tokens de redefinição (só o hash) e o registro de pedidos para o limite de 429. */
public final class JdbcAuthStores implements PasswordResetTokenRepository, ResetRequestThrottle {
  private final JdbcClient jdbc;

  public JdbcAuthStores(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(PasswordResetToken token) {
    jdbc.sql(
            """
            INSERT INTO password_reset_tokens (user_id, token_hash, expires_at, used_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (token_hash) DO UPDATE SET used_at = EXCLUDED.used_at
            """)
        .params(
            token.userId(),
            token.tokenHash(),
            Sql.timestamp(token.expiresAt()),
            Sql.timestamp(token.usedAt()))
        .update();
  }

  @Override
  public Optional<PasswordResetToken> findByHash(String tokenHash) {
    return jdbc.sql(
            "SELECT token_hash, user_id, expires_at, used_at FROM password_reset_tokens"
                + " WHERE token_hash = ?")
        .param(tokenHash)
        .query(
            (row, rowNum) ->
                PasswordResetToken.restore(
                    row.getString("token_hash"),
                    row.getLong("user_id"),
                    Sql.instant(row, "expires_at"),
                    Sql.instant(row, "used_at")))
        .optional();
  }

  @Override
  public void invalidateOpenTokensOf(long userId, Instant now) {
    jdbc.sql("UPDATE password_reset_tokens SET used_at = ? WHERE user_id = ? AND used_at IS NULL")
        .params(Sql.timestamp(now), userId)
        .update();
  }

  @Override
  public long countByEmailSince(String email, Instant since) {
    return jdbc.sql(
            "SELECT count(*) FROM password_reset_requests WHERE email = ? AND requested_at > ?")
        .params(email, Sql.timestamp(since))
        .query(Long.class)
        .single();
  }

  @Override
  public long countByIpSince(String ip, Instant since) {
    return jdbc.sql(
            "SELECT count(*) FROM password_reset_requests WHERE ip = ? AND requested_at > ?")
        .params(ip, Sql.timestamp(since))
        .query(Long.class)
        .single();
  }

  @Override
  public void record(String email, String ip, Instant at) {
    jdbc.sql("INSERT INTO password_reset_requests (email, ip, requested_at) VALUES (?, ?, ?)")
        .params(email, ip, Sql.timestamp(at))
        .update();
  }
}
