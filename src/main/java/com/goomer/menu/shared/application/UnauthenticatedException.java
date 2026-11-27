package com.goomer.menu.shared.application;

/** Credenciais ou token inválidos, ausentes ou vencidos (HTTP 401). */
public class UnauthenticatedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public UnauthenticatedException(String message) {
    super(message);
  }
}
