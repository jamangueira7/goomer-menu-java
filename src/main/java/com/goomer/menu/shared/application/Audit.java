package com.goomer.menu.shared.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Tipos do log de auditoria: o que aconteceu ({@link Event}) e quem fez ({@link Entry}). */
public final class Audit {
  private Audit() {}

  /** Entidade afetada, como fica na coluna {@code entity_type}. */
  public enum EntityType {
    PRODUCT,
    PROMOTION,
    USER;

    public String value() {
      return name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  /**
   * O que aconteceu, sem o "quem": {@code changes} nunca leva senha, hash, token ou JWT.
   *
   * @param entityId id da entidade, ou {@code null} (ex.: reordenação de vários produtos)
   */
  public record Event(
      String action, EntityType entityType, Long entityId, Map<String, Object> changes) {}

  /** O registro completo, com o ator, como vai para a porta {@link AuditLog}. */
  public record Entry(
      Actor actor,
      String action,
      EntityType entityType,
      Long entityId,
      Map<String, Object> changes) {

    public static Entry of(Actor actor, Event event) {
      return new Entry(
          actor, event.action(), event.entityType(), event.entityId(), event.changes());
    }
  }

  /** Resultado de uma escrita mais a entrada de auditoria que ela gera. */
  public record Audited<T>(T result, Event audit) {}

  public static <T> Audited<T> audited(
      T result, String action, EntityType entityType, Long entityId, Map<String, Object> changes) {
    return new Audited<>(result, new Event(action, entityType, entityId, changes));
  }

  /** Só os campos que mudaram, no formato {@code {before: {...}, after: {...}}}. */
  public static Map<String, Object> changedFields(
      Map<String, Object> before, Map<String, Object> after) {
    Map<String, Object> oldValues = new LinkedHashMap<>();
    Map<String, Object> newValues = new LinkedHashMap<>();
    for (Map.Entry<String, Object> field : after.entrySet()) {
      Object previous = before.get(field.getKey());
      if (!Objects.equals(previous, field.getValue())) {
        oldValues.put(field.getKey(), previous);
        newValues.put(field.getKey(), field.getValue());
      }
    }
    return beforeAfter(oldValues, newValues);
  }

  public static Map<String, Object> beforeAfter(Object before, Object after) {
    Map<String, Object> changes = new LinkedHashMap<>();
    changes.put("before", before);
    changes.put("after", after);
    return changes;
  }

  public static Map<String, Object> onlyAfter(Object after) {
    Map<String, Object> changes = new LinkedHashMap<>();
    changes.put("after", after);
    return changes;
  }

  public static Map<String, Object> onlyBefore(Object before) {
    Map<String, Object> changes = new LinkedHashMap<>();
    changes.put("before", before);
    return changes;
  }
}
