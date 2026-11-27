package com.goomer.menu.shared.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Horário {@code HH:mm} de uma janela, com minutos de 15 em 15 (00, 15, 30 ou 45). */
public record TimeOfDay(int minutes) {
  public static final int STEP_MINUTES = 15;
  private static final int MINUTES_PER_DAY = 24 * 60;
  private static final Pattern FORMAT = Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)$");

  public TimeOfDay {
    check(minutes, "time");
  }

  public static TimeOfDay fromString(String value, String field) {
    Matcher match = FORMAT.matcher(value);
    if (!match.matches()) {
      throw new ValidationException("Horário \"" + value + "\" fora do formato HH:mm.", field);
    }
    return fromMinutes(
        Integer.parseInt(match.group(1)) * 60 + Integer.parseInt(match.group(2)), field);
  }

  public static TimeOfDay fromMinutes(int minutes, String field) {
    check(minutes, field);
    return new TimeOfDay(minutes);
  }

  private static void check(int minutes, String field) {
    if (minutes < 0 || minutes >= MINUTES_PER_DAY) {
      throw new ValidationException("O horário precisa ficar entre 00:00 e 23:45.", field);
    }
    if (minutes % STEP_MINUTES != 0) {
      throw new ValidationException("Os minutos só aceitam 00, 15, 30 ou 45.", field);
    }
  }

  public String format() {
    return String.format("%02d:%02d", minutes / 60, minutes % 60);
  }
}
