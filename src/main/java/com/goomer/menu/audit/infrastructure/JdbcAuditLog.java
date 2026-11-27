package com.goomer.menu.audit.infrastructure;

import com.goomer.menu.audit.application.AuditLogReader;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.AuditLog;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.shared.infrastructure.Sql;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * O log de auditoria no Postgres: só INSERT na escrita (a hora vem do Clock, não do now() do banco)
 * e a consulta por ator e período, pelo índice (restaurant_id, actor_user_id, created_at).
 */
public final class JdbcAuditLog implements AuditLog, AuditLogReader {
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
  private static final String WHERE =
      " WHERE restaurant_id = ? AND actor_user_id = ? AND created_at >= ? AND created_at < ?";

  private final JdbcClient jdbc;
  private final Clock clock;
  private final JsonMapper json;

  public JdbcAuditLog(JdbcClient jdbc, Clock clock, JsonMapper json) {
    this.jdbc = jdbc;
    this.clock = clock;
    this.json = json;
  }

  @Override
  public void record(Audit.Entry entry) {
    jdbc.sql(
            """
            INSERT INTO audit_logs
              (restaurant_id, actor_user_id, actor_email, action, entity_type, entity_id, changes,
               ip, created_at)
            VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS inet), ?)
            """)
        .params(
            entry.actor().restaurantId(),
            entry.actor().userId(),
            entry.actor().email(),
            entry.action(),
            entry.entityType().value(),
            entry.entityId(),
            json.writeValueAsString(entry.changes()),
            entry.actor().ip(),
            Sql.timestamp(clock.now()))
        .update();
  }

  @Override
  public SearchResult search(Search query) {
    List<Object> params =
        List.of(
            query.restaurantId(),
            query.actorUserId(),
            Sql.timestamp(query.from()),
            Sql.timestamp(query.until()));
    long total =
        jdbc.sql("SELECT count(*) FROM audit_logs" + WHERE)
            .params(params)
            .query(Long.class)
            .single();
    List<StoredEntry> items =
        jdbc.sql(
                "SELECT id, actor_email, action, entity_type, entity_id, changes,"
                    + " host(ip) AS ip, created_at FROM audit_logs"
                    + WHERE
                    + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?")
            .params(params)
            .param(query.perPage())
            .param((long) (query.page() - 1) * query.perPage())
            .query(this::entry)
            .list();
    return new SearchResult(items, total);
  }

  @Override
  public Optional<String> lastActorEmail(long restaurantId, long actorUserId) {
    return jdbc.sql(
            "SELECT actor_email FROM audit_logs WHERE restaurant_id = ? AND actor_user_id = ?"
                + " ORDER BY created_at DESC, id DESC LIMIT 1")
        .params(restaurantId, actorUserId)
        .query(String.class)
        .optional();
  }

  private StoredEntry entry(ResultSet row, int rowNum) throws SQLException {
    Long entityId = row.getObject("entity_id", Long.class);
    return new StoredEntry(
        row.getLong("id"),
        row.getString("actor_email"),
        row.getString("action"),
        row.getString("entity_type"),
        entityId,
        json.readValue(row.getString("changes"), MAP),
        row.getString("ip"),
        Sql.instant(row, "created_at"));
  }
}
