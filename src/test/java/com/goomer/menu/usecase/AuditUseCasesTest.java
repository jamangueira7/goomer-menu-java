package com.goomer.menu.usecase;

import static com.goomer.menu.support.Fixtures.actor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.audit.application.ListAuditLogsUseCase;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.ActorUser;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Item;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Page;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Query;
import com.goomer.menu.auth.application.ForgotPasswordUseCase;
import com.goomer.menu.auth.application.ResetPasswordUseCase;
import com.goomer.menu.menu.domain.Restaurant;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.application.Pagination;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.shared.domain.ValidationException;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.InMemory;
import com.goomer.menu.user.application.CreateUserUseCase;
import com.goomer.menu.user.application.CreateUserUseCase.NewUser;
import com.goomer.menu.user.application.DeleteUserUseCase;
import com.goomer.menu.user.application.UserOutput;
import com.goomer.menu.user.domain.UserErrors.UserNotFoundException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AuditUseCasesTest {
  private FixedClock clock;
  private InMemory.AuditTrail audit;
  private InMemory.Users users;
  private InMemory.Products products;
  private InMemory.Menu restaurants;
  private long adminId;

  @BeforeEach
  void setUp() {
    clock = new FixedClock(); // quarta, 2/12/2026, 18:30 em São Paulo
    audit = new InMemory.AuditTrail(clock);
    users = new InMemory.Users();
    products = new InMemory.Products();
    restaurants = new InMemory.Menu(products, new InMemory.Promotions(products));
    restaurants.add(new Restaurant(1, "Bar do João", Timezone.fromString("America/Sao_Paulo")));
    restaurants.add(new Restaurant(2, "Izakaya", Timezone.fromString("Asia/Tokyo")));
    adminId =
        createUser().execute(1, new NewUser("Admin", "admin@bardojoao.com", "goomer123")).id();
  }

  private CreateUserUseCase createUser() {
    return new CreateUserUseCase(users, new InMemory.FakeHasher(), audit.auditor());
  }

  private ListAuditLogsUseCase list() {
    return new ListAuditLogsUseCase(restaurants, users, audit, clock);
  }

  private Actor admin() {
    return actor(1, adminId);
  }

  @Test
  void semNinguemLogadoOProprioUsuarioCriadoAssinaOLog() {
    Audit.Entry entry = audit.get(0);

    assertThat(entry.actor()).isEqualTo(new Actor(adminId, "admin@bardojoao.com", 1, null));
    assertThat(entry.action()).isEqualTo("user.created");
    assertThat(entry.entityId()).isEqualTo(adminId);
    assertThat(entry.changes())
        .isEqualTo(Map.of("after", Map.of("name", "Admin", "email", "admin@bardojoao.com")));
    assertThat(audit.entries.toString()).doesNotContain("goomer123");
  }

  @Test
  void pelaRotaQuemCriaEOAtorDoTokenNuncaGravaSenhaNemHash() {
    createUser().execute(1, new NewUser("Bia", "bia@bardojoao.com", "senha-da-bia"), admin());

    assertThat(audit.get(1).actor().userId()).isEqualTo(adminId);
    assertThat(audit.entries.toString()).doesNotContain("senha-da-bia").doesNotContain("hashed:");
  }

  @Test
  void recuperacaoDeSenhaPedidoETrocaFicamNoLogDoDonoDaContaSemOToken() {
    InMemory.AuthFakes fakes = new InMemory.AuthFakes();
    ForgotPasswordUseCase forgot =
        new ForgotPasswordUseCase(
            users, fakes, fakes, fakes, clock, audit.auditor(), "http://x/reset");
    forgot.execute("admin@bardojoao.com", "10.9.9.9");
    forgot.execute("ninguem@bardojoao.com", "10.9.9.9");
    new ResetPasswordUseCase(users, fakes, new InMemory.FakeHasher(), clock, audit.auditor())
        .execute(fakes.lastToken(), "senha-nova-123", "10.9.9.9");

    assertThat(audit.actions())
        .containsExactly("user.created", "auth.password_reset_requested", "auth.password_reset");
    Audit.Entry requested = audit.get(1);
    assertThat(requested.actor())
        .isEqualTo(new Actor(adminId, "admin@bardojoao.com", 1, "10.9.9.9"));
    assertThat(requested.entityType()).isEqualTo(Audit.EntityType.USER);
    assertThat(requested.entityId()).isEqualTo(adminId);
    assertThat(requested.changes()).isEmpty();
    assertThat(audit.get(2).entityId()).isEqualTo(adminId);
    assertThat(audit.get(2).changes()).isEmpty();
    assertThat(audit.entries.toString()).doesNotContain(fakes.lastToken());
  }

  @Test
  void seOLogFalhaOErroSobe() {
    Auditor broken =
        new Auditor(
            entry -> {
              throw new IllegalStateException("disco cheio");
            },
            audit);
    CreateProductUseCase create = new CreateProductUseCase(products, broken);

    assertThatThrownBy(() -> create.execute(admin(), ProductData.of("Chopp", 1400, "bebidas")))
        .hasMessage("disco cheio");
  }

  @Test
  void changedFieldsGuardaSoOQueMudou() {
    Map<String, Object> before = Map.of("a", 1, "b", List.of(1), "c", "x");
    Map<String, Object> after = Map.of("a", 1, "b", List.of(2), "c", "y");

    assertThat(Audit.changedFields(before, after))
        .isEqualTo(
            Map.of(
                "before", Map.of("b", List.of(1), "c", "x"),
                "after", Map.of("b", List.of(2), "c", "y")));
    assertThat(Audit.EntityType.PROMOTION.value()).isEqualTo("promotion");
  }

  @Nested
  class Listagem {
    @BeforeEach
    void setUp() {
      CreateProductUseCase create = new CreateProductUseCase(products, audit.auditor());
      clock.set("2026-11-25T13:00:00Z"); // 25/11 10:00 local
      create.execute(admin(), ProductData.of("A", 100, "bebidas"));
      clock.set("2026-11-27T02:30:00Z"); // 26/11 23:30 local (27/11 em UTC)
      create.execute(admin(), ProductData.of("B", 100, "bebidas"));
      clock.set("2026-12-02T21:30:00Z");
      create.execute(admin(), ProductData.of("C", 100, "bebidas"));
    }

    @Test
    void filtraPorDiasInclusivosNoFusoDoRestauranteMaisRecentePrimeiro() {
      Page page = list().execute(1, adminId, new Query("2026-11-25", "2026-11-26", null, null));

      assertThat(page.data())
          .extracting(item -> (Object) ((Map<?, ?>) item.changes().get("after")).get("name"))
          .containsExactly("B", "A");
      Item first = page.data().get(0);
      assertThat(first.action()).isEqualTo("product.created");
      assertThat(first.entityType()).isEqualTo("product");
      assertThat(first.ip()).isEqualTo("10.0.0.1");
      assertThat(first.createdAt()).isEqualTo("2026-11-26T23:30:00-03:00");
      assertThat(page.user()).isEqualTo(new ActorUser(adminId, "admin@bardojoao.com"));
      assertThat(page.meta()).isEqualTo(new Pagination.Meta(1, 50, 2));
    }

    @Test
    void semDateEndVaiAteAgoraEPagina() {
      Page all = list().execute(1, adminId, Query.from("2026-11-01"));
      Page second = list().execute(1, adminId, new Query("2026-11-01", null, 2, 2));

      assertThat(all.meta().total()).isEqualTo(4); // user.created + 3 produtos
      assertThat(second.data()).hasSize(2);
      assertThat(second.meta()).isEqualTo(new Pagination.Meta(2, 2, 4));
    }

    @Test
    void usuarioExcluidoAindaTemLogDeOutroRestauranteOuInexistenteE404() {
      UserOutput bia =
          createUser().execute(1, new NewUser("Bia", "bia@bardojoao.com", "senha-da-bia"));
      new DeleteUserUseCase(users, audit.auditor()).execute(admin(), bia.id());

      Page log = list().execute(1, bia.id(), Query.from("2026-12-01"));
      assertThat(log.user()).isEqualTo(new ActorUser(bia.id(), "bia@bardojoao.com"));
      assertThat(log.data()).extracting(Item::action).containsExactly("user.created");
      assertThatThrownBy(() -> list().execute(2, adminId, Query.from("2026-11-01")))
          .isInstanceOf(UserNotFoundException.class);
      assertThatThrownBy(() -> list().execute(1, 999, Query.from("2026-11-01")))
          .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void datasInvalidasEPaginacaoForaDaFaixaSao422() {
      assertThatThrownBy(() -> list().execute(1, adminId, Query.from("2026-02-30")))
          .isInstanceOfSatisfying(
              ValidationException.class, e -> assertThat(e.field()).isEqualTo("dateIni"));
      assertThatThrownBy(
              () -> list().execute(1, adminId, new Query("2026-11-26", "2026-11-25", null, null)))
          .isInstanceOfSatisfying(
              ValidationException.class, e -> assertThat(e.field()).isEqualTo("dateEnd"));
      assertThatThrownBy(() -> list().execute(1, adminId, Query.from("25/11/2026")))
          .isInstanceOf(ValidationException.class);
      assertThatThrownBy(() -> list().execute(1, adminId, new Query("2026-11-25", null, null, 101)))
          .isInstanceOf(ValidationException.class);
      assertThatThrownBy(() -> list().execute(99, adminId, Query.from("2026-11-25")))
          .hasMessageContaining("Restaurante 99");
    }
  }
}
