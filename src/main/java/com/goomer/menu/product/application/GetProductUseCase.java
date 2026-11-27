package com.goomer.menu.product.application;

import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.domain.ProductRepository;

public final class GetProductUseCase {
  private final ProductRepository products;

  public GetProductUseCase(ProductRepository products) {
    this.products = products;
  }

  public ProductOutput execute(long restaurantId, long id) {
    return ProductOutput.of(ProductDtos.findOrFail(products, restaurantId, id));
  }
}
