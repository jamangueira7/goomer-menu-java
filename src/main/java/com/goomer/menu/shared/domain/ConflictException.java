package com.goomer.menu.shared.domain;

/** Estado conflitante, como janelas de promoção sobrepostas ou e-mail repetido (HTTP 409). */
public class ConflictException extends DomainException {
  private static final long serialVersionUID = 1L;

  public ConflictException(String message) {
    super(message);
  }

  public ConflictException(String message, Throwable cause) {
    super(message, cause);
  }
}
