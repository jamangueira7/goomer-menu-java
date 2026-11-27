package com.goomer.menu.menu.infrastructure;

import com.goomer.menu.menu.domain.Restaurant;
import com.goomer.menu.menu.domain.RestaurantRepository;
import com.goomer.menu.shared.domain.Timezone;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcRestaurantRepository implements RestaurantRepository {
  private final JdbcClient jdbc;

  public JdbcRestaurantRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Restaurant> find(long id) {
    return jdbc.sql("SELECT id, name, timezone FROM restaurants WHERE id = ?")
        .param(id)
        .query(
            (row, rowNum) ->
                new Restaurant(
                    row.getLong("id"),
                    row.getString("name"),
                    Timezone.fromString(row.getString("timezone"))))
        .optional();
  }
}
