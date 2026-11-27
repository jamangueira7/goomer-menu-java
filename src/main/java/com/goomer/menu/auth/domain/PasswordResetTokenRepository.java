package com.goomer.menu.auth.domain;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository {
  /** Grava um token novo ou o uso de um existente (pelo hash). */
  void save(PasswordResetToken token);

  Optional<PasswordResetToken> findByHash(String tokenHash);

  /** Um novo pedido invalida os anteriores ainda não usados. */
  void invalidateOpenTokensOf(long userId, Instant now);
}
