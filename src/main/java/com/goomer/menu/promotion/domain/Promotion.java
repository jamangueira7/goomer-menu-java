package com.goomer.menu.promotion.domain;

import com.goomer.menu.shared.domain.LocalMoment;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.Text;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.domain.ValidationException;
import java.util.List;
import java.util.Optional;

/**
 * Promoção de um produto: preço promocional menor que o normal, válido só nas janelas de dia e
 * horário.
 */
public final class Promotion {
  public static final int MAX_DESCRIPTION_LENGTH = 255;

  private final long id;
  private final long productId;
  private String description;
  private Money price;
  private List<TimeWindow> windows;

  /**
   * Descrição, preço e janelas de uma criação ou atualização.
   *
   * @param regularPrice preço normal do produto, para a regra "promocional menor que o normal"
   */
  public record Changes(
      Money regularPrice, String description, Money price, List<TimeWindow> windows) {}

  private Promotion(
      long id, long productId, String description, Money price, List<TimeWindow> windows) {
    this.id = id;
    this.productId = productId;
    this.description = description;
    this.price = price;
    this.windows = List.copyOf(windows);
  }

  public static Promotion create(long id, long productId, Changes changes) {
    Promotion promotion = new Promotion(id, productId, "", changes.price(), List.of());
    promotion.update(changes);
    return promotion;
  }

  /** Reconstitui do banco, sem repetir as validações. */
  public static Promotion restore(
      long id, long productId, String description, Money price, List<TimeWindow> windows) {
    return new Promotion(id, productId, description, price, windows);
  }

  public void update(Changes changes) {
    String trimmed = changes.description().strip();
    if (trimmed.isEmpty()) {
      throw new ValidationException("A descrição da promoção é obrigatória.", "description");
    }
    if (Text.length(trimmed) > MAX_DESCRIPTION_LENGTH) {
      throw new ValidationException("A descrição tem no máximo 255 caracteres.", "description");
    }
    if (changes.price().isZero()) {
      throw new ValidationException("O preço promocional precisa ser maior que zero.", "price");
    }
    if (!changes.price().isLessThan(changes.regularPrice())) {
      throw new ValidationException(
          "O preço promocional ("
              + changes.price().cents()
              + ") precisa ser menor que o preço normal ("
              + changes.regularPrice().cents()
              + ").",
          "price");
    }
    if (changes.windows().isEmpty()) {
      throw new ValidationException(
          "A promoção precisa de ao menos uma janela de dia e horário.", "windows");
    }
    if (TimeWindow.anyOverlap(changes.windows())) {
      throw new OverlappingPromotionException("As janelas da própria promoção se sobrepõem.");
    }
    this.description = trimmed;
    this.price = changes.price();
    this.windows = List.copyOf(changes.windows());
  }

  /** Garante que nenhuma janela desta promoção cruza com as das outras do mesmo produto. */
  public void assertNoOverlapWith(List<Promotion> others) {
    for (Promotion other : others) {
      if (other.id == id || other.productId != productId) {
        continue;
      }
      for (TimeWindow mine : windows) {
        for (TimeWindow theirs : other.windows) {
          if (mine.overlaps(theirs)) {
            throw OverlappingPromotionException.with(other.id, theirs);
          }
        }
      }
    }
  }

  public Optional<TimeWindow> activeWindowAt(LocalMoment moment) {
    return windows.stream().filter(w -> w.contains(moment)).findFirst();
  }

  public long id() {
    return id;
  }

  public long productId() {
    return productId;
  }

  public String description() {
    return description;
  }

  public Money price() {
    return price;
  }

  public List<TimeWindow> windows() {
    return windows;
  }
}
