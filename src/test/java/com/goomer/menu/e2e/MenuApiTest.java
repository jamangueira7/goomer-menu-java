package com.goomer.menu.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Cardápio público, ponta a ponta. */
class MenuApiTest extends ApiTestBase {

  private static Map<String, Object> product(long id, String name, int price, Object promotion) {
    Map<String, Object> product = new HashMap<>();
    product.put("id", (int) id);
    product.put("name", name);
    product.put("price", price);
    product.put("promotion", promotion);
    return product;
  }

  @Test
  void quartaAs1830ComOHappyHourAtivoSemToken() {
    String token = login();
    long chopp =
        createProduct(token, Map.of("name", "Chopp 300 ml", "price", 1400, "category", "bebidas"));
    createProduct(token, Map.of("name", "Bolinho", "price", 3200, "category", "entradas"));
    createProduct(
        token,
        Map.of(
            "name", "Secreto", "price", 9900, "category", "pratos_principais", "visible", false));
    createProduct(
        token,
        Map.of(
            "name",
            "Feijoada",
            "price",
            6500,
            "category",
            "pratos_principais",
            "availability",
            List.of(window(6, "11:00", "16:00"))));
    request(
        "POST",
        "/api/v1/promotions",
        Map.of(
            "productId",
            chopp,
            "description",
            "Happy hour: chopp pela metade do preço",
            "price",
            700,
            "windows",
            List.of(window(3, "18:00", "20:00"))),
        token);

    Response response = request("GET", "/api/v1/restaurants/1/menu");

    assertThat(response.status()).isEqualTo(200);
    assertThat(response.json())
        .isEqualTo(
            Map.of(
                "restaurant",
                    Map.of("id", 1, "name", "Bar do João", "timezone", "America/Sao_Paulo"),
                "generatedAt", "2026-12-02T18:30:00-03:00",
                "categories",
                    List.of(
                        Map.of(
                            "key", "entradas",
                            "name", "Entradas",
                            "products", List.of(product(chopp + 1, "Bolinho", 3200, null))),
                        Map.of(
                            "key", "bebidas",
                            "name", "Bebidas",
                            "products",
                                List.of(
                                    product(
                                        chopp,
                                        "Chopp 300 ml",
                                        1400,
                                        Map.of(
                                            "description",
                                            "Happy hour: chopp pela metade do preço",
                                            "price",
                                            700,
                                            "endsAt",
                                            "20:00")))))));
  }

  @Test
  void depoisDoHappyHourERestauranteDesconhecido() {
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
    clock.set("2026-12-02T23:00:00Z");

    Response menu = request("GET", "/api/v1/restaurants/1/menu");

    assertThat(menu.json().get("categories"))
        .isEqualTo(
            List.of(
                Map.of(
                    "key", "bebidas",
                    "name", "Bebidas",
                    "products", List.of(product(chopp, "Chopp", 1400, null)))));
    assertThat(request("GET", "/api/v1/restaurants/99/menu").status()).isEqualTo(404);
    assertThat(request("GET", "/api/v1/restaurants/x/menu").status()).isEqualTo(404);
  }
}
