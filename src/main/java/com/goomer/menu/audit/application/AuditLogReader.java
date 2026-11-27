package com.goomer.menu.audit.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Porta de leitura do log (no Postgres, pelo índice restaurant_id + actor_user_id + created_at).
 */
public interface AuditLogReader {
  SearchResult search(Search query);

  /** E-mail gravado na entrada mais recente do ator, para quem já foi excluído. */
  Optional<String> lastActorEmail(long restaurantId, long actorUserId);

  /**
   * Filtro da consulta: ações de um ator num restaurante, no intervalo [from, until).
   *
   * @param from início, inclusive
   * @param until fim, exclusive
   */
  record Search(
      long restaurantId, long actorUserId, Instant from, Instant until, int page, int perPage) {}

  record SearchResult(List<StoredEntry> items, long total) {}

  /**
   * Linha do log como o banco guarda (a hora em UTC).
   *
   * @param entityId {@code null} quando a ação não tem uma entidade só
   * @param ip {@code null} quando não houve requisição
   */
  record StoredEntry(
      long id,
      String actorEmail,
      String action,
      String entityType,
      Long entityId,
      Map<String, Object> changes,
      String ip,
      Instant createdAt) {}
}
