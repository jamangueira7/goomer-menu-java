package com.goomer.menu.shared.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Set;

/** Fuso horário IANA do restaurante (ex.: America/Sao_Paulo), validado contra a lista do JDK. */
public record Timezone(String name) {
  private static final Set<String> KNOWN = ZoneId.getAvailableZoneIds();
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
  // "xxx" escreve o UTC como +00:00, e não como Z.
  private static final DateTimeFormatter ISO =
      DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxx");

  public Timezone {
    if (name == null || !KNOWN.contains(name)) {
      throw new ValidationException(
          "Fuso horário \"" + name + "\" não está na lista IANA.", "timezone");
    }
  }

  public static Timezone fromString(String name) {
    return new Timezone(name);
  }

  /** Converte um instante (UTC) no dia da semana e na hora locais do fuso. */
  public LocalMoment localize(Instant instant) {
    ZonedDateTime local = instant.atZone(zone());
    return new LocalMoment(
        Weekday.of(local.getDayOfWeek()),
        local.getHour() * 60 + local.getMinute(),
        local.format(TIME),
        local.format(ISO));
  }

  /** Instante (UTC) em que começa o dia local {@code date} neste fuso, com horário de verão. */
  public Instant startOfDay(LocalDate date) {
    return date.atStartOfDay(zone()).toInstant();
  }

  private ZoneId zone() {
    return ZoneId.of(name);
  }
}
