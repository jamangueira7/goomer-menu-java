package com.goomer.menu.auth.domain;

import com.goomer.menu.shared.domain.ValidationException;

public class InvalidResetTokenException extends ValidationException {
  private static final long serialVersionUID = 1L;

  public InvalidResetTokenException() {
    super("Token de redefinição inválido, já usado ou vencido.", "token");
  }
}
