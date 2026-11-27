package com.goomer.menu.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Log de auditoria, ponta a ponta (os casos do TS mais os do PHP). */
class AuditApiTest extends ApiTestBase {

  private Response logs(String token, long userId, String query) {
    return request("GET", "/api/v1/users/" + userId + "/audit-logs?" + query, null, token);
  }

  private static List<Object> actions(Response response) {
    return response.data().stream().map(e -> e.get("action")).toList();
  }

  @Test
  void produtoEPromocaoCriadosAlteradosEExcluidosAparecemNoLogDoAdmin() {
    String token = login();
    long chopp =
        createProduct(token, Map.of("name", "Chopp", "price", 1400, "category", "bebidas"));
    request(
        "PUT",
        "/api/v1/products/" + chopp,
        Map.of("name", "Chopp 500 ml", "price", 1400, "category", "bebidas"),
        token);
    request("PATCH", "/api/v1/products/" + chopp + "/visibility", Map.of("visible", false), token);
    long promotion =
        request(
                "POST",
                "/api/v1/promotions",
                Map.of(
                    "productId",
                    chopp,
                    "description",
                    "Happy hour",
                    "price",
                    700,
                    "windows",
                    List.of(window(3, "18:00", "20:00"))),
                token)
            .id();
    request(
        "PUT",
        "/api/v1/promotions/" + promotion,
        Map.of(
            "description",
            "Happy hour",
            "price",
            650,
            "windows",
            List.of(window(3, "18:00", "20:00"))),
        token);
    request("PUT", "/api/v1/products/order", Map.of("ids", List.of(chopp)), token);
    long second =
        request(
                "POST",
                "/api/v1/promotions",
                Map.of(
                    "productId",
                    chopp,
                    "description",
                    "Quinta",
                    "price",
                    700,
                    "windows",
                    List.of(window(4, "18:00", "20:00"))),
                token)
            .id();
    assertThat(request("DELETE", "/api/v1/promotions/" + second, null, token).status())
        .isEqualTo(204);
    assertThat(request("DELETE", "/api/v1/products/" + chopp, null, token).status()).isEqualTo(204);

    Response response = logs(token, adminId(), "dateIni=2026-12-02");

    assertThat(response.status()).as(response.body()).isEqualTo(200);
    assertThat(actions(response))
        .as("mais recentes primeiro (mesmo instante: pelo id)")
        .containsExactly(
            "product.deleted",
            "promotion.deleted",
            "promotion.created",
            "product.reordered",
            "promotion.updated",
            "promotion.created",
            "product.visibility_changed",
            "product.updated",
            "product.created",
            "user.created");
    Map<String, Object> deleted = response.data().get(0);
    assertThat(deleted)
        .containsEntry("entityType", "product")
        .containsEntry("entityId", (int) chopp)
        .containsEntry("ip", "10.0.0.1")
        .containsEntry("createdAt", "2026-12-02T18:30:00-03:00");
    @SuppressWarnings("unchecked")
    Map<String, Object> before =
        (Map<String, Object>) ((Map<String, Object>) deleted.get("changes")).get("before");
    assertThat(before).containsEntry("name", "Chopp 500 ml").containsEntry("promotionsDeleted", 1);
    assertThat(response.data().get(4).get("changes"))
        .isEqualTo(Map.of("before", Map.of("price", 700), "after", Map.of("price", 650)));
    assertThat(response.data().get(3).get("entityId")).isNull();
    assertThat(response.data().get(7))
        .containsEntry(
            "changes",
            Map.of("before", Map.of("name", "Chopp"), "after", Map.of("name", "Chopp 500 ml")))
        .containsKey("id");
    assertThat(response.map("user")).isEqualTo(Map.of("id", (int) adminId(), "email", ADMIN_EMAIL));
    assertThat(response.map("meta")).isEqualTo(Map.of("page", 1, "perPage", 50, "total", 10));
    assertThat(response.body())
        .doesNotContain("goomer123")
        .doesNotContain("argon2")
        .doesNotContain("accessToken");
  }

