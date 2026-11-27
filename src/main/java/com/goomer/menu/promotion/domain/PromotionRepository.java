package com.goomer.menu.promotion.domain;

import java.util.List;
import java.util.Optional;

public interface PromotionRepository {
  long nextId();

  /**
   * Grava a promoção e as janelas. Lança {@link OverlappingPromotionException} se o banco recusar a
   * sobreposição.
   */
  void save(Promotion promotion);

  /** Só devolve a promoção se o produto dela for do restaurante informado. */
  Optional<Promotion> find(long restaurantId, long id);

  List<Promotion> ofProduct(long productId);

  /** Promoções do restaurante; com {@code productId}, só as daquele produto. */
  List<Promotion> ofRestaurant(long restaurantId, Long productId);

  void delete(long id);
}
