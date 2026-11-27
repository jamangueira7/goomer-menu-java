package com.goomer.menu.promotion.application;

import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.domain.PromotionNotFoundException;
import com.goomer.menu.promotion.domain.PromotionRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import java.util.Map;

/** Troca descrição, preço e janelas; o preço é revalidado contra o preço atual do produto. */
public final class UpdatePromotionUseCase {
  private final ProductRepository products;
  private final PromotionRepository promotions;
  private final Auditor auditor;

  public UpdatePromotionUseCase(
      ProductRepository products, PromotionRepository promotions, Auditor auditor) {
    this.products = products;
    this.promotions = promotions;
    this.auditor = auditor;
  }

  public PromotionOutput execute(Actor actor, long id, PromotionData data) {
    return auditor.run(
        actor,
        () -> {
          Promotion promotion =
              promotions
                  .find(actor.restaurantId(), id)
                  .orElseThrow(() -> new PromotionNotFoundException(id));
          Product product =
              products
                  .find(actor.restaurantId(), promotion.productId())
                  .orElseThrow(() -> new PromotionNotFoundException(id));
          Map<String, Object> before = PromotionOutput.of(promotion).snapshot();
          promotion.update(data.toChanges(product));
          promotion.assertNoOverlapWith(promotions.ofProduct(product.id()));
          promotions.save(promotion);
          PromotionOutput result = PromotionOutput.of(promotion);
          return Audit.audited(
              result,
              "promotion.updated",
              Audit.EntityType.PROMOTION,
              id,
              Audit.changedFields(before, result.snapshot()));
        });
  }
}
