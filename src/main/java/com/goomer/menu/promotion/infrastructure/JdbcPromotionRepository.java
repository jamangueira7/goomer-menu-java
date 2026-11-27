package com.goomer.menu.promotion.infrastructure;

import com.goomer.menu.promotion.domain.OverlappingPromotionException;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.domain.PromotionRepository;
import com.goomer.menu.shared.application.TransactionManager;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.infrastructure.Sql;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Promoções no Postgres; o EXCLUDE USING gist é a segunda linha de defesa contra sobreposição. */
public final class JdbcPromotionRepository implements PromotionRepository {
  private static final String COLUMNS =
      "pr.id, pr.product_id, pr.description, pr.promo_price_cents";

  private final JdbcClient jdbc;
  private final TransactionManager transactions;

  public JdbcPromotionRepository(JdbcClient jdbc, TransactionManager transactions) {
    this.jdbc = jdbc;
    this.transactions = transactions;
  }

  private record Row(long id, long productId, String description, int priceCents) {

    static Row map(ResultSet row, int rowNum) throws SQLException {
      return new Row(
          row.getLong("id"),
          row.getLong("product_id"),
          row.getString("description"),
          row.getInt("promo_price_cents"));
    }
  }

  @Override
  public long nextId() {
    return jdbc.sql("SELECT nextval(pg_get_serial_sequence('promotions', 'id'))")
        .query(Long.class)
        .single();
  }

  @Override
  public void save(Promotion promotion) {
    try {
      transactions.run(
          () -> {
            jdbc.sql(
                    """
                    INSERT INTO promotions (id, product_id, description, promo_price_cents)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT (id) DO UPDATE SET
                      description = EXCLUDED.description,
                      promo_price_cents = EXCLUDED.promo_price_cents,
                      updated_at = now()
                    """)
                .params(
                    promotion.id(),
                    promotion.productId(),
                    promotion.description(),
                    promotion.price().cents())
                .update();
            jdbc.sql("DELETE FROM promotion_windows WHERE promotion_id = ?")
                .param(promotion.id())
                .update();
            for (TimeWindow window : promotion.windows()) {
              jdbc.sql(
                      """
                      INSERT INTO promotion_windows
                        (promotion_id, product_id, weekday, start_time, end_time)
                      VALUES (?, ?, ?, CAST(? AS time), CAST(? AS time))
                      """)
                  .params(
                      promotion.id(),
                      promotion.productId(),
                      window.weekday().value(),
                      window.start().format(),
                      window.end().format())
                  .update();
            }
            return null;
          });
    } catch (DataAccessException error) {
      if (Sql.EXCLUSION_VIOLATION.equals(Sql.stateOf(error))) {
        throw new OverlappingPromotionException(
            "Já existe outra promoção deste produto nesse dia e horário.", error);
      }
      throw error;
    }
  }

  @Override
  public Optional<Promotion> find(long restaurantId, long id) {
    return hydrate(
            jdbc.sql(
                    "SELECT "
                        + COLUMNS
                        + " FROM promotions pr JOIN products p ON p.id = pr.product_id"
                        + " WHERE pr.id = ? AND p.restaurant_id = ?")
                .params(id, restaurantId)
                .query(Row::map)
                .list())
        .stream()
        .findFirst();
  }

  @Override
  public List<Promotion> ofProduct(long productId) {
    return hydrate(
        jdbc.sql("SELECT " + COLUMNS + " FROM promotions pr WHERE pr.product_id = ? ORDER BY pr.id")
            .param(productId)
            .query(Row::map)
            .list());
  }

  @Override
  public List<Promotion> ofRestaurant(long restaurantId, Long productId) {
    // "CAST(? AS bigint) IS NULL" deixa o filtro opcional sem montar SQL por concatenação.
    return hydrate(
        jdbc.sql(
                "SELECT "
                    + COLUMNS
                    + " FROM promotions pr JOIN products p ON p.id = pr.product_id"
                    + " WHERE p.restaurant_id = ?"
                    + " AND (CAST(? AS bigint) IS NULL OR pr.product_id = CAST(? AS bigint))"
                    + " ORDER BY pr.id")
            .params(restaurantId, productId, productId)
            .query(Row::map)
            .list());
  }

  @Override
  public void delete(long id) {
    jdbc.sql("DELETE FROM promotions WHERE id = ?").param(id).update();
  }

  private List<Promotion> hydrate(List<Row> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<Long, List<TimeWindow>> windows =
        Sql.groupWindows(
            jdbc.sql(
                    """
                    SELECT promotion_id AS owner_id, weekday, start_time, end_time
                    FROM promotion_windows WHERE promotion_id IN (:ids)
                    ORDER BY weekday, start_time
                    """)
                .param("ids", rows.stream().map(Row::id).toList())
                .query(Sql.WindowRow::map)
                .list());
    return rows.stream()
        .map(
            row ->
                Promotion.restore(
                    row.id(),
                    row.productId(),
                    row.description(),
                    Money.ofCents(row.priceCents()),
                    windows.getOrDefault(row.id(), List.of())))
        .toList();
  }
}
