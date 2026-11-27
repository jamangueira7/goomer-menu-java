package com.goomer.menu.promotion.application;

import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductNotFoundException;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.domain.PromotionRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;

/** Cria a promoção de um produto do restaurante; 409 se a janela cruza com outra promoção. */
public final class CreatePromotionUseCase {
  private final ProductRepository products;
  private final PromotionRepository promotions;
  private final Auditor auditor;

  public CreatePromotionUseCase(
      ProductRepository products, PromotionRepository promotions, Auditor auditor) {
    this.products = products;
    this.promotions = promotions;
    this.auditor = auditor;
  }

  public PromotionOutput execute(Actor actor, long productId, PromotionData data) {
    return auditor.run(
        actor,
        () -> {
          Product product =
              products
                  .find(actor.restaurantId(), productId)
                  .orElseThrow(() -> new ProductNotFoundException(productId));
          Promotion promotion =
              Promotion.create(promotions.nextId(), product.id(), data.toChanges(product));
          promotion.assertNoOverlapWith(promotions.ofProduct(product.id()));
          promotions.save(promotion);
          PromotionOutput result = PromotionOutput.of(promotion);
          return Audit.audited(
              result,
              "promotion.created",
              Audit.EntityType.PROMOTION,
              result.id(),
              Audit.onlyAfter(result.snapshot()));
        });
  }
}
