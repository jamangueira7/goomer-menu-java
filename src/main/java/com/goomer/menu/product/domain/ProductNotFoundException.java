package com.goomer.menu.product.domain;

import com.goomer.menu.shared.domain.NotFoundException;

public class ProductNotFoundException extends NotFoundException {
  private static final long serialVersionUID = 1L;

  public ProductNotFoundException(long id) {
    super("Produto " + id + " não encontrado.");
  }
}
