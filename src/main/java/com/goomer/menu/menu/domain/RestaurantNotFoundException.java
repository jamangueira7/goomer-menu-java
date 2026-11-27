package com.goomer.menu.menu.domain;

import com.goomer.menu.shared.domain.NotFoundException;

public class RestaurantNotFoundException extends NotFoundException {
  private static final long serialVersionUID = 1L;

  public RestaurantNotFoundException(long id) {
    super("Restaurante " + id + " não encontrado.");
  }
}
