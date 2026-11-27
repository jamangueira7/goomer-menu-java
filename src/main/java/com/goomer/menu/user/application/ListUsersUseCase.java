package com.goomer.menu.user.application;

import com.goomer.menu.user.domain.UserRepository;
import java.util.List;

public final class ListUsersUseCase {
  private final UserRepository users;

  public ListUsersUseCase(UserRepository users) {
    this.users = users;
  }

  public List<UserOutput> execute(long restaurantId) {
    return users.ofRestaurant(restaurantId).stream().map(UserOutput::of).toList();
  }
}
