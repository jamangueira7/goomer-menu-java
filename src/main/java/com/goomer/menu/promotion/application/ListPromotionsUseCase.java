package com.goomer.menu.promotion.application;

import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.domain.PromotionRepository;
import java.util.List;

public final class ListPromotionsUseCase {
  private final PromotionRepository promotions;

  public ListPromotionsUseCase(PromotionRepository promotions) {
    this.promotions = promotions;
  }

  /** Promoções do restaurante; com {@code productId}, só as daquele produto. */
  public List<PromotionOutput> execute(long restaurantId, Long productId) {
    return promotions.ofRestaurant(restaurantId, productId).stream()
        .map(PromotionOutput::of)
        .toList();
  }
}
