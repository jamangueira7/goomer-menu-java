package com.goomer.menu.unit.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.product.domain.Category;
import com.goomer.menu.product.domain.Product;
import com.goomer.menu.product.domain.ProductNotFoundException;
import com.goomer.menu.shared.domain.LocalMoment;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.shared.domain.ValidationException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductTest {
  private static final Product.Changes BASE =
      new Product.Changes(
          "  Chopp 300 ml  ", Money.ofCents(1400), Category.DRINKS, true, List.of());

  private static Product create(Product.Changes changes) {
    return Product.create(1, 1, 1, changes);
  }

  private static Product.Changes named(String name) {
    return new Product.Changes(name, BASE.price(), BASE.category(), true, List.of());
  }

  private static LocalMoment at(String instant) {
    return Timezone.fromString("America/Sao_Paulo").localize(Instant.parse(instant));
  }

  @Test
  void nasceComONomeAparado() {
    Product product = create(BASE);

    assertThat(product.name()).isEqualTo("Chopp 300 ml");
    assertThat(product.price().cents()).isEqualTo(1400);
    assertThat(product.category()).isSameAs(Category.DRINKS);
    assertThat(product.id()).isEqualTo(1);
    assertThat(product.restaurantId()).isEqualTo(1);
    assertThat(product.belongsTo(1)).isTrue();
    assertThat(product.belongsTo(2)).isFalse();
  }

  @Test
  void recusaNomeVazioNomeLongoPrecoZeroEJanelasSobrepostas() {
    assertThatThrownBy(() -> create(named("   "))).hasMessageContaining("obrigatório");
    assertThatThrownBy(() -> create(named("x".repeat(121)))).hasMessageContaining("120 caracteres");
    assertThat(create(named("á".repeat(120))).name()).hasSize(120);
    assertThatThrownBy(
            () ->
                create(
                    new Product.Changes("X", Money.ofCents(0), Category.DRINKS, true, List.of())))
        .hasMessageContaining("maior que zero");
    List<TimeWindow> overlapping =
        List.of(
            TimeWindow.fromStrings(1, "10:00", "12:00"),
            TimeWindow.fromStrings(1, "11:00", "13:00"));
    assertThatThrownBy(
            () ->
                create(
                    new Product.Changes("X", Money.ofCents(1), Category.DRINKS, true, overlapping)))
        .isInstanceOfSatisfying(
            ValidationException.class, e -> assertThat(e.field()).isEqualTo("availability"));
  }

  @Test
  void visibilidadeEPosicao() {
    Product product = create(BASE);
    product.hide();
    assertThat(product.visible()).isFalse();
    product.show();
    assertThat(product.visible()).isTrue();
    product.moveTo(7);
    assertThat(product.position()).isEqualTo(7);
  }

  @Test
  void semJanelasEstaSempreDisponivelComJanelasSoDentroDelas() {
    assertThat(create(BASE).isAvailableAt(at("2026-12-02T21:30:00Z"))).isTrue();

    Product feijoada =
        create(
            new Product.Changes(
                "Feijoada",
                Money.ofCents(6500),
                Category.MAIN_COURSES,
                true,
                List.of(TimeWindow.fromStrings(6, "11:00", "16:00"))));
    assertThat(feijoada.isAvailableAt(at("2026-12-05T15:00:00Z"))).isTrue(); // sábado 12:00
    assertThat(feijoada.isAvailableAt(at("2026-12-05T19:00:00Z"))).isFalse(); // sábado 16:00
    assertThat(feijoada.availability()).hasSize(1);
  }

  @Test
  void restoreNaoRevalidaEStateDevolveTudo() {
    Product.State state =
        new Product.State(
            5,
            2,
            "Como veio do banco ",
            Money.ofCents(100),
            Category.DESSERTS,
            false,
            3,
            List.of());

    Product product = Product.restore(state);

    assertThat(product.name()).isEqualTo("Como veio do banco ");
    assertThat(product.state()).isEqualTo(state);
  }

  @Test
  void categoriaLeOValorTrazORotuloEMantemAOrdemDoCardapio() {
    assertThat(Category.fromString("pratos_principais")).isSameAs(Category.MAIN_COURSES);
    assertThat(Category.MAIN_COURSES.label()).isEqualTo("Pratos principais");
    assertThat(List.of(Category.values()).stream().map(Category::value))
        .containsExactly("entradas", "pratos_principais", "sobremesas", "bebidas");
    assertThatThrownBy(() -> Category.fromString("lanches"))
        .hasMessage(
            "Categoria \"lanches\" inválida. Use: entradas, pratos_principais, sobremesas, bebidas.");
  }

  @Test
  void produtoNaoEncontradoTemMensagemClara() {
    assertThat(new ProductNotFoundException(9)).hasMessage("Produto 9 não encontrado.");
  }
}
