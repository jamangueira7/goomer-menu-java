package com.goomer.menu.menu.application;

import com.goomer.menu.shared.domain.LocalMoment;
import java.util.List;

/** Consulta de leitura do cardápio (no Postgres, uma única query com LEFT JOIN LATERAL). */
@FunctionalInterface
public interface MenuReader {
  /** Produtos visíveis e disponíveis no momento local, ordenados por categoria, posição e nome. */
  List<Item> itemsAt(long restaurantId, LocalMoment moment);

  /**
   * Linha do cardápio já filtrada: produto visível e disponível.
   *
   * @param promotion a promoção ativa, ou {@code null}
   */
  record Item(long id, String name, String category, int price, ActivePromotion promotion) {}

  record ActivePromotion(String description, int price, String endsAt) {}
}
