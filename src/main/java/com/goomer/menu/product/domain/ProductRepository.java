package com.goomer.menu.product.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ProductRepository {
  long nextId();

  void save(Product product);

  /** Só devolve o produto se ele for do restaurante informado. */
  Optional<Product> find(long restaurantId, long id);

  SearchResult search(long restaurantId, Search filter);

  int lastPosition(long restaurantId);

  /** Ids de todos os produtos do restaurante, na ordem atual do cardápio. */
  List<Long> idsOf(long restaurantId);

  /** id do produto => nova posição. */
  void savePositions(long restaurantId, Map<Long, Integer> positions);

  void delete(long restaurantId, long id);

  /**
   * Filtros da listagem.
   *
   * @param category {@code null} para todas
   * @param visible {@code null} para visíveis e invisíveis
   */
  record Search(Category category, Boolean visible, int page, int perPage) {}

  record SearchResult(List<Product> items, long total) {}
}
