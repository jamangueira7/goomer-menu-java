package com.goomer.menu.menu.application;

import com.goomer.menu.menu.application.MenuReader.ActivePromotion;
import com.goomer.menu.menu.application.MenuReader.Item;
import com.goomer.menu.menu.domain.Restaurant;
import com.goomer.menu.menu.domain.RestaurantRepository;
import com.goomer.menu.product.domain.Category;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.shared.domain.LocalMoment;
import java.util.ArrayList;
import java.util.List;

/** Cardápio consolidado do momento, no fuso do restaurante. */
public final class GetMenuUseCase {
  private final RestaurantRepository restaurants;
  private final MenuReader reader;
  private final Clock clock;

  public GetMenuUseCase(RestaurantRepository restaurants, MenuReader reader, Clock clock) {
    this.restaurants = restaurants;
    this.reader = reader;
    this.clock = clock;
  }

  public Menu execute(long restaurantId) {
    Restaurant restaurant = restaurants.require(restaurantId);
    LocalMoment moment = restaurant.timezone().localize(clock.now());
    List<Item> items = reader.itemsAt(restaurant.id(), moment);
    List<MenuCategory> categories = new ArrayList<>();
    for (Category category : Category.values()) {
      List<MenuProduct> products =
          items.stream()
              .filter(item -> item.category().equals(category.value()))
              .map(item -> new MenuProduct(item.id(), item.name(), item.price(), item.promotion()))
              .toList();
      if (!products.isEmpty()) {
        categories.add(new MenuCategory(category.value(), category.label(), products));
      }
    }
    return new Menu(
        new MenuRestaurant(restaurant.id(), restaurant.name(), restaurant.timezone().name()),
        moment.iso(),
        categories);
  }

  public record Menu(
      MenuRestaurant restaurant, String generatedAt, List<MenuCategory> categories) {}

  public record MenuRestaurant(long id, String name, String timezone) {}

  public record MenuCategory(String key, String name, List<MenuProduct> products) {}

  public record MenuProduct(long id, String name, int price, ActivePromotion promotion) {}
}
