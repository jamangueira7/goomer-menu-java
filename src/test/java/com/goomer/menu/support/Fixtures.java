package com.goomer.menu.support;

import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.WindowData;
import java.util.List;

/** Atores e dados prontos para os testes. */
public final class Fixtures {
  private Fixtures() {}

  /** O admin (usuário 1) do restaurante 1. */
  public static Actor admin() {
    return actor(1, 1, "admin@bardojoao.com");
  }

  public static Actor actor(long restaurantId, long userId) {
    return actor(restaurantId, userId, "admin@bardojoao.com");
  }

  public static Actor actor(long restaurantId, long userId, String email) {
    return new Actor(userId, email, restaurantId, "10.0.0.1");
  }

  public static List<WindowData> window(int weekday, String start, String end) {
    return List.of(new WindowData(weekday, start, end));
  }
}