  @Test
  void filtroComESemDateEndNoFusoDoRestaurante() {
    String token = login();
    clock.set("2026-11-25T13:00:00Z");
    createProduct(token, Map.of("name", "A", "price", 100, "category", "bebidas"));
    clock.set("2026-12-01T13:00:00Z");
    String fresh = login();
    createProduct(fresh, Map.of("name", "B", "price", 100, "category", "bebidas"));
    long admin = adminId();

    Response range = logs(fresh, admin, "dateIni=2026-11-25&dateEnd=2026-11-25");
    assertThat(range.data())
        .singleElement()
        .satisfies(
            entry -> {
              @SuppressWarnings("unchecked")
              Map<String, Map<String, Object>> changes =
                  (Map<String, Map<String, Object>>) entry.get("changes");
              assertThat(changes.get("after")).containsEntry("name", "A");
            });
    assertThat(logs(fresh, admin, "dateIni=2026-11-25").map("meta")).containsEntry("total", 2);
    assertThat(token).isNotEqualTo(fresh);

    // Os casos do PHP: dia seguinte, dia sem nada e paginação.
    clock.set("2026-12-02T21:30:00Z");
    String today = login(); // o token de 01/12 já venceu
    assertThat(actions(logs(today, admin, "dateIni=2026-12-01&dateEnd=2026-12-01")))
        .containsExactly("product.created");
    assertThat(actions(logs(today, admin, "dateIni=2026-11-26&dateEnd=2026-11-30"))).isEmpty();
    assertThat(logs(today, admin, "dateIni=2026-11-01&page=2&perPage=2").data()).hasSize(1);
  }

  @Test
  void usuarioExcluidoAindaTemLogOutroRestauranteE404SemTokenE401DatasInvalidasSao422() {
    String token = login();
    long bia =
        request(
                "POST",
                "/api/v1/users",
                Map.of("name", "Bia", "email", "bia@bardojoao.com", "password", "senha-da-bia"),
                token)
            .id();
    String biaToken = login("bia@bardojoao.com", "senha-da-bia");
    createProduct(biaToken, Map.of("name", "Da Bia", "price", 100, "category", "bebidas"));
    request("DELETE", "/api/v1/users/" + bia, null, token);

    Response deleted = logs(token, bia, "dateIni=2026-12-02");
    assertThat(deleted.status()).isEqualTo(200);
    assertThat(deleted.map("user"))
        .isEqualTo(Map.of("id", (int) bia, "email", "bia@bardojoao.com"));
    assertThat(actions(deleted)).containsExactly("product.created");
    Response adminLog = logs(token, adminId(), "dateIni=2026-12-02");
    assertThat(actions(adminLog)).containsExactly("user.deleted", "user.created", "user.created");
    assertThat(adminLog.body()).doesNotContain("senha-da-bia").doesNotContain(biaToken);

    db.sql(
            "INSERT INTO users (restaurant_id, name, email, password_hash)"
                + " VALUES (2, 'Caio', 'caio@izakaya.jp', 'x')")
        .update();
    long foreign =
        db.sql("SELECT id FROM users WHERE email = 'caio@izakaya.jp'").query(Long.class).single();
    assertThat(logs(token, foreign, "dateIni=2026-12-02").status()).isEqualTo(404);
    assertThat(logs(token, 999, "dateIni=2026-12-02").status()).isEqualTo(404);
    assertThat(logs(null, bia, "dateIni=2026-12-02").status()).isEqualTo(401);

    Map<String, String> invalid =
        Map.of(
            "", "dateIni",
            "dateIni=02/12/2026", "dateIni",
            "dateIni=2026-02-30", "dateIni",
            "dateIni=ontem", "dateIni",
            "dateIni=2026-12-02&dateEnd=ontem", "dateEnd",
            "dateIni=2026-12-02&dateEnd=2026-12-01", "dateEnd",
            "dateIni=2026-12-02&perPage=abc", "perPage");
    invalid.forEach(
        (query, field) -> {
          Response problem = logs(token, adminId(), query);
          assertThat(problem.status()).as(query).isEqualTo(422);
          assertThat(problem.map("errors")).as(query).containsKey(field);
        });
  }

  @Test
  void recuperacaoDeSenhaEntraNoLogDoDonoDaConta() {
    request("POST", "/api/v1/auth/forgot-password", Map.of("email", ADMIN_EMAIL));
    String token = login();

    assertThat(actions(logs(token, adminId(), "dateIni=2026-12-02")))
        .containsExactly("auth.password_reset_requested", "user.created");
  }
}
