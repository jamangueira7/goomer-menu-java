package com.goomer.menu.promotion.application;

import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.domain.PromotionNotFoundException;
import com.goomer.menu.promotion.domain.PromotionRepository;

public final class GetPromotionUseCase {
  private final PromotionRepository promotions;

  public GetPromotionUseCase(PromotionRepository promotions) {
    this.promotions = promotions;
  }

  public PromotionOutput execute(long restaurantId, long id) {
    return promotions
        .find(restaurantId, id)
        .map(PromotionOutput::of)
        .orElseThrow(() -> new PromotionNotFoundException(id));
  }
}
