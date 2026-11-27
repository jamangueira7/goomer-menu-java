package com.goomer.menu.user.infrastructure;

import com.goomer.menu.user.application.PasswordHasher;
import com.goomer.menu.user.domain.Password;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/**
 * Argon2id pelo {@code Argon2PasswordEncoder} do Spring Security, com os parâmetros recomendados
 * desde o Spring Security 5.8 (16 MiB, 2 passadas, 1 linha).
 */
public final class Argon2idPasswordHasher implements PasswordHasher {
  private final Argon2PasswordEncoder encoder =
      Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();

  @Override
  public String hash(Password password) {
    return encoder.encode(password.plain());
  }

  @Override
  public boolean verify(String plain, String hash) {
    // Hash corrompido ou de outro formato: o encoder registra um aviso e devolve false.
    return hash != null && encoder.matches(plain, hash);
  }
}
