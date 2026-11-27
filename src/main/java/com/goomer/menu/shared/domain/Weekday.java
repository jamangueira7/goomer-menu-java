package com.goomer.menu.shared.domain;

import java.time.DayOfWeek;

/** Dia da semana no padrão do Postgres e do JavaScript: 0 é domingo, 6 é sábado. */
public enum Weekday {
  SUNDAY,
  MONDAY,
  TUESDAY,
  WEDNESDAY,
  THURSDAY,
  FRIDAY,
  SATURDAY;

  private static final Weekday[] DAYS = values();

  public static Weekday fromInt(int value) {
    if (value < 0 || value >= DAYS.length) {
      throw new ValidationException("O dia da semana vai de 0 (domingo) a 6 (sábado).", "weekday");
    }
    return DAYS[value];
  }

  /** O {@code DayOfWeek} do Java começa na segunda (1) e termina no domingo (7). */
  public static Weekday of(DayOfWeek day) {
    return fromInt(day.getValue() % 7);
  }

  public int value() {
    return ordinal();
  }
}
