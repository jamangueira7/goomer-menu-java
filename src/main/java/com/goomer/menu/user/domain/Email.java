package com.goomer.menu.user.domain;

import com.goomer.menu.shared.domain.ValidationException;
import java.util.Locale;
import java.util.regex.Pattern;

/** E-mail normalizado em minúsculas, sem espaços nas pontas. */
public record Email(String value) {
  public static final int MAX_LENGTH = 254;

  // Formato prático: algo@dominio.tld, sem espaços; o envio de verdade é quem confirma o endereço.
  private static final Pattern FORMAT =
      Pattern.compile(
          "^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
              + "(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$");

  public Email {
    if (value == null || value.length() > MAX_LENGTH || !FORMAT.matcher(value).matches()) {
      throw new ValidationException("E-mail inválido.", "email");
    }
  }

  public static Email fromString(String value) {
    return new Email(value == null ? null : value.strip().toLowerCase(Locale.ROOT));
  }
}
