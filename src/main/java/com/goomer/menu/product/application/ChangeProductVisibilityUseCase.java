package com.goomer.menu.product.application;

import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import java.util.Map;

/** Mostra ou esconde o produto no cardápio, sem excluí-lo. */
public final class ChangeProductVisibilityUseCase {
  private final ProductRepository products;
  private final Auditor auditor;

  public ChangeProductVisibilityUseCase(ProductRepository products, Auditor auditor) {
    this.products = products;
    this.auditor = auditor;
  }

  public ProductOutput execute(Actor actor, long id, boolean visible) {
    return auditor.run(
        actor,
        () -> {
          Product product = ProductDtos.findOrFail(products, actor.restaurantId(), id);
          boolean before = product.visible();
          if (visible) {
            product.show();
          } else {
            product.hide();
          }
          products.save(product);
          return Audit.audited(
              ProductOutput.of(product),
              "product.visibility_changed",
              Audit.EntityType.PRODUCT,
              id,
              Audit.beforeAfter(Map.of("visible", before), Map.of("visible", visible)));
        });
  }
}
