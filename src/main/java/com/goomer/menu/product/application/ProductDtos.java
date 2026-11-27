package com.goomer.menu.product.application;

import com.goomer.menu.product.domain.Category;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductNotFoundException;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.WindowData;
import com.goomer.menu.shared.domain.Money;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** DTOs de entrada e saída dos casos de uso de produto, e o que eles têm em comum. */
public final class ProductDtos {
  private ProductDtos() {}

  /**
   * Entrada de criação e de atualização completa (dados já no formato primitivo).
   *
   * @param visible {@code null} vira {@code true}
   * @param availability {@code null} vira "sem janelas" (sempre disponível)
   */
  public record ProductData(
      String name,
      int priceCents,
      String category,
      Boolean visible,
      List<WindowData> availability) {

    public static ProductData of(String name, int priceCents, String category) {
      return new ProductData(name, priceCents, category, null, null);
    }

    Product.Changes toChanges() {
      return new Product.Changes(
          name,
          Money.ofCents(priceCents),
          Category.fromString(category),
          visible == null || visible,
          WindowData.toTimeWindows(availability == null ? List.of() : availability));
    }
  }

  public record ProductOutput(
      long id,
      String name,
      int price,
      String category,
      boolean visible,
      int position,
      List<WindowData> availability) {

    public static ProductOutput of(Product product) {
      return new ProductOutput(
          product.id(),
          product.name(),
          product.price().cents(),
          product.category().value(),
          product.visible(),
          product.position(),
          WindowData.fromTimeWindows(product.availability()));
    }

    /** Retrato para o log de auditoria: a saída sem o id, que já vai em entity_id. */
    Map<String, Object> snapshot() {
      Map<String, Object> fields = new LinkedHashMap<>();
      fields.put("name", name);
      fields.put("price", price);
      fields.put("category", category);
      fields.put("visible", visible);
      fields.put("position", position);
      fields.put("availability", WindowData.toMaps(availability));
      return fields;
    }
  }

  public record ProductPage(List<ProductOutput> items, int page, int perPage, long total) {}

  /** Filtros e página da listagem; {@code null} em qualquer campo é "sem filtro" ou o padrão. */
  public record ListProductsQuery(String category, Boolean visible, Integer page, Integer perPage) {

    public static ListProductsQuery all() {
      return new ListProductsQuery(null, null, null, null);
    }
  }

  static Product findOrFail(ProductRepository products, long restaurantId, long id) {
    return products.find(restaurantId, id).orElseThrow(() -> new ProductNotFoundException(id));
  }
}
