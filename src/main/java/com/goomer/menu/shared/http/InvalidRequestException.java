package com.goomer.menu.shared.http;

import java.util.Map;

/** Dados da requisição fora do formato (query string): 422 "Dados inválidos." com cada campo. */
public class InvalidRequestException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final transient Map<String, String> errors;

  public InvalidRequestException(Map<String, String> errors) {
    super("Dados inválidos.");
    this.errors = Map.copyOf(errors);
  }

  public Map<String, String> errors() {
    return errors;
  }
}
