package com.goomer.menu.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Produtos e promoções, ponta a ponta (porte direto dos testes PHP e TS). */
class ProductsAndPromotionsApiTest extends ApiTestBase {
  private static final String PROBLEM_JSON = "application/problem+json";

  @Test
  void rotasProtegidasExigemTokenValido() {
    for (String url : List.of("/api/v1/products", "/api/v1/promotions", "/api/v1/users")) {
      Response response = request("GET", url);
      assertThat(response.status()).as(url).isEqualTo(401);
      assertThat(response.header("Content-Type")).startsWith(PROBLEM_JSON);
      assertThat(response.header("WWW-Authenticate")).isEqualTo("Bearer");
      assertThat(response.json())
          .containsEntry("status", 401)
          .containsEntry("detail", "Envie o header Authorization: Bearer <token>.");
    }
    Response garbage = request("GET", "/api/v1/products", null, "lixo");
    assertThat(garbage.status()).isEqualTo(401);
    assertThat(garbage.json()).containsEntry("detail", "Token inválido ou vencido.");

    String token = login();
    clock.advanceMinutes(61);
    assertThat(request("GET", "/api/v1/products", null, token).status())
        .as("token vencido")
        .isEqualTo(401);
  }

  @Test
  void loginComSenhaErradaE401CorpoErradoE422JsonQuebradoE400() {
    Response wrong =
        request("POST", "/api/v1/auth/login", Map.of("email", ADMIN_EMAIL, "password", "errada"));
    assertThat(wrong.status()).isEqualTo(401);
    assertThat(wrong.json()).containsEntry("detail", "E-mail ou senha inválidos.");
    Response badType = request("POST", "/api/v1/auth/login", Map.of("email", 1));
    assertThat(badType.status()).isEqualTo(422);
    assertThat(badType.map("errors")).containsEntry("email", "Precisa ser do tipo texto.");
    Response missing = request("POST", "/api/v1/auth/login", "");
    assertThat(missing.status()).isEqualTo(422);
    assertThat(missing.map("errors"))
        .containsEntry("email", "Obrigatório.")
        .containsEntry("password", "Obrigatório.");
    Response broken = request("POST", "/api/v1/auth/login", "{não é json");
    assertThat(broken.status()).isEqualTo(400);
    assertThat(broken.json())
        .containsEntry("title", "Bad Request")
        .containsEntry("detail", "O corpo da requisição não é um JSON válido.");
  }

  @Test
  void crudDeProduto() {
    String token = login();
    Response create =
        request(
            "POST",
            "/api/v1/products",
            Map.of(
                "name",
                "Chopp 300 ml",
                "price",
                1400,
                "category",
                "bebidas",
                "availability",
                List.of(window(3, "17:00", "23:00"))),
            token);
    assertThat(create.status()).isEqualTo(201);
    long id = create.id();
    assertThat(create.header("Location")).isEqualTo("/api/v1/products/" + id);
    assertThat(create.json()).containsEntry("visible", true).containsEntry("position", 1);
    String url = "/api/v1/products/" + id;

    assertThat(request("GET", url, null, token).json()).containsEntry("name", "Chopp 300 ml");
    Response put =
        request(
            "PUT",
            url,
            Map.of("name", "Chopp 500 ml", "price", 1900, "category", "bebidas"),
            token);
    assertThat(put.status()).isEqualTo(200);
    assertThat(put.json().get("availability")).isEqualTo(List.of());
    Response hide = request("PATCH", url + "/visibility", Map.of("visible", false), token);
    assertThat(hide.json()).containsEntry("visible", false);
    Response list = request("GET", "/api/v1/products?visible=false&category=bebidas", null, token);
    assertThat(list.map("meta")).isEqualTo(Map.of("page", 1, "perPage", 20, "total", 1));
    assertThat(request("DELETE", url, null, token).status()).isEqualTo(204);
    assertThat(request("GET", url, null, token).status()).isEqualTo(404);
    assertThat(request("GET", "/api/v1/products/abc", null, token).status()).isEqualTo(404);
  }

  @Test
  void errosDeValidacaoSaemEmProblemDetails() {
    String token = login();
    Response response =
        request(
            "POST",
            "/api/v1/products",
            Map.of("name", "X", "price", "10", "category", "bebidas"),
            token);
    assertThat(response.status()).isEqualTo(422);
    assertThat(response.header("Content-Type")).startsWith(PROBLEM_JSON);
    assertThat(response.json())
        .containsEntry("type", "about:blank")
        .containsEntry("title", "Unprocessable Entity")
        .containsEntry("status", 422)
        .containsEntry("instance", "/api/v1/products");
    assertThat(response.map("errors")).containsEntry("price", "Precisa ser do tipo inteiro.");

    Response badTime =
        request(
            "POST",
            "/api/v1/products",
            Map.of(
                "name",
                "X",
                "price",
                100,
                "category",
                "bebidas",
                "availability",
                List.of(window(1, "10:10", "11:00"))),
            token);
    assertThat(badTime.status()).isEqualTo(422);
    assertThat(badTime.map("errors"))
        .containsEntry("start", "Os minutos só aceitam 00, 15, 30 ou 45.");
    Response category =
        request(
            "POST",
            "/api/v1/products",
            Map.of("name", "X", "price", 100, "category", "lanches"),
            token);
    assertThat(category.status()).isEqualTo(422);
    assertThat(category.map("errors")).containsKey("category");
    Response visible = request("GET", "/api/v1/products?visible=talvez", null, token);
    assertThat(visible.status()).isEqualTo(422);
    assertThat(visible.map("errors"))
        .containsEntry("visible", "Use um destes valores: true, false, 1, 0.");
    Map<String, Object> nested = new HashMap<>();
    nested.put("name", "X");
    nested.put("price", 100);
    nested.put("category", "bebidas");
    nested.put("availability", List.of(Map.of("weekday", 1, "start", "10:00")));
    assertThat(request("POST", "/api/v1/products", nested, token).map("errors"))
        .containsEntry("availability[0].end", "Obrigatório.");
  }

