package com.goomer.menu.shared.domain;

/** Valor monetário em centavos (inteiro), nunca negativo e nunca ponto flutuante. */
public record Money(int cents) {

  public Money {
    if (cents < 0) {
      throw new ValidationException("O valor em centavos não pode ser negativo.", "price");
    }
  }

  public static Money ofCents(int cents) {
    return new Money(cents);
  }

  public boolean isZero() {
    return cents == 0;
  }

  public boolean isLessThan(Money other) {
    return cents < other.cents;
  }
}
