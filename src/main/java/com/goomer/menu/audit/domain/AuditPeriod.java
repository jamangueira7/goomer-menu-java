package com.goomer.menu.audit.domain;

import com.goomer.menu.shared.domain.Text;
import com.goomer.menu.shared.domain.Timezone;
import com.goomer.menu.shared.domain.ValidationException;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Período de consulta do log: dias inclusivos no fuso do restaurante, virados num intervalo
 * semiaberto em UTC. {@code dateIni=2026-11-25&dateEnd=2026-11-26} vai de 25/11 00:00 até antes de
 * 27/11 00:00 locais; sem {@code dateEnd}, até agora.
 *
 * @param from início, inclusive
 * @param until fim, exclusive
 */
public record AuditPeriod(Instant from, Instant until) {

  public static AuditPeriod of(String dateIni, String dateEnd, Timezone timezone, Instant now) {
    LocalDate start = Text.date(dateIni, "dateIni");
    LocalDate end = dateEnd == null ? null : Text.date(dateEnd, "dateEnd");
    if (end != null && end.isBefore(start)) {
      throw new ValidationException("dateEnd não pode ser anterior a dateIni.", "dateEnd");
    }
    Instant until = end == null ? now.plusMillis(1) : timezone.startOfDay(end.plusDays(1));
    return new AuditPeriod(timezone.startOfDay(start), until);
  }
}
