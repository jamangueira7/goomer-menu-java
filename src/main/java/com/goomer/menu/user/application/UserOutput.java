package com.goomer.menu.user.application;

import com.goomer.menu.user.domain.User;

/** Usuário para fora da aplicação: nunca leva o hash da senha. */
public record UserOutput(long id, long restaurantId, String name, String email) {

  public static UserOutput of(User user) {
    return new UserOutput(user.id(), user.restaurantId(), user.name(), user.email().value());
  }
}
