package com.goomer.menu.auth.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * Pedido de redefinição de senha. Guarda só o hash SHA-256 do token; vale 30 minutos e uma única
 * vez.
 */
public final class PasswordResetToken {
  public static final Duration TTL = Duration.ofMinutes(30);

  private final String tokenHash;
  private final long userId;
  private final Instant expiresAt;
  private Instant usedAt;

  private PasswordResetToken(String tokenHash, long userId, Instant expiresAt, Instant usedAt) {
    this.tokenHash = tokenHash;
    this.userId = userId;
    this.expiresAt = expiresAt;
    this.usedAt = usedAt;
  }

  /** O hash vem pronto da aplicação: o domínio não depende de biblioteca de criptografia. */
  public static PasswordResetToken issue(long userId, String tokenHash, Instant now) {
    return new PasswordResetToken(tokenHash, userId, now.plus(TTL), null);
  }

  public static PasswordResetToken restore(
      String tokenHash, long userId, Instant expiresAt, Instant usedAt) {
    return new PasswordResetToken(tokenHash, userId, expiresAt, usedAt);
  }

  public boolean isUsableAt(Instant now) {
    return usedAt == null && now.isBefore(expiresAt);
  }

  public void consume(Instant now) {
    if (!isUsableAt(now)) {
      throw new InvalidResetTokenException();
    }
    usedAt = now;
  }

  public String tokenHash() {
    return tokenHash;
  }

  public long userId() {
    return userId;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  /** Quando foi usado, ou {@code null}. */
  public Instant usedAt() {
    return usedAt;
  }
}
