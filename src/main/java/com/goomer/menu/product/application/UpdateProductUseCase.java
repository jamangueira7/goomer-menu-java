package com.goomer.menu.product.application;

import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import java.util.Map;

/** Atualiza o produto inteiro; o log guarda só os campos que mudaram. */
public final class UpdateProductUseCase {
  private final ProductRepository products;
  private final Auditor auditor;

  public UpdateProductUseCase(ProductRepository products, Auditor auditor) {
    this.products = products;
    this.auditor = auditor;
  }

  public ProductOutput execute(Actor actor, long id, ProductData data) {
    return auditor.run(
        actor,
        () -> {
          Product product = ProductDtos.findOrFail(products, actor.restaurantId(), id);
          Map<String, Object> before = ProductOutput.of(product).snapshot();
          product.update(data.toChanges());
          products.save(product);
          ProductOutput result = ProductOutput.of(product);
          return Audit.audited(
              result,
              "product.updated",
              Audit.EntityType.PRODUCT,
              id,
              Audit.changedFields(before, result.snapshot()));
        });
  }
}
