package com.goomer.menu.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/** Token de redefinição: 32 bytes aleatórios no e-mail, só o SHA-256 dele no banco. */
public final class ResetTokens {
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int BYTES = 32;

  private ResetTokens() {}

  /** 64 caracteres hexadecimais. */
  public static String generate() {
    byte[] bytes = new byte[BYTES];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** SHA-256 em hexadecimal: é o que vai para o banco, nunca o token em texto puro. */
  public static String hash(String plain) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(plain.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("Todo JDK traz SHA-256.", impossible);
    }
  }
}
