package com.goomer.menu.shared.domain;

/** Base de todos os erros de regra de negócio. A camada HTTP traduz cada subtipo num status. */
public abstract class DomainException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  protected DomainException(String message) {
    super(message);
  }

  protected DomainException(String message, Throwable cause) {
    super(message, cause);
  }
}
