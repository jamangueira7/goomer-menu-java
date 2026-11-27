package com.goomer.menu.promotion.domain;

import com.goomer.menu.shared.domain.ConflictException;
import com.goomer.menu.shared.domain.TimeWindow;

/** Janelas sobrepostas do mesmo produto no mesmo dia (HTTP 409). */
public class OverlappingPromotionException extends ConflictException {
  private static final long serialVersionUID = 1L;

  public OverlappingPromotionException(String message) {
    super(message);
  }

  public OverlappingPromotionException(String message, Throwable cause) {
    super(message, cause);
  }

  public static OverlappingPromotionException with(long otherPromotionId, TimeWindow window) {
    return new OverlappingPromotionException(
        "Janela sobreposta à promoção "
            + otherPromotionId
            + " (dia "
            + window.weekday().value()
            + ", "
            + window.start().format()
            + "–"
            + window.end().format()
            + ").");
  }
}
