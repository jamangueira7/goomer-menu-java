package com.goomer.menu.shared.http;

import com.goomer.menu.shared.application.WindowData;
import com.goomer.menu.shared.domain.NotFoundException;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Peças comuns às rotas: id de rota, inteiros e booleanos da query string, janelas e envelopes. */
public final class HttpKit {
  private static final Pattern ROUTE_ID = Pattern.compile("^[1-9]\\d{0,14}$");
  private static final Pattern QUERY_INT = Pattern.compile("^-?\\d{1,9}$");
  private static final List<String> BOOLEANS = List.of("true", "false", "1", "0");

  /** Mensagem do Bean Validation para campo ausente, igual nas três versões da API. */
  public static final String REQUIRED = "Obrigatório.";

  private HttpKit() {}

  /** Id não encontrado ou fora do formato: o recurso não existe (404). */
  public static class RouteNotFoundException extends NotFoundException {
    private static final long serialVersionUID = 1L;

    public RouteNotFoundException(String value) {
      super("Recurso \"" + value + "\" não encontrado.");
    }
  }

  /** Id numérico de rota; qualquer outra coisa vira 404. */
  public static long routeId(String value) {
    if (value == null || !ROUTE_ID.matcher(value).matches()) {
      throw new RouteNotFoundException(value);
    }
    return Long.parseLong(value);
  }

  /** Inteiro da query string; vazio é "não informado". Sem conversão silenciosa: "abc" é 422. */
  public static Integer queryInt(String field, String value) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    if (!QUERY_INT.matcher(value).matches()) {
      throw new InvalidRequestException(Map.of(field, "Formato inválido."));
    }
    return Integer.valueOf(value);
  }

  /** Booleano da query string: true, false, 1 ou 0; vazio é "não informado". */
  public static Boolean queryBoolean(String field, String value) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    if (!BOOLEANS.contains(value)) {
      throw new InvalidRequestException(
          Map.of(field, "Use um destes valores: " + String.join(", ", BOOLEANS) + "."));
    }
    return value.equals("true") || value.equals("1");
  }

  /** Texto opcional da query string: vazio é "não informado". */
  public static String queryText(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  /** Janela no corpo: {@code {"weekday": 3, "start": "18:00", "end": "20:00"}}. */
  public record WindowBody(
      @NotNull(message = REQUIRED) Integer weekday,
      @NotNull(message = REQUIRED) String start,
      @NotNull(message = REQUIRED) String end) {

    public WindowData toData() {
      return new WindowData(weekday, start, end);
    }

    public static List<WindowData> toData(List<WindowBody> windows) {
      return windows == null ? null : windows.stream().map(WindowBody::toData).toList();
    }
  }

  /** Envelope das listas: {@code {"data": [...]}}. */
  public record Data<T>(List<T> data) {}
}
