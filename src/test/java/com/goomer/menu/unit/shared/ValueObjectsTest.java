package com.goomer.menu.unit.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goomer.menu.shared.domain.LocalMoment;
import com.goomer.menu.shared.domain.Money;
import com.goomer.menu.shared.domain.Text;
import com.goomer.menu.shared.domain.TimeOfDay;
import com.goomer.menu.shared.domain.TimeWindow;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.shared.domain.ValidationException;
import com.goomer.menu.shared.domain.Weekday;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValueObjectsTest {
  private static final Timezone SAO_PAULO = Timezone.fromString("America/Sao_Paulo");

  private static TimeWindow window(int day, String start, String end) {
    return TimeWindow.fromStrings(day, start, end);
  }

  private static LocalMoment at(String instant) {
    return SAO_PAULO.localize(Instant.parse(instant));
  }

  @Nested
  class MoneyTest {
    @Test
    void eInteiroEmCentavosENuncaNegativo() {
      Money price = Money.ofCents(1400);

      assertThat(price.cents()).isEqualTo(1400);
      assertThat(Money.ofCents(0).isZero()).isTrue();
      assertThat(price.isZero()).isFalse();
      assertThat(Money.ofCents(700).isLessThan(price)).isTrue();
      assertThat(price.isLessThan(price)).isFalse();
      assertThat(price).isEqualTo(Money.ofCents(1400));
      assertThatThrownBy(() -> Money.ofCents(-1))
          .isInstanceOf(ValidationException.class)
          .hasMessageContaining("negativo");
    }
  }

  @Nested
  class TimeOfDayTest {
    @Test
    void aceitaMinutosDe15Em15() {
      assertThat(TimeOfDay.fromString("18:45", "start").minutes()).isEqualTo(18 * 60 + 45);
      assertThat(TimeOfDay.fromString("00:00", "start").format()).isEqualTo("00:00");
      assertThat(TimeOfDay.fromMinutes(23 * 60 + 45, "end").format()).isEqualTo("23:45");
    }

    @ParameterizedTest
    @ValueSource(strings = {"18:10", "7:00", "24:00", "18:60", "abc", "18:00:00"})
    void recusaForaDoFormato(String value) {
      assertThatThrownBy(() -> TimeOfDay.fromString(value, "start"))
          .isInstanceOf(ValidationException.class);
    }

    @Test
    void recusaMinutosForaDoDia() {
      assertThatThrownBy(() -> TimeOfDay.fromMinutes(24 * 60, "end"))
          .hasMessageContaining("entre 00:00 e 23:45");
      assertThatThrownBy(() -> new TimeOfDay(-15)).hasMessageContaining("entre 00:00 e 23:45");
    }

    @Test
    void apontaOCampoNoErro() {
      assertThatThrownBy(() -> TimeOfDay.fromString("10:10", "end"))
          .isInstanceOfSatisfying(
              ValidationException.class, error -> assertThat(error.field()).isEqualTo("end"))
          .hasMessage("Os minutos só aceitam 00, 15, 30 ou 45.");
    }
  }

  @Nested
  class TimeWindowTest {
    @Test
    void fimDepoisDoInicioEViradaDaMeiaNoiteRecusada() {
      assertThat(window(3, "18:00", "18:15").end().format()).isEqualTo("18:15");
      assertThatThrownBy(() -> window(5, "22:00", "02:00")).hasMessageContaining("meia-noite");
      assertThatThrownBy(() -> window(5, "10:00", "10:00"))
          .isInstanceOfSatisfying(
              ValidationException.class, error -> assertThat(error.field()).isEqualTo("windows"));
    }

    @Test
    void sobreposicaoValeNoMesmoDiaEOIntervaloESemiaberto() {
      assertThat(window(3, "18:00", "20:00").overlaps(window(3, "19:45", "21:00"))).isTrue();
      assertThat(window(3, "19:45", "21:00").overlaps(window(3, "18:00", "20:00"))).isTrue();
      assertThat(window(3, "18:00", "20:00").overlaps(window(3, "20:00", "21:00"))).isFalse();
      assertThat(window(3, "20:00", "21:00").overlaps(window(3, "18:00", "20:00"))).isFalse();
      assertThat(window(3, "18:00", "20:00").overlaps(window(4, "18:00", "20:00"))).isFalse();
      assertThat(
              TimeWindow.anyOverlap(
                  List.of(window(1, "10:00", "11:00"), window(1, "10:30", "12:00"))))
          .isTrue();
      assertThat(
              TimeWindow.anyOverlap(
                  List.of(window(1, "10:00", "11:00"), window(2, "10:30", "12:00"))))
          .isFalse();
    }

    @Test
    void contemUmMomentoLocalComMinutosLivres() {
      TimeWindow happyHour = window(3, "18:00", "20:00");

      assertThat(happyHour.contains(at("2026-12-02T21:30:00Z"))).isTrue(); // qua 18:30
      assertThat(happyHour.contains(at("2026-12-02T22:59:59Z"))).isTrue(); // qua 19:59
      assertThat(happyHour.contains(at("2026-12-02T23:00:00Z"))).isFalse(); // qua 20:00
      assertThat(happyHour.contains(at("2026-12-02T20:59:00Z"))).isFalse(); // qua 17:59
      assertThat(happyHour.contains(at("2026-12-03T21:30:00Z"))).isFalse(); // qui
    }

    @Test
    void naoAceitaPartesNulas() {
      TimeOfDay start = TimeOfDay.fromString("10:00", "start");
      assertThatThrownBy(() -> new TimeWindow(null, start, start))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> new TimeWindow(Weekday.MONDAY, null, start))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> new TimeWindow(Weekday.MONDAY, start, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  class WeekdayTest {
    @Test
    void vaiDe0DomingoA6Sabado() {
      assertThat(Weekday.fromInt(3)).isSameAs(Weekday.WEDNESDAY);
      assertThat(Weekday.fromInt(6).value()).isEqualTo(6);
      assertThat(Weekday.of(DayOfWeek.SUNDAY)).isSameAs(Weekday.SUNDAY);
      assertThat(Weekday.of(DayOfWeek.MONDAY)).isSameAs(Weekday.MONDAY);
      assertThatThrownBy(() -> Weekday.fromInt(7)).hasMessageContaining("0 (domingo) a 6 (sábado)");
      assertThatThrownBy(() -> Weekday.fromInt(-1)).isInstanceOf(ValidationException.class);
    }
  }

  @Nested
  class TimezoneTest {
    @Test
    void converteOInstanteParaDiaEHoraLocaisComODeslocamento() {
      LocalMoment moment = SAO_PAULO.localize(Instant.parse("2026-12-02T21:30:15Z"));

      assertThat(moment.weekday()).isSameAs(Weekday.WEDNESDAY);
      assertThat(moment.minuteOfDay()).isEqualTo(18 * 60 + 30);
      assertThat(moment.time()).isEqualTo("18:30:15");
      assertThat(moment.iso()).isEqualTo("2026-12-02T18:30:15-03:00");
    }

    @Test
    void mudaDeDiaConformeOFusoEEscreveUtcComoMaisZero() {
      assertThat(
              Timezone.fromString("Asia/Tokyo")
                  .localize(Instant.parse("2026-12-02T21:30:00Z"))
                  .iso())
          .isEqualTo("2026-12-03T06:30:00+09:00");
      assertThat(Timezone.fromString("UTC").localize(Instant.parse("2026-12-02T00:05:00Z")).iso())
          .isEqualTo("2026-12-02T00:05:00+00:00");
    }

    @Test
    void soAceitaNomesDaListaIana() {
      assertThat(SAO_PAULO.name()).isEqualTo("America/Sao_Paulo");
      assertThatThrownBy(() -> Timezone.fromString("Marte/Base_Alfa"))
          .hasMessageContaining("lista IANA");
      assertThatThrownBy(() -> Timezone.fromString("+03:00"))
          .isInstanceOf(ValidationException.class);
      assertThatThrownBy(() -> Timezone.fromString(null)).isInstanceOf(ValidationException.class);
    }
  }

  @Nested
  class TextTest {
    @Test
    void contaCaracteresENaoBytes() {
      assertThat(Text.length("Lámen")).isEqualTo(5);
      assertThat(Text.length("🍺")).isEqualTo(1);
    }

    @Test
    void leDatasDeCalendarioDeVerdade() {
      assertThat(Text.date("2028-02-29", "dateIni")).hasToString("2028-02-29");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-02-29", "2026-13-01", "2026-11-31", "25/11/2026", "2026-1-5", ""})
    void recusaDatasInvalidas(String value) {
      assertThatThrownBy(() -> Text.date(value, "dateIni"))
          .isInstanceOfSatisfying(
              ValidationException.class, error -> assertThat(error.field()).isEqualTo("dateIni"))
          .hasMessageContaining("AAAA-MM-DD");
    }

    @Test
    void recusaDataNula() {
      assertThatThrownBy(() -> Text.date(null, "dateEnd")).isInstanceOf(ValidationException.class);
    }
  }
}
