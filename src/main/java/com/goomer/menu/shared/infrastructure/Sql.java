package com.goomer.menu.shared.infrastructure;

import com.goomer.menu.shared.domain.TimeWindow;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ajudas pequenas para o SQL escrito à mão. */
public final class Sql {
  /** SQLSTATE do Postgres que os repositórios traduzem em erro de domínio. */
  public static final String UNIQUE_VIOLATION = "23505";

  public static final String EXCLUSION_VIOLATION = "23P01";

  private Sql() {}

  /** O SQLSTATE da primeira {@link SQLException} na cadeia de causas, ou {@code null}. */
  public static String stateOf(Throwable error) {
    for (Throwable cause = error; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException sql && sql.getSQLState() != null) {
        return sql.getSQLState();
      }
    }
    return null;
  }

  /** Instante para colunas {@code timestamptz} (o driver do Postgres aceita OffsetDateTime). */
  public static OffsetDateTime timestamp(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }

  public static Instant instant(ResultSet row, String column) throws SQLException {
    OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  /** Linha de {@code product_availability} ou {@code promotion_windows} com o dono. */
  public record WindowRow(long ownerId, TimeWindow window) {

    /** Colunas {@code owner_id, weekday, start_time, end_time}; {@code time} vem "HH:MM:SS". */
    public static WindowRow map(ResultSet row, int rowNum) throws SQLException {
      return new WindowRow(
          row.getLong("owner_id"),
          TimeWindow.fromStrings(
              row.getInt("weekday"),
              row.getString("start_time").substring(0, 5),
              row.getString("end_time").substring(0, 5)));
    }
  }

  /** Agrupa as janelas pelo dono (produto ou promoção). */
  public static Map<Long, List<TimeWindow>> groupWindows(List<WindowRow> rows) {
    Map<Long, List<TimeWindow>> grouped = new HashMap<>();
    for (WindowRow row : rows) {
      grouped.computeIfAbsent(row.ownerId(), id -> new ArrayList<>()).add(row.window());
    }
    return grouped;
  }
}
