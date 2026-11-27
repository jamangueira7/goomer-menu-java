package com.goomer.menu.auth.http;

import com.goomer.menu.shared.http.Problems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.json.JsonMapper;

/** O 401 das rotas protegidas, no mesmo Problem Details do resto da API. */
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {
  private final JsonMapper json;

  public ProblemAuthenticationEntryPoint(JsonMapper json) {
    this.json = json;
  }

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {
    String detail =
        authException instanceof InsufficientAuthenticationException
            ? "Envie o header Authorization: Bearer <token>."
            : "Token inválido ou vencido.";
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response
        .getWriter()
        .write(json.writeValueAsString(Problems.body(401, detail, request.getRequestURI(), null)));
  }
}
