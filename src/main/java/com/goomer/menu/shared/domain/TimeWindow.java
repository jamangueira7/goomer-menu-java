package com.goomer.menu.shared.domain;

import java.util.List;
import java.util.Objects;

/**
 * Janela de um dia da semana, do início (inclusive) ao fim (exclusive).
 *
 * <p>O fim fica pelo menos 15 minutos depois do início; janela que vira a meia-noite é rejeitada.
 */
public record TimeWindow(Weekday weekday, TimeOfDay start, TimeOfDay end) {

  public TimeWindow {
    Objects.requireNonNull(weekday, "weekday");
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(end, "end");
    if (end.minutes() <= start.minutes()) {
      throw new ValidationException(
          "A janela "
              + start.format()
              + "–"
              + end.format()
              + " vira a meia-noite ou termina antes de começar; cadastre uma janela em cada dia.",
          "windows");
    }
    // Com minutos de 15 em 15 e fim depois do início, a duração mínima de 15 minutos já vale.
  }

  public static TimeWindow fromStrings(int weekday, String start, String end) {
    return new TimeWindow(
        Weekday.fromInt(weekday),
        TimeOfDay.fromString(start, "start"),
        TimeOfDay.fromString(end, "end"));
  }

  public boolean overlaps(TimeWindow other) {
    return weekday == other.weekday
        && start.minutes() < other.end.minutes()
        && other.start.minutes() < end.minutes();
  }

  public boolean contains(LocalMoment moment) {
    return weekday == moment.weekday()
        && moment.minuteOfDay() >= start.minutes()
        && moment.minuteOfDay() < end.minutes();
  }

  public static boolean anyOverlap(List<TimeWindow> windows) {
    for (int i = 0; i < windows.size(); i++) {
      for (int j = i + 1; j < windows.size(); j++) {
        if (windows.get(i).overlaps(windows.get(j))) {
          return true;
        }
      }
    }
    return false;
  }
}
