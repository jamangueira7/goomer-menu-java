package com.goomer.menu.product.application;

import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;

/** Cria o produto na última posição do cardápio do restaurante do ator. */
public final class CreateProductUseCase {
  private final ProductRepository products;
  private final Auditor auditor;

  public CreateProductUseCase(ProductRepository products, Auditor auditor) {
    this.products = products;
    this.auditor = auditor;
  }

  public ProductOutput execute(Actor actor, ProductData data) {
    return auditor.run(
        actor,
        () -> {
          Product.Changes changes = data.toChanges();
          Product product =
              Product.create(
                  products.nextId(),
                  actor.restaurantId(),
                  products.lastPosition(actor.restaurantId()) + 1,
                  changes);
          products.save(product);
          ProductOutput result = ProductOutput.of(product);
          return Audit.audited(
              result,
              "product.created",
              Audit.EntityType.PRODUCT,
              result.id(),
              Audit.onlyAfter(result.snapshot()));
        });
  }
}
