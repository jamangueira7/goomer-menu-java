package com.goomer.menu.user.domain;

import com.goomer.menu.shared.domain.Text;
import com.goomer.menu.shared.domain.ValidationException;

/** Senha em texto puro, só em memória: no mínimo 8 caracteres, e só é guardada como hash. */
public record Password(String plain) {
  public static final int MIN_LENGTH = 8;
  public static final int MAX_LENGTH = 128;

  public Password {
    int length = plain == null ? 0 : Text.length(plain);
    if (length < MIN_LENGTH) {
      throw new ValidationException("A senha precisa ter no mínimo 8 caracteres.", "password");
    }
    if (length > MAX_LENGTH) {
      throw new ValidationException("A senha tem no máximo 128 caracteres.", "password");
    }
  }

  public static Password fromString(String plain) {
    return new Password(plain);
  }

  /** Evita que a senha apareça em logs e em mensagens de erro. */
  @Override
  public String toString() {
    return "***";
  }
}
