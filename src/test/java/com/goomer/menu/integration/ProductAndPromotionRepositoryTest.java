package com.goomer.menu.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.product.domain.Category;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductRepository.Search;
import com.goomer.menu.product.infrastructure.JdbcProductRepository;
import com.goomer.menu.promotion.domain.OverlappingPromotionException;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.infrastructure.JdbcPromotionRepository;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.support.TestDatabase;
import com.goomer.menu.support.Wiring;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Os repositórios JdbcClient de produtos e promoções contra o Postgres de verdade. */
class ProductAndPromotionRepositoryTest {
  private JdbcClient jdbc;
  private JdbcProductRepository products;
  private JdbcPromotionRepository promotions;

  @BeforeEach
  void setUp() {
    jdbc = TestDatabase.reset();
    products = new JdbcProductRepository(jdbc, Wiring.transactions());
    promotions = new JdbcPromotionRepository(jdbc, Wiring.transactions());
  }

  private Product product(long restaurant, String name, Category category) {
    Product created =
        Product.create(
            products.nextId(),
            restaurant,
            products.lastPosition(restaurant) + 1,
            new Product.Changes(
                name,
                Money.ofCents(1400),
                category,
                true,
                List.of(TimeWindow.fromStrings(6, "11:00", "16:00"))));
    products.save(created);
    return created;
  }

  private Promotion promotion(Product of, String description, List<TimeWindow> windows) {
    return Promotion.create(
        promotions.nextId(),
        of.id(),
        new Promotion.Changes(of.price(), description, Money.ofCents(700), windows));
  }

  @Test
  void gravaEReconstituiProdutoComDisponibilidade() {
    Product saved = product(1, "Feijoada", Category.MAIN_COURSES);
    Product found = products.find(1, saved.id()).orElseThrow();

    assertThat(found.name()).isEqualTo("Feijoada");
    assertThat(found.category()).isSameAs(Category.MAIN_COURSES);
    assertThat(found.availability().get(0).end().format()).isEqualTo("16:00");
    assertThat(products.find(2, saved.id())).isEmpty(); // outro restaurante não enxerga

    found.update(
        new Product.Changes(
            "Feijoada completa", Money.ofCents(7000), Category.MAIN_COURSES, false, List.of()));
    products.save(found);
    Product again = products.find(1, saved.id()).orElseThrow();
    assertThat(again.availability()).isEmpty();
    assertThat(again.visible()).isFalse();
    assertThat(again.price().cents()).isEqualTo(7000);
  }

  @Test
  void buscaComFiltrosPaginaEReordena() {
    Product a = product(1, "A", Category.DRINKS);
    Product b = product(1, "B", Category.DESSERTS);
    Product c = product(1, "C", Category.DRINKS);
    product(2, "Outro", Category.DRINKS);

    assertThat(products.search(1, new Search(null, null, 1, 10)).total()).isEqualTo(3);
    assertThat(products.search(1, new Search(Category.DESSERTS, true, 1, 10)).total()).isEqualTo(1);
    assertThat(products.search(1, new Search(null, false, 1, 10)).total()).isZero();
    assertThat(products.search(1, new Search(null, null, 2, 2)).items().get(0).name())
        .isEqualTo("C");

    Map<Long, Integer> positions = new LinkedHashMap<>();
    positions.put(c.id(), 1);
    positions.put(a.id(), 2);
    positions.put(b.id(), 3);
    products.savePositions(1, positions);
    assertThat(products.idsOf(1)).containsExactly(c.id(), a.id(), b.id());
    assertThat(products.lastPosition(1)).isEqualTo(3);
    assertThat(products.lastPosition(99)).isZero();
  }

  @Test
  void promocaoVaiEVoltaESomeEmCascataComOProduto() {
    Product chopp = product(1, "Chopp", Category.DRINKS);
    Promotion happyHour =
        promotion(
            chopp,
            "Happy hour",
            List.of(
                TimeWindow.fromStrings(3, "18:00", "20:00"),
                TimeWindow.fromStrings(4, "18:00", "20:00")));
    promotions.save(happyHour);

    assertThat(promotions.find(1, happyHour.id()).orElseThrow().windows()).hasSize(2);
    assertThat(promotions.find(2, happyHour.id())).isEmpty();
    assertThat(promotions.ofRestaurant(1, chopp.id())).hasSize(1);
    assertThat(promotions.ofRestaurant(1, null)).hasSize(1);
    assertThat(promotions.ofRestaurant(1, 999L)).isEmpty();
    assertThat(promotions.ofProduct(chopp.id())).hasSize(1);

    products.delete(1, chopp.id());
    assertThat(promotions.ofProduct(chopp.id())).isEmpty();
    assertThat(TestDatabase.count("SELECT count(*) FROM promotion_windows")).isZero();
  }

  @Test
  void oBancoRecusaJanelasSobrepostasDoMesmoProdutoComExcludeUsingGist() {
    Product chopp = product(1, "Chopp", Category.DRINKS);
    promotions.save(
        promotion(chopp, "Primeira", List.of(TimeWindow.fromStrings(3, "18:00", "20:00"))));

    // Sem a checagem do domínio: a restrição do banco é a segunda linha de defesa.
    Promotion second =
        promotion(chopp, "Segunda", List.of(TimeWindow.fromStrings(3, "19:45", "21:00")));
    assertThatThrownBy(() -> promotions.save(second))
        .isInstanceOf(OverlappingPromotionException.class)
        .hasMessage("Já existe outra promoção deste produto nesse dia e horário.");
    assertThat(promotions.ofProduct(chopp.id())).hasSize(1); // a transação foi desfeita

    Promotion adjacent =
        promotion(chopp, "Encostada", List.of(TimeWindow.fromStrings(3, "20:00", "21:00")));
    promotions.save(adjacent);
    assertThat(promotions.ofProduct(chopp.id())).hasSize(2);
    promotions.delete(adjacent.id());
    assertThat(promotions.ofProduct(chopp.id())).hasSize(1);
  }

  @Test
  void checksEEnumProtegemHorariosPrecosECategorias() {
    Product chopp = product(1, "Chopp", Category.DRINKS);
    List<String> invalid =
        List.of(
            "INSERT INTO product_availability VALUES (" + chopp.id() + ", 1, '10:10', '11:00')",
            "INSERT INTO product_availability VALUES (" + chopp.id() + ", 1, '10:00', '10:00')",
            "INSERT INTO product_availability VALUES (" + chopp.id() + ", 7, '10:00', '11:00')",
            "INSERT INTO products (restaurant_id, name, price_cents, category)"
                + " VALUES (1, 'Grátis', 0, 'bebidas')",
            "INSERT INTO products (restaurant_id, name, price_cents, category)"
                + " VALUES (1, 'X', 100, 'lanches')");
    for (String sql : invalid) {
      assertThatThrownBy(() -> jdbc.sql(sql).update()).as(sql).isNotNull();
    }
  }
}
