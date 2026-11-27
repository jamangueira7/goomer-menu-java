package com.goomer.menu.promotion.application;

import com.goomer.menu.product.domain.Product;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.shared.application.WindowData;
import com.goomer.menu.shared.domain.Money;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** DTOs de entrada e saída dos casos de uso de promoção. */
public final class PromotionDtos {
  private PromotionDtos() {}

  /** Descrição, preço e janelas de uma promoção (entrada de criação e de atualização). */
  public record PromotionData(String description, int priceCents, List<WindowData> windows) {

    Promotion.Changes toChanges(Product product) {
      return new Promotion.Changes(
          product.price(),
          description,
          Money.ofCents(priceCents),
          WindowData.toTimeWindows(windows));
    }
  }

  public record PromotionOutput(
      long id, long productId, String description, int price, List<WindowData> windows) {

    public static PromotionOutput of(Promotion promotion) {
      return new PromotionOutput(
          promotion.id(),
          promotion.productId(),
          promotion.description(),
          promotion.price().cents(),
          WindowData.fromTimeWindows(promotion.windows()));
    }

    /** Retrato para o log de auditoria (janelas incluídas, sem o id). */
    Map<String, Object> snapshot() {
      Map<String, Object> fields = new LinkedHashMap<>();
      fields.put("productId", productId);
      fields.put("description", description);
      fields.put("price", price);
      fields.put("windows", WindowData.toMaps(windows));
      return fields;
    }
  }
}
