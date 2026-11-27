package com.goomer.menu.product.application;

import com.goomer.menu.product.application.ProductDtos.ListProductsQuery;
import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.application.ProductDtos.ProductPage;
import com.goomer.menu.product.domain.Category;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.Pagination;

/** Lista os produtos do restaurante na ordem do cardápio, com filtros e paginação. */
public final class ListProductsUseCase {
  public static final int DEFAULT_PER_PAGE = 20;

  private final ProductRepository products;

  public ListProductsUseCase(ProductRepository products) {
    this.products = products;
  }

  public ProductPage execute(long restaurantId, ListProductsQuery query) {
    Pagination pagination = Pagination.of(query.page(), query.perPage(), DEFAULT_PER_PAGE);
    Category category = query.category() == null ? null : Category.fromString(query.category());
    ProductRepository.SearchResult result =
        products.search(
            restaurantId,
            new ProductRepository.Search(
                category, query.visible(), pagination.page(), pagination.perPage()));
    return new ProductPage(
        result.items().stream().map(ProductOutput::of).toList(),
        pagination.page(),
        pagination.perPage(),
        result.total());
  }
}
