package com.goomer.menu.usecase;

import static com.goomer.menu.support.Fixtures.actor;
import static com.goomer.menu.support.Fixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.DeleteProductUseCase;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.product.domain.ProductNotFoundException;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.DeletePromotionUseCase;
import com.goomer.menu.promotion.application.GetPromotionUseCase;
import com.goomer.menu.promotion.application.ListPromotionsUseCase;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionOutput;
import com.goomer.menu.promotion.application.UpdatePromotionUseCase;
import com.goomer.menu.promotion.domain.OverlappingPromotionException;
import com.goomer.menu.promotion.domain.PromotionNotFoundException;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.Audit;
import com.goomer.menu.shared.application.WindowData;
import com.goomer.menu.shared.domain.ValidationException;
import com.goomer.menu.support.InMemory;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PromotionUseCasesTest {
  private static final Actor ADMIN = actor(1, 1);
  private static final Actor STRANGER = actor(2, 2, "caio@izakaya.jp");
  private static final PromotionData HAPPY_HOUR =
      new PromotionData("Happy hour", 700, window(3, "18:00", "20:00"));

  private InMemory.Products products;
  private InMemory.Promotions promotions;
  private InMemory.AuditTrail audit;
  private CreatePromotionUseCase create;
  private long chopp;

  @BeforeEach
  void setUp() {
    products = new InMemory.Products();
    promotions = new InMemory.Promotions(products);
    audit = new InMemory.AuditTrail();
    create = new CreatePromotionUseCase(products, promotions, audit.auditor());
    chopp =
        new CreateProductUseCase(products, audit.auditor())
            .execute(ADMIN, ProductData.of("Chopp", 1400, "bebidas"))
            .id();
  }

  private UpdatePromotionUseCase update() {
    return new UpdatePromotionUseCase(products, promotions, audit.auditor());
  }

  private DeletePromotionUseCase remove() {
    return new DeletePromotionUseCase(promotions, audit.auditor());
  }

  private static PromotionData with(String description, List<WindowData> windows) {
    return new PromotionData(description, 700, windows);
  }

  @Test
  void criaELeAPromocaoComPromotionCreatedNoLog() {
    PromotionOutput created = create.execute(ADMIN, chopp, HAPPY_HOUR);

    assertThat(created)
        .isEqualTo(
            new PromotionOutput(
                1, chopp, "Happy hour", 700, List.of(new WindowData(3, "18:00", "20:00"))));
    assertThat(new GetPromotionUseCase(promotions).execute(1, created.id())).isEqualTo(created);
    Audit.Entry entry = audit.last();
    assertThat(entry.action()).isEqualTo("promotion.created");
    assertThat(entry.entityType()).isEqualTo(Audit.EntityType.PROMOTION);
    assertThat(entry.entityId()).isEqualTo(created.id());
    assertThat(ProductUseCasesTest.after(entry))
        .containsEntry("productId", chopp)
        .containsEntry("price", 700)
        .containsEntry("windows", List.of(Map.of("weekday", 3, "start", "18:00", "end", "20:00")));
  }

  @Test
  void janelaSobrepostaDoMesmoProdutoEConflitoEAFalhaNaoGravaLog() {
    create.execute(ADMIN, chopp, HAPPY_HOUR);

    assertThatThrownBy(() -> create.execute(ADMIN, chopp, with("HH", window(3, "19:00", "21:00"))))
        .isInstanceOf(OverlappingPromotionException.class);
    assertThat(audit.actions()).containsExactly("product.created", "promotion.created");
  }

  @Test
  void precoMaiorOuIgualAoNormalERecusado() {
    assertThatThrownBy(
            () ->
                create.execute(
                    ADMIN, chopp, new PromotionData("HH", 1400, window(3, "18:00", "20:00"))))
        .isInstanceOf(ValidationException.class);
  }

  @Test
  void produtoDeOutroRestauranteNaoExiste() {
    assertThatThrownBy(() -> create.execute(STRANGER, chopp, HAPPY_HOUR))
        .isInstanceOf(ProductNotFoundException.class);
  }

  @Test
  void updatePodeManterAsPropriasJanelasMasNaoColidirComOutras() {
    PromotionOutput first = create.execute(ADMIN, chopp, HAPPY_HOUR);
    PromotionOutput second =
        create.execute(ADMIN, chopp, with("Quinta", window(4, "18:00", "20:00")));

    PromotionOutput extended =
        update().execute(ADMIN, first.id(), with("Estendido", window(3, "17:00", "20:00")));

    assertThat(extended.description()).isEqualTo("Estendido");
    assertThat(audit.last().changes())
        .isEqualTo(
            Map.of(
                "before",
                Map.of(
                    "description",
                    "Happy hour",
                    "windows",
                    List.of(Map.of("weekday", 3, "start", "18:00", "end", "20:00"))),
                "after",
                Map.of(
                    "description",
                    "Estendido",
                    "windows",
                    List.of(Map.of("weekday", 3, "start", "17:00", "end", "20:00")))));
    assertThatThrownBy(
            () -> update().execute(ADMIN, second.id(), with("Quinta", window(3, "19:00", "19:30"))))
        .isInstanceOf(OverlappingPromotionException.class);
    assertThatThrownBy(() -> update().execute(STRANGER, first.id(), HAPPY_HOUR))
        .isInstanceOf(PromotionNotFoundException.class);
  }

  @Test
  void promocaoCujoProdutoSumiuNaoPodeSerAtualizada() {
    PromotionOutput created = create.execute(ADMIN, chopp, HAPPY_HOUR);
    // Cenário de corrida: o repositório ainda devolve a promoção, mas o produto já não é do ator.
    InMemory.Products ghost = new InMemory.Products();
    UpdatePromotionUseCase orphan = new UpdatePromotionUseCase(ghost, promotions, audit.auditor());

    assertThatThrownBy(() -> orphan.execute(ADMIN, created.id(), HAPPY_HOUR))
        .hasMessage("Promoção 1 não encontrada.");
  }

  @Test
  void listaComFiltroEExclui() {
    PromotionOutput created = create.execute(ADMIN, chopp, HAPPY_HOUR);
    ListPromotionsUseCase list = new ListPromotionsUseCase(promotions);

    assertThat(list.execute(1, null)).hasSize(1);
    assertThat(list.execute(1, chopp)).hasSize(1);
    assertThat(list.execute(1, 999L)).isEmpty();
    assertThat(list.execute(2, null)).isEmpty();
    assertThatThrownBy(() -> remove().execute(STRANGER, created.id()))
        .isInstanceOf(PromotionNotFoundException.class);
    remove().execute(ADMIN, created.id());
    assertThatThrownBy(() -> new GetPromotionUseCase(promotions).execute(1, created.id()))
        .hasMessage("Promoção 1 não encontrada.");
    assertThat(audit.last().action()).isEqualTo("promotion.deleted");
    assertThat(ProductUseCasesTest.before(audit.last()))
        .containsEntry("description", "Happy hour")
        .containsEntry("price", 700);
  }

  @Test
  void excluirOProdutoLevaAsPromocoesJunto() {
    create.execute(ADMIN, chopp, HAPPY_HOUR);
    new DeleteProductUseCase(products, promotions, audit.auditor()).execute(ADMIN, chopp);

    assertThat(new ListPromotionsUseCase(promotions).execute(1, null)).isEmpty();
  }
}
