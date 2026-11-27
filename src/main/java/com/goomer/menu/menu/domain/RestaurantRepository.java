package com.goomer.menu.menu.domain;

import java.util.Optional;

@FunctionalInterface
public interface RestaurantRepository {
  Optional<Restaurant> find(long id);

  /** O restaurante, ou 404. */
  default Restaurant require(long id) {
    return find(id).orElseThrow(() -> new RestaurantNotFoundException(id));
  }
}
