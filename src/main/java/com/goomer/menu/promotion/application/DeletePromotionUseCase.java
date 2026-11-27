package com.goomer.menu.promotion.application;

import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.domain.PromotionNotFoundException;
import com.goomer.menu.promotion.domain.PromotionRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;

public final class DeletePromotionUseCase {
  private final PromotionRepository promotions;
  private final Auditor auditor;

  public DeletePromotionUseCase(PromotionRepository promotions, Auditor auditor) {
    this.promotions = promotions;
    this.auditor = auditor;
  }

  public void execute(Actor actor, long id) {
    auditor.run(
        actor,
        () -> {
          Promotion promotion =
              promotions
                  .find(actor.restaurantId(), id)
                  .orElseThrow(() -> new PromotionNotFoundException(id));
          promotions.delete(promotion.id());
          return Audit.audited(
              null,
              "promotion.deleted",
              Audit.EntityType.PROMOTION,
              id,
              Audit.onlyBefore(PromotionOutput.of(promotion).snapshot()));
        });
  }
}