  @Test
  void produtosDeOutroRestauranteSaoInvisiveis() {
    db.sql(
            "INSERT INTO products (restaurant_id, name, price_cents, category)"
                + " VALUES (2, 'Lámen', 4500, 'pratos_principais')")
        .update();
    long foreignId =
        db.sql("SELECT id FROM products WHERE restaurant_id = 2").query(Long.class).single();
    String token = login();

    assertThat(request("GET", "/api/v1/products/" + foreignId, null, token).status())
        .isEqualTo(404);
    assertThat(request("DELETE", "/api/v1/products/" + foreignId, null, token).status())
        .isEqualTo(404);
    assertThat(request("GET", "/api/v1/products", null, token).map("meta"))
        .isEqualTo(Map.of("page", 1, "perPage", 20, "total", 0));
  }

  @Test
  void reordenaOsProdutos() {
    String token = login();
    long a = createProduct(token, Map.of("name", "A", "price", 100, "category", "bebidas"));
    long b = createProduct(token, Map.of("name", "B", "price", 100, "category", "bebidas"));

    assertThat(
            request("PUT", "/api/v1/products/order", Map.of("ids", List.of(b, a)), token).status())
        .isEqualTo(204);
    assertThat(request("GET", "/api/v1/products", null, token).data())
        .extracting(p -> ((Number) p.get("id")).longValue())
        .containsExactly(b, a);
    assertThat(
            request("PUT", "/api/v1/products/order", Map.of("ids", List.of(999)), token).status())
        .isEqualTo(422);
  }

  @Test
  void regrasECrudDePromocao() {
    String token = login();
    long chopp =
        createProduct(token, Map.of("name", "Chopp", "price", 1400, "category", "bebidas"));
    Map<String, Object> happyHour =
        Map.of(
            "productId",
            chopp,
            "description",
            "Happy hour",
            "price",
            700,
            "windows",
            List.of(window(3, "18:00", "20:00")));

    Response create = request("POST", "/api/v1/promotions", happyHour, token);
    assertThat(create.status()).as(create.body()).isEqualTo(201);
    long id = create.id();
    assertThat(create.header("Location")).isEqualTo("/api/v1/promotions/" + id);

    Response overlap =
        request(
            "POST",
            "/api/v1/promotions",
            with(happyHour, "windows", List.of(window(3, "19:00", "21:00"))),
            token);
    assertThat(overlap.status()).isEqualTo(409);
    assertThat(overlap.json())
        .containsEntry("detail", "Janela sobreposta à promoção " + id + " (dia 3, 18:00–20:00).");
    assertThat(
            request("POST", "/api/v1/promotions", with(happyHour, "price", 1400), token).status())
        .as("preço >= normal")
        .isEqualTo(422);
    assertThat(
            request(
                    "POST",
                    "/api/v1/promotions",
                    with(happyHour, "windows", List.of(window(4, "18:00", "18:10"))),
                    token)
                .status())
        .as("15 min")
        .isEqualTo(422);
    assertThat(
            request(
                    "POST",
                    "/api/v1/promotions",
                    with(happyHour, "windows", List.of(window(5, "22:00", "02:00"))),
                    token)
                .status())
        .as("meia-noite")
        .isEqualTo(422);
    assertThat(
            request("POST", "/api/v1/promotions", with(happyHour, "productId", 999), token)
                .status())
        .isEqualTo(404);

    Response put =
        request(
            "PUT",
            "/api/v1/promotions/" + id,
            Map.of(
                "description",
                "Happy hour estendido",
                "price",
                650,
                "windows",
                List.of(window(3, "17:00", "20:00"))),
            token);
    assertThat(put.status()).as(put.body()).isEqualTo(200);
    assertThat(request("GET", "/api/v1/promotions/" + id, null, token).json())
        .containsEntry("description", "Happy hour estendido");
    assertThat(request("GET", "/api/v1/promotions?productId=" + chopp, null, token).data())
        .hasSize(1);
    assertThat(request("DELETE", "/api/v1/promotions/" + id, null, token).status()).isEqualTo(204);
    assertThat(request("GET", "/api/v1/promotions/" + id, null, token).status()).isEqualTo(404);
  }

  @Test
  void excluirOProdutoExcluiAsPromocoesDele() {
    String token = login();
    long chopp =
        createProduct(token, Map.of("name", "Chopp", "price", 1400, "category", "bebidas"));
    request(
        "POST",
        "/api/v1/promotions",
        Map.of(
            "productId",
            chopp,
            "description",
            "HH",
            "price",
            700,
            "windows",
            List.of(window(3, "18:00", "20:00"))),
        token);
    request("DELETE", "/api/v1/products/" + chopp, null, token);

    assertThat(request("GET", "/api/v1/promotions", null, token).data()).isEmpty();
  }

  @Test
  void rotaDesconhecidaE404EMetodoErradoE405() {
    Response unknown = request("GET", "/api/v1/nada");
    assertThat(unknown.status()).isEqualTo(404);
    assertThat(unknown.json()).containsEntry("detail", "Rota GET /api/v1/nada não encontrada.");
    Response wrongMethod = request("DELETE", "/api/v1/auth/login");
    assertThat(wrongMethod.status()).isEqualTo(405);
    assertThat(wrongMethod.header("Allow")).isEqualTo("POST");
  }

  private static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
    Map<String, Object> copy = new HashMap<>(base);
    copy.put(key, value);
    return copy;
  }
}
