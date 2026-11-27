package com.goomer.menu.shared.http;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Respostas de erro no formato Problem Details (RFC 9457, {@code application/problem+json}). */
public final class Problems {
  /** Os mesmos títulos das versões PHP e TypeScript (o Spring 7 chama o 422 de outro nome). */
  private static final Map<Integer, String> TITLES =
      Map.of(
          400, "Bad Request",
          401, "Unauthorized",
          404, "Not Found",
          405, "Method Not Allowed",
          409, "Conflict",
          415, "Unsupported Media Type",
          422, "Unprocessable Entity",
          429, "Too Many Requests",
          500, "Internal Server Error");

  private Problems() {}

  /**
   * Corpo do problema.
   *
   * @param errors detalhe por campo, ou {@code null}
   */
  public static Map<String, Object> body(
      int status, String detail, String instance, Map<String, String> errors) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", "about:blank");
    body.put("title", TITLES.getOrDefault(status, "Error"));
    body.put("status", status);
    body.put("detail", detail);
    body.put("instance", instance);
    if (errors != null && !errors.isEmpty()) {
      body.put("errors", errors);
    }
    return body;
  }

  public static ResponseEntity<Object> response(
      int status, String detail, String instance, Map<String, String> errors, HttpHeaders headers) {
    return ResponseEntity.status(status)
        .headers(headers)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(body(status, detail, instance, errors));
  }

  public static ResponseEntity<Object> response(int status, String detail, String instance) {
    return response(status, detail, instance, null, HttpHeaders.EMPTY);
  }
}
