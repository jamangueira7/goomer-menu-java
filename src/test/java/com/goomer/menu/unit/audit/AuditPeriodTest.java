package com.goomer.menu.unit.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.audit.domain.AuditPeriod;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.shared.domain.ValidationException;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class AuditPeriodTest {
  private static final Timezone SAO_PAULO = Timezone.fromString("America/Sao_Paulo");
  private static final Instant NOW = Instant.parse("2026-12-02T21:30:00Z");

  @Test
  void inicioDoDiaEAMeiaNoiteLocalConvertidaParaUtc() {
    assertThat(SAO_PAULO.startOfDay(LocalDate.parse("2026-11-25")))
        .isEqualTo(Instant.parse("2026-11-25T03:00:00Z"));
    assertThat(Timezone.fromString("Asia/Tokyo").startOfDay(LocalDate.parse("2026-11-25")))
        .isEqualTo(Instant.parse("2026-11-24T15:00:00Z"));
    assertThat(Timezone.fromString("UTC").startOfDay(LocalDate.parse("2026-11-25")))
        .isEqualTo(Instant.parse("2026-11-25T00:00:00Z"));
  }

  @Test
  void acertaODiaEmQueOHorarioDeVeraoComecaEmNovaYork() {
    Timezone newYork = Timezone.fromString("America/New_York");

    assertThat(newYork.startOfDay(LocalDate.parse("2026-03-08")))
        .isEqualTo(Instant.parse("2026-03-08T05:00:00Z"));
    assertThat(newYork.startOfDay(LocalDate.parse("2026-03-09")))
        .isEqualTo(Instant.parse("2026-03-09T04:00:00Z"));
  }

  @Test
  void diasInclusivosNoFusoDoRestauranteViramIntervaloSemiaberto() {
    AuditPeriod period = AuditPeriod.of("2026-11-25", "2026-11-26", SAO_PAULO, NOW);

    assertThat(period.from()).isEqualTo(Instant.parse("2026-11-25T03:00:00Z"));
    assertThat(period.until()).isEqualTo(Instant.parse("2026-11-27T03:00:00Z"));
  }

  @Test
  void semDateEndVaiAteAgoraInclusive() {
    assertThat(AuditPeriod.of("2026-11-25", null, SAO_PAULO, NOW).until())
        .isEqualTo(NOW.plusMillis(1));
  }

  @Test
  void oMesmoDiaValeEOFimAntesDoInicioNao() {
    assertThat(AuditPeriod.of("2026-11-25", "2026-11-25", SAO_PAULO, NOW).until())
        .isEqualTo(Instant.parse("2026-11-26T03:00:00Z"));
    assertThatThrownBy(() -> AuditPeriod.of("2026-11-26", "2026-11-25", SAO_PAULO, NOW))
        .isInstanceOfSatisfying(
            ValidationException.class, e -> assertThat(e.field()).isEqualTo("dateEnd"))
        .hasMessage("dateEnd não pode ser anterior a dateIni.");
    assertThatThrownBy(() -> AuditPeriod.of("2026-11-26", "amanhã", SAO_PAULO, NOW))
        .isInstanceOfSatisfying(
            ValidationException.class, e -> assertThat(e.field()).isEqualTo("dateEnd"));
    assertThatThrownBy(() -> AuditPeriod.of("ontem", null, SAO_PAULO, NOW))
        .isInstanceOfSatisfying(
            ValidationException.class, e -> assertThat(e.field()).isEqualTo("dateIni"));
  }
}
