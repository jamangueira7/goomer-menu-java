package com.goomer.menu.integration;

import static com.goomer.menu.support.Fixtures.actor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.audit.application.ListAuditLogsUseCase;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.ActorUser;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Page;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Query;
import com.goomer.menu.audit.infrastructure.JdbcAuditLog;
import com.goomer.menu.menu.infrastructure.JdbcRestaurantRepository;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.infrastructure.JdbcProductRepository;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.AuditLog;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.TestDatabase;
import com.goomer.menu.support.Wiring;
import com.goomer.menu.user.infrastructure.JdbcUserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** O log de auditoria no Postgres: jsonb, inet, hora do Clock e a mesma transação da escrita. */
class AuditLogTest {
  private JdbcClient jdbc;
  private FixedClock clock;
  private JdbcAuditLog log;

  @BeforeEach
  void setUp() {
    jdbc = TestDatabase.reset();
    clock = new FixedClock();
    log = Wiring.auditLog(clock);
  }

  private CreateProductUseCase createProduct(AuditLog auditLog) {
    return new CreateProductUseCase(
        new JdbcProductRepository(jdbc, Wiring.transactions()), Wiring.auditor(auditLog));
  }

  @Test
  void gravaAEntradaComJsonbInetEAHoraDoClock() {
    createProduct(log)
        .execute(actor(1, 7, "ana@bar.com"), ProductData.of("Chopp", 1400, "bebidas"));

    Map<String, Object> row =
        jdbc.sql(
                "SELECT actor_user_id, actor_email, action, entity_type, entity_id, changes::text"
                    + " AS changes, host(ip) AS ip, created_at FROM audit_logs")
            .query()
            .singleRow();
    assertThat(row)
        .containsEntry("actor_user_id", 7L)
        .containsEntry("actor_email", "ana@bar.com")
        .containsEntry("action", "product.created")
        .containsEntry("entity_type", "product")
        .containsEntry("entity_id", 1L)
        .containsEntry("ip", "10.0.0.1");
    assertThat(Wiring.JSON.readValue((String) row.get("changes"), Map.class))
        .isEqualTo(
            Map.of(
                "after",
                Map.of(
                    "name",
                    "Chopp",
                    "price",
                    1400,
                    "category",
                    "bebidas",
                    "visible",
                    true,
                    "position",
                    1,
                    "availability",
                    List.of())));
    assertThat(
            jdbc.sql("SELECT created_at FROM audit_logs")
                .query(OffsetDateTime.class)
                .single()
                .toInstant())
        .isEqualTo(Instant.parse("2026-12-02T21:30:00Z"));
  }

  @Test
  void seOInsertDoLogFalhaAEscritaEDesfeita() {
    AuditLog failing =
        entry ->
            log.record(
                new Audit.Entry(
                    new Actor(
                        entry.actor().userId(),
                        entry.actor().email(),
                        entry.actor().restaurantId(),
                        "não é um ip"),
                    entry.action(),
                    entry.entityType(),
                    entry.entityId(),
                    entry.changes()));

    assertThatThrownBy(
            () ->
                createProduct(failing)
                    .execute(actor(1, 1), ProductData.of("Chopp", 1400, "bebidas")))
        .isNotNull();
    assertThat(TestDatabase.count("SELECT count(*) FROM products")).isZero();
    assertThat(TestDatabase.count("SELECT count(*) FROM audit_logs")).isZero();
  }

  @Test
  void filtraPorPeriodoNoFusoDoRestaurantePaginaEMantemOLogDeUsuarioExcluido() {
    CreateProductUseCase create = createProduct(log);
    Actor ana = actor(1, 7, "ana@bar.com");
    String[][] moments = {
      {"2026-11-25T03:00:00Z", "Antes"}, // 25/11 00:00 em São Paulo: primeiro instante do dia
      {"2026-11-27T02:59:59Z", "Último"}, // 26/11 23:59:59 em São Paulo
      {"2026-11-27T03:00:00Z", "Depois"}, // 27/11 00:00: já fora
    };
    for (String[] moment : moments) {
      clock.set(moment[0]);
      create.execute(ana, ProductData.of(moment[1], 100, "bebidas"));
    }
    create.execute(actor(2, 7, "ana@bar.com"), ProductData.of("Tóquio", 100, "bebidas"));
    clock.set("2026-12-02T21:30:00Z");

    ListAuditLogsUseCase list =
        new ListAuditLogsUseCase(
            new JdbcRestaurantRepository(jdbc), new JdbcUserRepository(jdbc), log, clock);
    Page page = list.execute(1, 7, new Query("2026-11-25", "2026-11-26", null, null));

    assertThat(page.data())
        .extracting(item -> (Object) ((Map<?, ?>) item.changes().get("after")).get("name"))
        .containsExactly("Último", "Antes");
    assertThat(page.data().get(0).createdAt()).isEqualTo("2026-11-26T23:59:59-03:00");
    assertThat(page.data().get(0).entityId()).isEqualTo(2L);
    // O usuário 7 não existe na tabela users: o e-mail vem do próprio log.
    assertThat(page.user()).isEqualTo(new ActorUser(7, "ana@bar.com"));
    assertThat(list.execute(1, 7, Query.from("2026-11-25")).meta().total()).isEqualTo(3);
    assertThat(list.execute(1, 7, new Query("2026-11-25", null, 3, 1)).data()).hasSize(1);
    assertThatThrownBy(() -> list.execute(1, 8, Query.from("2026-11-25")))
        .hasMessage("Usuário 8 não encontrado.");
  }

  @Test
  void entradaSemEntidadeNemIpVoltaComNulos() {
    log.record(
        new Audit.Entry(
            new Actor(1, "admin@bardojoao.com", 1, null),
            "product.reordered",
            Audit.EntityType.PRODUCT,
            null,
            Map.of("after", Map.of("ids", List.of(3, 1)))));

    var found =
        log.search(
            new com.goomer.menu.audit.application.AuditLogReader.Search(
                1,
                1,
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-03T00:00:00Z"),
                1,
                50));
    assertThat(found.total()).isEqualTo(1);
    assertThat(found.items().get(0).entityId()).isNull();
    assertThat(found.items().get(0).ip()).isNull();
    assertThat(found.items().get(0).changes())
        .isEqualTo(Map.of("after", Map.of("ids", List.of(3, 1))));
  }
}
