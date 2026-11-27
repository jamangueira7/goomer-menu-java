package com.goomer.menu.unit.promotion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.promotion.domain.OverlappingPromotionException;
import com.goomer.menu.promotion.domain.Promotion;
import com.goomer.menu.promotion.domain.PromotionNotFoundException;
import com.goomer.menu.shared.domain.ConflictException;
import com.goomer.menu.shared.domain.LocalMoment;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.shared.domain.ValidationException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PromotionTest {
  private static final List<TimeWindow> WEDNESDAY =
      List.of(TimeWindow.fromStrings(3, "18:00", "20:00"));

  private static Promotion.Changes happyHour(
      String description, int price, List<TimeWindow> windows) {
    return new Promotion.Changes(Money.ofCents(1400), description, Money.ofCents(price), windows);
  }

  private static final Promotion.Changes HAPPY_HOUR = happyHour(" Happy hour ", 700, WEDNESDAY);

  private static LocalMoment at(String instant) {
    return Timezone.fromString("America/Sao_Paulo").localize(Instant.parse(instant));
  }

  @Test
  void precoPromocionalPrecisaSerMenorQueONormal() {
    assertThat(Promotion.create(1, 1, HAPPY_HOUR).description()).isEqualTo("Happy hour");
    assertThatThrownBy(() -> Promotion.create(1, 1, happyHour("HH", 1400, WEDNESDAY)))
        .hasMessage("O preço promocional (1400) precisa ser menor que o preço normal (1400).");
  }

  @Test
  void exigeDescricaoPrecoPositivoEAoMenosUmaJanela() {
    assertThatThrownBy(() -> Promotion.create(1, 1, happyHour(" ", 700, WEDNESDAY)))
        .hasMessageContaining("obrigatória");
    assertThatThrownBy(() -> Promotion.create(1, 1, happyHour("x".repeat(256), 700, WEDNESDAY)))
        .hasMessageContaining("255");
    assertThatThrownBy(() -> Promotion.create(1, 1, happyHour("HH", 0, WEDNESDAY)))
        .hasMessageContaining("maior que zero");
    assertThatThrownBy(() -> Promotion.create(1, 1, happyHour("HH", 700, List.of())))
        .isInstanceOfSatisfying(
            ValidationException.class, e -> assertThat(e.field()).isEqualTo("windows"));
  }

  @Test
  void asJanelasDaPropriaPromocaoNaoSeSobrepoem() {
    List<TimeWindow> windows =
        List.of(
            TimeWindow.fromStrings(3, "18:00", "20:00"),
            TimeWindow.fromStrings(3, "19:00", "21:00"));

    assertThatThrownBy(() -> Promotion.create(1, 1, happyHour("HH", 700, windows)))
        .isInstanceOf(OverlappingPromotionException.class);
  }

  @Test
  void conflitaComOutraPromocaoDoMesmoProduto() {
    Promotion existing = Promotion.create(1, 1, HAPPY_HOUR);
    Promotion late =
        Promotion.create(
            2, 1, happyHour("Tarde", 700, List.of(TimeWindow.fromStrings(3, "19:45", "21:00"))));

    assertThatThrownBy(() -> late.assertNoOverlapWith(List.of(existing)))
        .isInstanceOf(ConflictException.class)
        .hasMessage("Janela sobreposta à promoção 1 (dia 3, 18:00–20:00).");
    assertThatCode(() -> existing.assertNoOverlapWith(List.of(existing)))
        .doesNotThrowAnyException();
  }

  @Test
  void ignoraPromocoesDeOutrosProdutosEJanelasDeOutrosDias() {
    Promotion other = Promotion.create(1, 99, HAPPY_HOUR);
    Promotion thursday =
        Promotion.create(
            3, 1, happyHour("Qui", 700, List.of(TimeWindow.fromStrings(4, "18:00", "20:00"))));

    assertThatCode(
            () -> Promotion.create(2, 1, HAPPY_HOUR).assertNoOverlapWith(List.of(other, thursday)))
        .doesNotThrowAnyException();
  }

  @Test
  void janelaAtivaNumMomentoLocal() {
    Promotion promotion = Promotion.create(1, 1, HAPPY_HOUR);

    assertThat(promotion.activeWindowAt(at("2026-12-02T21:30:00Z")))
        .hasValueSatisfying(w -> assertThat(w.end().format()).isEqualTo("20:00"));
    assertThat(promotion.activeWindowAt(at("2026-12-02T23:00:00Z"))).isEmpty();
  }

  @Test
  void updateTrocaDescricaoPrecoEJanelasERestoreReconstitui() {
    Promotion promotion = Promotion.create(1, 1, HAPPY_HOUR);
    promotion.update(happyHour("Estendido", 650, WEDNESDAY));

    assertThat(promotion.description()).isEqualTo("Estendido");
    assertThat(promotion.price().cents()).isEqualTo(650);
    assertThat(promotion.windows()).hasSize(1);
    assertThat(promotion.productId()).isEqualTo(1);
    assertThat(Promotion.restore(5, 1, "X", Money.ofCents(100), List.of()).id()).isEqualTo(5);
  }

  @Test
  void errosTemMensagensClaras() {
    assertThat(new PromotionNotFoundException(4)).hasMessage("Promoção 4 não encontrada.");
    RuntimeException cause = new RuntimeException("23P01");
    assertThat(new OverlappingPromotionException("x", cause)).hasCause(cause);
  }
}
