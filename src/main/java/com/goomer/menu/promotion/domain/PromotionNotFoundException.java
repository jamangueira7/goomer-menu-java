package com.goomer.menu.promotion.domain;

import com.goomer.menu.shared.domain.NotFoundException;

public class PromotionNotFoundException extends NotFoundException {
  private static final long serialVersionUID = 1L;

  public PromotionNotFoundException(long id) {
    super("Promoção " + id + " não encontrada.");
  }
}
