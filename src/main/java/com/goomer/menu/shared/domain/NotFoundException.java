package com.goomer.menu.shared.domain;

/** Recurso inexistente ou de outro restaurante (HTTP 404, para não revelar que existe). */
public class NotFoundException extends DomainException {
  private static final long serialVersionUID = 1L;

  public NotFoundException(String message) {
    super(message);
  }
}
