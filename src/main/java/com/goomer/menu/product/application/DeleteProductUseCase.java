package com.goomer.menu.product.application;

import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.promotion.domain.PromotionRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import java.util.Map;

/**
 * Exclui o produto; as promoções dele saem junto (ON DELETE CASCADE no banco), e o log conta
 * quantas.
 */
public final class DeleteProductUseCase {
  private final ProductRepository products;
  private final PromotionRepository promotions;
  private final Auditor auditor;

  public DeleteProductUseCase(
      ProductRepository products, PromotionRepository promotions, Auditor auditor) {
    this.products = products;
    this.promotions = promotions;
    this.auditor = auditor;
  }

  public void execute(Actor actor, long id) {
    auditor.run(
        actor,
        () -> {
          Product product = ProductDtos.findOrFail(products, actor.restaurantId(), id);
          int promotionsDeleted = promotions.ofProduct(id).size();
          products.delete(actor.restaurantId(), id);
          Map<String, Object> before = ProductOutput.of(product).snapshot();
          before.put("promotionsDeleted", promotionsDeleted);
          return Audit.audited(
              null, "product.deleted", Audit.EntityType.PRODUCT, id, Audit.onlyBefore(before));
        });
  }
}
