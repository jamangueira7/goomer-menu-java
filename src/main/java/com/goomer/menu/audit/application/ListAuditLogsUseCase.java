package com.goomer.menu.audit.application;

import com.goomer.menu.audit.domain.AuditPeriod;
import com.goomer.menu.menu.domain.RestaurantRepository;
import com.goomer.menu.shared.application.Pagination;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.user.domain.UserErrors.UserNotFoundException;
import com.goomer.menu.user.domain.UserRepository;
import java.util.List;
import java.util.Map;

/**
 * Log de um usuário (o ator) num período, mais recente primeiro. Usuário de outro restaurante ou
 * que nunca existiu é 404; usuário já excluído, mas com log no restaurante, devolve o log
 * normalmente.
 */
public final class ListAuditLogsUseCase {
  public static final int DEFAULT_PER_PAGE = 50;

  private final RestaurantRepository restaurants;
  private final UserRepository users;
  private final AuditLogReader reader;
  private final Clock clock;

  public ListAuditLogsUseCase(
      RestaurantRepository restaurants, UserRepository users, AuditLogReader reader, Clock clock) {
    this.restaurants = restaurants;
    this.users = users;
    this.reader = reader;
    this.clock = clock;
  }

  /**
   * Período e página pedidos.
   *
   * @param dateEnd {@code null} para "até agora"
   */
  public record Query(String dateIni, String dateEnd, Integer page, Integer perPage) {

    public static Query from(String dateIni) {
      return new Query(dateIni, null, null, null);
    }
  }

  public record Page(List<Item> data, ActorUser user, Pagination.Meta meta) {}

  public record Item(
      long id,
      String action,
      String entityType,
      Long entityId,
      Map<String, Object> changes,
      String ip,
      String createdAt) {}

  public record ActorUser(long id, String email) {}

  public Page execute(long restaurantId, long actorUserId, Query query) {
    Pagination pagination = Pagination.of(query.page(), query.perPage(), DEFAULT_PER_PAGE);
    Timezone timezone = restaurants.require(restaurantId).timezone();
    AuditPeriod period = AuditPeriod.of(query.dateIni(), query.dateEnd(), timezone, clock.now());
    String email =
        users
            .find(restaurantId, actorUserId)
            .map(user -> user.email().value())
            .or(() -> reader.lastActorEmail(restaurantId, actorUserId))
            .orElseThrow(() -> new UserNotFoundException(actorUserId));
    AuditLogReader.SearchResult result =
        reader.search(
            new AuditLogReader.Search(
                restaurantId,
                actorUserId,
                period.from(),
                period.until(),
                pagination.page(),
                pagination.perPage()));
    List<Item> data =
        result.items().stream()
            .map(
                entry ->
                    new Item(
                        entry.id(),
                        entry.action(),
                        entry.entityType(),
                        entry.entityId(),
                        entry.changes(),
                        entry.ip(),
                        timezone.localize(entry.createdAt()).iso()))
            .toList();
    return new Page(data, new ActorUser(actorUserId, email), pagination.meta(result.total()));
  }
}
