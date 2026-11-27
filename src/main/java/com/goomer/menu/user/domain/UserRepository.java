package com.goomer.menu.user.domain;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
  long nextId();

  /** Lança {@link EmailAlreadyTakenException} se o banco recusar o e-mail repetido. */
  void save(User user);

  Optional<User> findByEmail(Email email);

  Optional<User> findById(long id);

  /** Só devolve o usuário se ele for do restaurante informado. */
  Optional<User> find(long restaurantId, long id);

  List<User> ofRestaurant(long restaurantId);

  void delete(long id);
}
