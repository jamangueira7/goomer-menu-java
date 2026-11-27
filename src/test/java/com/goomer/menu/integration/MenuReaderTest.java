package com.goomer.menu.integration;

import static com.goomer.menu.support.Fixtures.actor;
import static com.goomer.menu.support.Fixtures.window;
import static org.assertj.core.api.Assertions.assertThat;

import com.goomer.menu.menu.application.MenuReader.ActivePromotion;
import com.goomer.menu.menu.application.MenuReader.Item;
import com.goomer.menu.menu.infrastructure.JdbcMenuReader;
import com.goomer.menu.menu.infrastructure.JdbcRestaurantRepository;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.application.ReorderProductsUseCase;
import com.goomer.menu.product.infrastructure.JdbcProductRepository;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.promotion.infrastructure.JdbcPromotionRepository;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.TestDatabase;
import com.goomer.menu.support.Wiring;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A consulta única do cardápio (LEFT JOIN LATERAL) no Postgres. */
class MenuReaderTest {
  private static final Timezone SAO_PAULO = Timezone.fromString("America/Sao_Paulo");

  private JdbcMenuReader reader;
  private JdbcClient jdbc;

  @BeforeEach
  void setUp() {
    jdbc = TestDatabase.reset();
    reader = new JdbcMenuReader(jdbc);
    JdbcProductRepository products = new JdbcProductRepository(jdbc, Wiring.transactions());
    Auditor auditor = Wiring.auditor(new FixedClock());
    CreateProductUseCase create = new CreateProductUseCase(products, auditor);
    long chopp = create.execute(actor(1, 1), ProductData.of("Chopp", 1400, "bebidas")).id();
    long agua = create.execute(actor(1, 1), ProductData.of("Água", 500, "bebidas")).id();
    create.execute(actor(1, 1), ProductData.of("Pudim", 1800, "sobremesas"));
    create.execute(actor(1, 1), ProductData.of("Bolinho", 3200, "entradas"));
    create.execute(actor(1, 1), new ProductData("Escondido", 1000, "entradas", false, null));
    create.execute(
        actor(1, 1),
        new ProductData("Feijoada", 6500, "pratos_principais", null, window(6, "11:00", "16:00")));
    create.execute(actor(2, 2), ProductData.of("De outro restaurante", 1000, "bebidas"));
    new ReorderProductsUseCase(products, auditor).execute(actor(1, 1), List.of(agua, chopp));
    new CreatePromotionUseCase(
            products, new JdbcPromotionRepository(jdbc, Wiring.transactions()), auditor)
        .execute(
            actor(1, 1), chopp, new PromotionData("Happy hour", 700, window(3, "18:00", "20:00")));
  }

  private List<Item> itemsAt(String instant) {
    return reader.itemsAt(1, SAO_PAULO.localize(Instant.parse(instant)));
  }

  private List<String> namesAt(String instant) {
    return itemsAt(instant).stream().map(Item::name).toList();
  }

  @Test
  void filtraOrdenaPorCategoriaEPosicaoEAplicaAPromocaoAtiva() {
    List<Item> items = itemsAt("2026-12-02T21:30:00Z");

    assertThat(items).extracting(Item::name).containsExactly("Bolinho", "Pudim", "Água", "Chopp");
    assertThat(items.get(3).promotion()).isEqualTo(new ActivePromotion("Happy hour", 700, "20:00"));
    assertThat(items.get(2).promotion()).isNull();
  }

  @Test
  void janelaDePromocaoESemiabertaAs2000JaAcabou() {
    assertThat(itemsAt("2026-12-02T23:00:00Z"))
        .filteredOn(item -> item.name().equals("Chopp"))
        .singleElement()
        .extracting(Item::promotion)
        .isNull();
  }

  @Test
  void janelaDeDisponibilidadeDoProduto() {
    assertThat(namesAt("2026-12-02T21:30:00Z")).doesNotContain("Feijoada");
    assertThat(namesAt("2026-12-05T15:00:00Z")).contains("Feijoada");
    assertThat(namesAt("2026-12-05T19:00:00Z")).doesNotContain("Feijoada"); // sábado 16:00
  }

  @Test
  void repositorioDeRestaurantes() {
    JdbcRestaurantRepository restaurants = new JdbcRestaurantRepository(jdbc);

    assertThat(restaurants.find(2).orElseThrow().timezone().name()).isEqualTo("Asia/Tokyo");
    assertThat(restaurants.find(99)).isEmpty();
  }
}
