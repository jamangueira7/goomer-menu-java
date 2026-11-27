package com.goomer.menu.usecase;

import static com.goomer.menu.support.Fixtures.actor;
import static com.goomer.menu.support.Fixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.product.application.ChangeProductVisibilityUseCase;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.DeleteProductUseCase;
import com.goomer.menu.product.application.GetProductUseCase;
import com.goomer.menu.product.application.ListProductsUseCase;
import com.goomer.menu.product.application.ProductDtos.ListProductsQuery;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.application.ProductDtos.ProductOutput;
import com.goomer.menu.product.application.ReorderProductsUseCase;
import com.goomer.menu.product.application.UpdateProductUseCase;
import com.goomer.menu.product.domain.ProductNotFoundException;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.WindowData;
import com.goomer.menu.shared.domain.ValidationException;
import com.goomer.menu.support.InMemory;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductUseCasesTest {
  private static final Actor ADMIN = actor(1, 1);
  private static final Actor STRANGER = actor(2, 2, "caio@izakaya.jp");

  private InMemory.Products products;
  private InMemory.Promotions promotions;
  private InMemory.AuditTrail audit;
  private CreateProductUseCase create;

  @BeforeEach
  void setUp() {
    products = new InMemory.Products();
    promotions = new InMemory.Promotions(products);
    audit = new InMemory.AuditTrail();
    create = new CreateProductUseCase(products, audit.auditor());
  }

  private ProductOutput chopp() {
    return create.execute(ADMIN, ProductData.of("Chopp", 1400, "bebidas"));
  }

  private UpdateProductUseCase update() {
    return new UpdateProductUseCase(products, audit.auditor());
  }

  private ChangeProductVisibilityUseCase visibility() {
    return new ChangeProductVisibilityUseCase(products, audit.auditor());
  }

  private ReorderProductsUseCase reorder() {
    return new ReorderProductsUseCase(products, audit.auditor());
  }

  private DeleteProductUseCase remove() {
    return new DeleteProductUseCase(products, promotions, audit.auditor());
  }

  @Test
  void criaNaProximaPosicaoDevolveASaidaEGravaProductCreated() {
    chopp();
    ProductOutput output =
        create.execute(
            ADMIN,
            new ProductData(
                "Feijoada", 6500, "pratos_principais", false, window(6, "11:00", "16:00")));

    assertThat(output)
        .isEqualTo(
            new ProductOutput(
                2,
                "Feijoada",
                6500,
                "pratos_principais",
                false,
                2,
                List.of(new WindowData(6, "11:00", "16:00"))));
    Audit.Entry entry = audit.get(1);
    assertThat(entry.actor()).isEqualTo(ADMIN);
    assertThat(entry.action()).isEqualTo("product.created");
    assertThat(entry.entityType()).isEqualTo(Audit.EntityType.PRODUCT);
    assertThat(entry.entityId()).isEqualTo(2L);
    assertThat(after(entry))
        .containsEntry("name", "Feijoada")
        .containsEntry("price", 6500)
        .containsEntry("visible", false)
        .containsEntry("position", 2)
        .containsEntry(
            "availability", List.of(Map.of("weekday", 6, "start", "11:00", "end", "16:00")));
  }

  @Test
  void recusaCategoriaEJanelaInvalidasSemGravarLog() {
    assertThatThrownBy(() -> create.execute(ADMIN, ProductData.of("X", 100, "lanches")))
        .isInstanceOf(ValidationException.class);
    assertThatThrownBy(
            () ->
                create.execute(
                    ADMIN, new ProductData("X", 100, "bebidas", null, window(1, "10:10", "11:00"))))
        .hasMessage("Os minutos só aceitam 00, 15, 30 ou 45.");
    assertThat(products.items).isEmpty();
    assertThat(audit.entries).isEmpty();
  }

  @Test
  void atualizaDetalhaEMudaAVisibilidadeSoNoRestauranteDonoComDeParaNoLog() {
    long id = chopp().id();
    ProductOutput updated =
        update().execute(ADMIN, id, ProductData.of("Chopp 500 ml", 1900, "bebidas"));
    ProductOutput hidden = visibility().execute(ADMIN, id, false);
    ProductOutput shown = visibility().execute(ADMIN, id, true);

    assertThat(updated.name()).isEqualTo("Chopp 500 ml");
    assertThat(hidden.visible()).isFalse();
    assertThat(shown.visible()).isTrue();
    assertThat(new GetProductUseCase(products).execute(1, id).price()).isEqualTo(1900);
    assertThatThrownBy(() -> new GetProductUseCase(products).execute(2, id))
        .isInstanceOf(ProductNotFoundException.class);
    assertThatThrownBy(() -> visibility().execute(STRANGER, id, false))
        .isInstanceOf(ProductNotFoundException.class);

    assertThat(audit.get(1).changes())
        .isEqualTo(
            Map.of(
                "before", Map.of("name", "Chopp", "price", 1400),
                "after", Map.of("name", "Chopp 500 ml", "price", 1900)));
    assertThat(audit.get(2).action()).isEqualTo("product.visibility_changed");
    assertThat(audit.get(2).changes())
        .isEqualTo(Map.of("before", Map.of("visible", true), "after", Map.of("visible", false)));
    assertThat(audit.actions()).hasSize(4);
  }

  @Test
  void atualizarProdutoDeOutroRestauranteE404ENaoGeraLog() {
    long id = chopp().id();

    assertThatThrownBy(() -> update().execute(STRANGER, id, ProductData.of("X", 1, "bebidas")))
        .hasMessage("Produto 1 não encontrado.");
    assertThat(audit.actions()).containsExactly("product.created");
  }

  @Test
  void listaComFiltrosEPaginacao() {
    chopp();
    create.execute(ADMIN, ProductData.of("Pudim", 1800, "sobremesas"));
    create.execute(ADMIN, new ProductData("Água", 500, "bebidas", false, null));
    create.execute(STRANGER, ProductData.of("De outro", 500, "bebidas"));
    ListProductsUseCase list = new ListProductsUseCase(products);

    assertThat(list.execute(1, ListProductsQuery.all()).total()).isEqualTo(3);
    assertThat(list.execute(1, new ListProductsQuery("bebidas", null, null, null)).items())
        .extracting(ProductOutput::name)
        .containsExactly("Chopp", "Água");
    assertThat(list.execute(1, new ListProductsQuery(null, false, null, null)).items())
        .extracting(ProductOutput::name)
        .containsExactly("Água");
    var second = list.execute(1, new ListProductsQuery(null, null, 2, 2));
    assertThat(second.page()).isEqualTo(2);
    assertThat(second.perPage()).isEqualTo(2);
    assertThat(second.total()).isEqualTo(3);
    assertThat(second.items()).extracting(ProductOutput::name).containsExactly("Água");
    assertThatThrownBy(() -> list.execute(1, new ListProductsQuery(null, null, null, 101)))
        .isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> list.execute(1, new ListProductsQuery(null, null, null, 0)))
        .isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> list.execute(1, new ListProductsQuery(null, null, 0, null)))
        .hasMessage("page precisa ser >= 1 e perPage entre 1 e 100.");
    assertThatThrownBy(() -> list.execute(1, new ListProductsQuery("lanches", null, null, null)))
        .isInstanceOf(ValidationException.class);
  }

  @Test
  void reordenarColocaOsIdsListadosPrimeiroERegistraAListaPedida() {
    long a = chopp().id();
    long b = create.execute(ADMIN, ProductData.of("B", 100, "bebidas")).id();
    long c = create.execute(ADMIN, ProductData.of("C", 100, "bebidas")).id();

    reorder().execute(ADMIN, List.of(c));

    assertThat(products.idsOf(1)).containsExactly(c, a, b);
    assertThat(audit.last().action()).isEqualTo("product.reordered");
    assertThat(audit.last().entityId()).isNull();
    assertThat(audit.last().changes()).isEqualTo(Map.of("after", Map.of("ids", List.of(c))));
  }

  @Test
  void reordenarValidaAListaDeIds() {
    long id = chopp().id();
    long other = create.execute(STRANGER, ProductData.of("Outro", 100, "bebidas")).id();

    assertThatThrownBy(() -> reorder().execute(ADMIN, List.of()))
        .hasMessageContaining("ao menos um id");
    assertThatThrownBy(() -> reorder().execute(ADMIN, List.of(id, id)))
        .hasMessageContaining("repetições");
    assertThatThrownBy(() -> reorder().execute(ADMIN, List.of(id, 999L, other)))
        .hasMessage("Produtos inexistentes: 999, 2.");
    assertThat(audit.actions()).doesNotContain("product.reordered");
  }

  @Test
  void excluiSoOQueEDoRestauranteEContaAsPromocoesQueCairamJunto() {
    long id = chopp().id();
    new CreatePromotionUseCase(products, promotions, audit.auditor())
        .execute(ADMIN, id, new PromotionData("Happy hour", 700, window(3, "18:00", "20:00")));

    assertThatThrownBy(() -> remove().execute(STRANGER, id))
        .isInstanceOf(ProductNotFoundException.class);
    remove().execute(ADMIN, id);

    assertThat(products.items).isEmpty();
    assertThat(audit.last().action()).isEqualTo("product.deleted");
    assertThat(audit.last().entityId()).isEqualTo(id);
    assertThat(before(audit.last()))
        .containsEntry("name", "Chopp")
        .containsEntry("price", 1400)
        .containsEntry("promotionsDeleted", 1);
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> after(Audit.Entry entry) {
    return (Map<String, Object>) entry.changes().get("after");
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> before(Audit.Entry entry) {
    return (Map<String, Object>) entry.changes().get("before");
  }
}
