package com.goomer.menu.product.infrastructure;

import com.goomer.menu.product.domain.Category;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository;
import com.goomer.menu.shared.application.TransactionManager;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.infrastructure.Sql;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Produtos no Postgres, com SQL escrito à mão. */
public final class JdbcProductRepository implements ProductRepository {
  private static final String COLUMNS =
      "id, restaurant_id, name, price_cents, category, visible, position";

  private final JdbcClient jdbc;
  private final TransactionManager transactions;

  public JdbcProductRepository(JdbcClient jdbc, TransactionManager transactions) {
    this.jdbc = jdbc;
    this.transactions = transactions;
  }

  /** Linha de {@code products}, antes de juntar as janelas. */
  private record Row(
      long id,
      long restaurantId,
      String name,
      int priceCents,
      String category,
      boolean visible,
      int position) {

    static Row map(ResultSet row, int rowNum) throws SQLException {
      return new Row(
          row.getLong("id"),
          row.getLong("restaurant_id"),
          row.getString("name"),
          row.getInt("price_cents"),
          row.getString("category"),
          row.getBoolean("visible"),
          row.getInt("position"));
    }
  }

  @Override
  public long nextId() {
    return jdbc.sql("SELECT nextval(pg_get_serial_sequence('products', 'id'))")
        .query(Long.class)
        .single();
  }

  @Override
  public void save(Product product) {
    transactions.run(
        () -> {
          jdbc.sql(
                  """
                  INSERT INTO products (id, restaurant_id, name, price_cents, category, visible, position)
                  VALUES (?, ?, ?, ?, CAST(? AS product_category), ?, ?)
                  ON CONFLICT (id) DO UPDATE SET
                    name = EXCLUDED.name,
                    price_cents = EXCLUDED.price_cents,
                    category = EXCLUDED.category,
                    visible = EXCLUDED.visible,
                    position = EXCLUDED.position,
                    updated_at = now()
                  """)
              .params(
                  product.id(),
                  product.restaurantId(),
                  product.name(),
                  product.price().cents(),
                  product.category().value(),
                  product.visible(),
                  product.position())
              .update();
          jdbc.sql("DELETE FROM product_availability WHERE product_id = ?")
              .param(product.id())
              .update();
          for (TimeWindow window : product.availability()) {
            jdbc.sql(
                    """
                    INSERT INTO product_availability (product_id, weekday, start_time, end_time)
                    VALUES (?, ?, CAST(? AS time), CAST(? AS time))
                    """)
                .params(
                    product.id(),
                    window.weekday().value(),
                    window.start().format(),
                    window.end().format())
                .update();
          }
          return null;
        });
  }

  @Override
  public Optional<Product> find(long restaurantId, long id) {
    List<Row> rows =
        jdbc.sql("SELECT " + COLUMNS + " FROM products WHERE id = ? AND restaurant_id = ?")
            .params(id, restaurantId)
            .query(Row::map)
            .list();
    return hydrate(rows).stream().findFirst();
  }

  @Override
  public SearchResult search(long restaurantId, Search filter) {
    StringBuilder where = new StringBuilder("restaurant_id = ?");
    List<Object> params = new ArrayList<>(List.of(restaurantId));
    if (filter.category() != null) {
      where.append(" AND category = CAST(? AS product_category)");
      params.add(filter.category().value());
    }
    if (filter.visible() != null) {
      where.append(" AND visible = ?");
      params.add(filter.visible());
    }
    long total =
        jdbc.sql("SELECT count(*) FROM products WHERE " + where)
            .params(params)
            .query(Long.class)
            .single();
    List<Object> pageParams = new ArrayList<>(params);
    pageParams.add(filter.perPage());
    pageParams.add((long) (filter.page() - 1) * filter.perPage());
    List<Row> rows =
        jdbc.sql(
                "SELECT "
                    + COLUMNS
                    + " FROM products WHERE "
                    + where
                    + " ORDER BY position, id LIMIT ? OFFSET ?")
            .params(pageParams)
            .query(Row::map)
            .list();
    return new SearchResult(hydrate(rows), total);
  }

  @Override
  public int lastPosition(long restaurantId) {
    return jdbc.sql("SELECT COALESCE(max(position), 0) FROM products WHERE restaurant_id = ?")
        .param(restaurantId)
        .query(Integer.class)
        .single();
  }

  @Override
  public List<Long> idsOf(long restaurantId) {
    return jdbc.sql("SELECT id FROM products WHERE restaurant_id = ? ORDER BY position, id")
        .param(restaurantId)
        .query(Long.class)
        .list();
  }

  @Override
  public void savePositions(long restaurantId, Map<Long, Integer> positions) {
    // Um UPDATE só, com os pares (id, posição) desenrolados de dois arrays.
    jdbc.sql(
            """
            UPDATE products p SET position = v.position, updated_at = now()
            FROM unnest(CAST(? AS bigint[]), CAST(? AS int[])) AS v(id, position)
            WHERE p.id = v.id AND p.restaurant_id = ?
            """)
        .params(
            positions.keySet().toArray(Long[]::new),
            positions.values().toArray(Integer[]::new),
            restaurantId)
        .update();
  }

  @Override
  public void delete(long restaurantId, long id) {
    jdbc.sql("DELETE FROM products WHERE id = ? AND restaurant_id = ?")
        .params(id, restaurantId)
        .update();
  }

  private List<Product> hydrate(List<Row> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<Long, List<TimeWindow>> windows =
        Sql.groupWindows(
            jdbc.sql(
                    """
                    SELECT product_id AS owner_id, weekday, start_time, end_time
                    FROM product_availability WHERE product_id IN (:ids)
                    ORDER BY weekday, start_time
                    """)
                .param("ids", rows.stream().map(Row::id).toList())
                .query(Sql.WindowRow::map)
                .list());
    return rows.stream()
        .map(
            row ->
                Product.restore(
                    new Product.State(
                        row.id(),
                        row.restaurantId(),
                        row.name(),
                        Money.ofCents(row.priceCents()),
                        Category.fromString(row.category()),
                        row.visible(),
                        row.position(),
                        windows.getOrDefault(row.id(), List.of()))))
        .toList();
  }
}
