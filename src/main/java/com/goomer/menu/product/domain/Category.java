package com.goomer.menu.product.domain;

import com.goomer.menu.shared.domain.ValidationException;
import java.util.Arrays;
import java.util.stream.Collectors;

/** Categoria do produto. A ordem das constantes é a ordem do cardápio (e do ENUM no Postgres). */
public enum Category {
  STARTERS("entradas", "Entradas"),
  MAIN_COURSES("pratos_principais", "Pratos principais"),
  DESSERTS("sobremesas", "Sobremesas"),
  DRINKS("bebidas", "Bebidas");

  private final String value;
  private final String label;

  Category(String value, String label) {
    this.value = value;
    this.label = label;
  }

  public static Category fromString(String value) {
    for (Category category : values()) {
      if (category.value.equals(value)) {
        return category;
      }
    }
    String valid = Arrays.stream(values()).map(Category::value).collect(Collectors.joining(", "));
    throw new ValidationException(
        "Categoria \"" + value + "\" inválida. Use: " + valid + ".", "category");
  }

  public String value() {
    return value;
  }

  public String label() {
    return label;
  }
}
