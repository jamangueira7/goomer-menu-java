package com.goomer.menu.usecase;

import static com.goomer.menu.support.Fixtures.actor;
import static com.goomer.menu.support.Fixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.menu.application.GetMenuUseCase;
import com.goomer.menu.menu.application.GetMenuUseCase.Menu;
import com.goomer.menu.menu.application.GetMenuUseCase.MenuCategory;
import com.goomer.menu.menu.application.GetMenuUseCase.MenuProduct;
import com.goomer.menu.menu.application.GetMenuUseCase.MenuRestaurant;
import com.goomer.menu.menu.application.MenuReader.ActivePromotion;
import com.goomer.menu.menu.domain.Restaurant;
import com.goomer.menu.menu.domain.RestaurantNotFoundException;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.InMemory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** O cardápio com relógio fixo em fusos diferentes. */
class GetMenuTest {
  private InMemory.Menu menu;
  private FixedClock clock;
  private long chopp;

  @BeforeEach
  void setUp() {
    InMemory.Products products = new InMemory.Products();
    InMemory.Promotions promotions = new InMemory.Promotions(products);
    menu = new InMemory.Menu(products, promotions);
    menu.add(new Restaurant(1, "Bar do João", Timezone.fromString("America/Sao_Paulo")));
    menu.add(new Restaurant(2, "Izakaya", Timezone.fromString("Asia/Tokyo")));
    clock = new FixedClock(); // quarta, 18:30 em São Paulo

    Auditor auditor = new InMemory.AuditTrail().auditor();
    CreateProductUseCase create = new CreateProductUseCase(products, auditor);
    chopp = create.execute(actor(1, 1), ProductData.of("Chopp 300 ml", 1400, "bebidas")).id();
    create.execute(actor(1, 1), ProductData.of("Pudim", 1800, "sobremesas"));
    create.execute(actor(1, 1), ProductData.of("Bolinho", 3200, "entradas"));
    create.execute(actor(1, 1), new ProductData("Escondido", 1000, "entradas", false, null));
    create.execute(
        actor(1, 1),
        new ProductData("Feijoada", 6500, "pratos_principais", null, window(6, "11:00", "16:00")));
    create.execute(
        actor(2, 2),
        new ProductData("Lámen", 4500, "pratos_principais", null, window(4, "06:00", "07:00")));
    new CreatePromotionUseCase(products, promotions, auditor)
        .execute(
            actor(1, 1),
            chopp,
            new PromotionData(
                "Happy hour: chopp pela metade do preço", 700, window(3, "18:00", "20:00")));
  }

  private Menu menuOf(long restaurant) {
    return new GetMenuUseCase(menu, menu, clock).execute(restaurant);
  }

  @Test
  void quartaAs1830HappyHourAtivoInvisivelEIndisponivelFora() {
    Menu result = menuOf(1);

    assertThat(result.restaurant())
        .isEqualTo(new MenuRestaurant(1, "Bar do João", "America/Sao_Paulo"));
    assertThat(result.generatedAt()).isEqualTo("2026-12-02T18:30:00-03:00");
    assertThat(result.categories())
        .extracting(MenuCategory::name)
        .containsExactly("Entradas", "Sobremesas", "Bebidas");
    assertThat(result.categories().get(0).key()).isEqualTo("entradas");
    assertThat(result.categories().get(0).products())
        .extracting(MenuProduct::name)
        .containsExactly("Bolinho");
    assertThat(result.categories().get(2).products().get(0))
        .isEqualTo(
            new MenuProduct(
                chopp,
                "Chopp 300 ml",
                1400,
                new ActivePromotion("Happy hour: chopp pela metade do preço", 700, "20:00")));
  }

  @Test
  void aPromocaoAcabaNoFimDaJanela() {
    clock.set("2026-12-02T23:00:00Z"); // 20:00 local

    assertThat(menuOf(1).categories().get(2).products().get(0).promotion()).isNull();
  }

  @Test
  void feijoadaApareceNoSabadoDoAlmoco() {
    clock.set("2026-12-05T15:00:00Z"); // sábado, 12:00 local

    assertThat(menuOf(1).categories()).extracting(MenuCategory::name).contains("Pratos principais");
  }

  @Test
  void usaOFusoDoRestauranteOMesmoInstanteEQuinta0630EmToquio() {
    Menu result = menuOf(2);

    assertThat(result.generatedAt()).isEqualTo("2026-12-03T06:30:00+09:00");
    assertThat(result.categories().get(0).products().get(0).name()).isEqualTo("Lámen");
  }

  @Test
  void restauranteInexistente() {
    assertThatThrownBy(() -> menuOf(99)).isInstanceOf(RestaurantNotFoundException.class);
  }
}
