package com.goomer.menu.shared.domain;

/** Dado que viola uma regra de negócio (HTTP 422), com o campo que causou o erro, se houver. */
public class ValidationException extends DomainException {
  private static final long serialVersionUID = 1L;

  private final String field;

  public ValidationException(String message) {
    this(message, null);
  }

  public ValidationException(String message, String field) {
    super(message);
    this.field = field;
  }

  /** Campo do erro ou {@code null}. */
  public String field() {
    return field;
  }
}
