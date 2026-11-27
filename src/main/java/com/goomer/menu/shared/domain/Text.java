package com.goomer.menu.shared.domain;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.regex.Pattern;

/** Utilidades de texto do domínio. */
public final class Text {
  private static final Pattern DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
  private static final DateTimeFormatter STRICT_DATE =
      DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);

  private Text() {}

  /** Tamanho em caracteres (code points), como o {@code length()} do Postgres. */
  public static int length(String value) {
    return value.codePointCount(0, value.length());
  }

  /** Data de calendário {@code AAAA-MM-DD} de verdade (31/02 não passa). */
  public static LocalDate date(String value, String field) {
    if (value != null && DATE.matcher(value).matches()) {
      try {
        return LocalDate.parse(value, STRICT_DATE);
      } catch (DateTimeParseException ignored) {
        // cai na mensagem abaixo
      }
    }
    throw new ValidationException(
        "Data \"" + value + "\" inválida; use o formato AAAA-MM-DD.", field);
  }
}
