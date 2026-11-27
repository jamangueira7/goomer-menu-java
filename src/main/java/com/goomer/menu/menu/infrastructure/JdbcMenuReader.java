package com.goomer.menu.menu.infrastructure;

import com.goomer.menu.menu.application.MenuReader;
import com.goomer.menu.shared.domain.LocalMoment;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * O cardápio sai de uma única consulta: visibilidade, disponibilidade, promoção ativa (LEFT JOIN
 * LATERAL) e ordenação por categoria (ordem do ENUM), posição e nome. Dia e hora locais entram como
 * parâmetros.
 */
public final class JdbcMenuReader implements MenuReader {
  private static final String MENU_SQL =
      """
      SELECT p.id, p.name, p.category, p.price_cents,
             pr.description AS promo_description, pr.promo_price_cents,
             to_char(w.end_time, 'HH24:MI') AS promo_ends_at
      FROM products p
      LEFT JOIN LATERAL (
        SELECT pw.promotion_id, pw.end_time
        FROM promotion_windows pw
        WHERE pw.product_id = p.id AND pw.weekday = :weekday
          AND CAST(:time AS time) >= pw.start_time AND CAST(:time AS time) < pw.end_time
        LIMIT 1
      ) w ON TRUE
      LEFT JOIN promotions pr ON pr.id = w.promotion_id
      WHERE p.restaurant_id = :restaurant
        AND p.visible
        AND (NOT EXISTS (SELECT 1 FROM product_availability a WHERE a.product_id = p.id)
             OR EXISTS (SELECT 1 FROM product_availability a
                        WHERE a.product_id = p.id AND a.weekday = :weekday
                          AND CAST(:time AS time) >= a.start_time
                          AND CAST(:time AS time) < a.end_time))
      ORDER BY p.category, p.position, p.name
      """;

  private final JdbcClient jdbc;

  public JdbcMenuReader(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Item> itemsAt(long restaurantId, LocalMoment moment) {
    return jdbc.sql(MENU_SQL)
        .param("restaurant", restaurantId)
        .param("weekday", moment.weekday().value())
        .param("time", moment.time())
        .query(JdbcMenuReader::item)
        .list();
  }

  private static Item item(ResultSet row, int rowNum) throws SQLException {
    String description = row.getString("promo_description");
    ActivePromotion promotion =
        description == null
            ? null
            : new ActivePromotion(
                description, row.getInt("promo_price_cents"), row.getString("promo_ends_at"));
    return new Item(
        row.getLong("id"),
        row.getString("name"),
        row.getString("category"),
        row.getInt("price_cents"),
        promotion);
  }
}
