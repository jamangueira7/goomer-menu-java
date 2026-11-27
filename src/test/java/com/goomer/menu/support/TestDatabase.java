package com.goomer.menu.support;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Postgres 16 descartável do Testcontainers, com as migrations do Flyway aplicadas, compartilhado
 * pela integração e pela ponta a ponta (sobe uma vez por JVM; o Ryuk derruba no fim). Limpo a cada
 * teste com {@link #reset()}. Por segurança, só roda num banco cujo nome termine em {@code _test}.
 */
public final class TestDatabase {
  private static PostgreSQLContainer postgres;
  private static HikariDataSource dataSource;

  private TestDatabase() {}

  public static synchronized DataSource dataSource() {
    if (dataSource == null) {
      postgres =
          new PostgreSQLContainer("postgres:16-alpine")
              .withDatabaseName("goomer_test")
              .withUsername("goomer")
              .withPassword("goomer");
      postgres.start();
      if (!postgres.getDatabaseName().endsWith("_test")) {
        throw new IllegalStateException("Recusando rodar testes fora de um banco *_test.");
      }
      // Aqui dentro, nada de url(): ele chama dataSource() de novo e subiria outro container.
      String url = postgres.getJdbcUrl();
      Flyway.configure()
          .dataSource(url, postgres.getUsername(), postgres.getPassword())
          .locations("classpath:db/migration")
          .load()
          .migrate();
      HikariConfig config = new HikariConfig();
      config.setJdbcUrl(url);
      config.setUsername(postgres.getUsername());
      config.setPassword(postgres.getPassword());
      config.setMaximumPoolSize(4);
      dataSource = new HikariDataSource(config);
    }
    return dataSource;
  }

  public static String url() {
    dataSource();
    return postgres.getJdbcUrl();
  }

  public static String user() {
    dataSource();
    return postgres.getUsername();
  }

  public static String password() {
    dataSource();
    return postgres.getPassword();
  }

  public static JdbcClient jdbc() {
    return JdbcClient.create(dataSource());
  }

  public static PlatformTransactionManager transactions() {
    return new JdbcTransactionManager(dataSource());
  }

  /** Limpa tudo e recria os restaurantes 1 (São Paulo) e 2 (Tóquio). */
  public static JdbcClient reset() {
    JdbcClient jdbc = jdbc();
    jdbc.sql(
            """
            TRUNCATE restaurants, products, product_availability, promotions, promotion_windows,
              users, password_reset_tokens, password_reset_requests, audit_logs
            RESTART IDENTITY CASCADE
            """)
        .update();
    jdbc.sql(
            """
            INSERT INTO restaurants (id, name, timezone) VALUES
              (1, 'Bar do João', 'America/Sao_Paulo'), (2, 'Izakaya', 'Asia/Tokyo')
            """)
        .update();
    jdbc.sql("SELECT setval(pg_get_serial_sequence('restaurants', 'id'), 2)").query().singleRow();
    return jdbc;
  }

  public static long count(String sql, Object... params) {
    return jdbc().sql(sql).params(params).query(Long.class).single();
  }
}
