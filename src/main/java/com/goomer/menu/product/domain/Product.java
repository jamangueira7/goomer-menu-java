package com.goomer.menu.product.domain;

import com.goomer.menu.shared.domain.LocalMoment;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.Text;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.domain.ValidationException;
import java.util.List;

/** Produto do cardápio. Sem janelas de disponibilidade, está sempre disponível. */
public final class Product {
  public static final int MAX_NAME_LENGTH = 120;

  private final long id;
  private final long restaurantId;
  private String name;
  private Money price;
  private Category category;
  private boolean visible;
  private int position;
  private List<TimeWindow> availability;

  /** O que muda numa atualização completa. */
  public record Changes(
      String name,
      Money price,
      Category category,
      boolean visible,
      List<TimeWindow> availability) {}

  /** Estado completo, como vem do banco. */
  public record State(
      long id,
      long restaurantId,
      String name,
      Money price,
      Category category,
      boolean visible,
      int position,
      List<TimeWindow> availability) {}

  private Product(State state) {
    this.id = state.id();
    this.restaurantId = state.restaurantId();
    this.name = state.name();
    this.price = state.price();
    this.category = state.category();
    this.visible = state.visible();
    this.position = state.position();
    this.availability = List.copyOf(state.availability());
  }

  public static Product create(long id, long restaurantId, int position, Changes changes) {
    Product product =
        new Product(
            new State(
                id,
                restaurantId,
                "",
                changes.price(),
                changes.category(),
                changes.visible(),
                position,
                List.of()));
    product.update(changes);
    return product;
  }

  /** Reconstitui do banco, sem repetir as validações de criação. */
  public static Product restore(State state) {
    return new Product(state);
  }

  public void update(Changes changes) {
    String trimmed = changes.name().strip();
    if (trimmed.isEmpty()) {
      throw new ValidationException("O nome do produto é obrigatório.", "name");
    }
    if (Text.length(trimmed) > MAX_NAME_LENGTH) {
      throw new ValidationException("O nome do produto tem no máximo 120 caracteres.", "name");
    }
    if (changes.price().isZero()) {
      throw new ValidationException("O preço do produto precisa ser maior que zero.", "price");
    }
    if (TimeWindow.anyOverlap(changes.availability())) {
      throw new ValidationException(
          "As janelas de disponibilidade não podem se sobrepor.", "availability");
    }
    this.name = trimmed;
    this.price = changes.price();
    this.category = changes.category();
    this.visible = changes.visible();
    this.availability = List.copyOf(changes.availability());
  }

  public void show() {
    visible = true;
  }

  public void hide() {
    visible = false;
  }

  public void moveTo(int newPosition) {
    position = newPosition;
  }

  public boolean isAvailableAt(LocalMoment moment) {
    return availability.isEmpty() || availability.stream().anyMatch(w -> w.contains(moment));
  }

  public boolean belongsTo(long restaurant) {
    return restaurantId == restaurant;
  }

  public State state() {
    return new State(id, restaurantId, name, price, category, visible, position, availability);
  }

  public long id() {
    return id;
  }

  public long restaurantId() {
    return restaurantId;
  }

  public String name() {
    return name;
  }

  public Money price() {
    return price;
  }

  public Category category() {
    return category;
  }

  public boolean visible() {
    return visible;
  }

  public int position() {
    return position;
  }

  public List<TimeWindow> availability() {
    return availability;
  }
}
