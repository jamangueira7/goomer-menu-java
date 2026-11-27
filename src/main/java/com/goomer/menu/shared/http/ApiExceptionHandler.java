package com.goomer.menu.shared.http;

import com.goomer.menu.shared.application.TooManyRequestsException;
import com.goomer.menu.shared.application.UnauthenticatedException;
import com.goomer.menu.shared.domain.ConflictException;
import com.goomer.menu.shared.domain.NotFoundException;
import com.goomer.menu.shared.domain.ValidationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;

/** Traduz qualquer exceção em Problem Details; 500 vai para o log, sem detalhe na resposta. */
@RestControllerAdvice
public class ApiExceptionHandler {
  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);
  private static final String INVALID = "Dados inválidos.";

  @ExceptionHandler(ValidationException.class)
  public ResponseEntity<Object> validation(ValidationException error, HttpServletRequest request) {
    Map<String, String> errors =
        error.field() == null ? null : Map.of(error.field(), error.getMessage());
    return Problems.response(422, error.getMessage(), path(request), errors, HttpHeaders.EMPTY);
  }

  @ExceptionHandler(InvalidRequestException.class)
  public ResponseEntity<Object> invalidRequest(
      InvalidRequestException error, HttpServletRequest request) {
    return Problems.response(422, INVALID, path(request), error.errors(), HttpHeaders.EMPTY);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Object> invalidBody(
      MethodArgumentNotValidException error, HttpServletRequest request) {
    Map<String, String> errors = new LinkedHashMap<>();
    for (FieldError field : error.getBindingResult().getFieldErrors()) {
      errors.putIfAbsent(field.getField(), field.getDefaultMessage());
    }
    error.getBindingResult().getGlobalErrors().forEach(e -> errors.putIfAbsent("body", INVALID));
    return Problems.response(422, INVALID, path(request), errors, HttpHeaders.EMPTY);
  }

  /** JSON quebrado é 400; tipo errado (texto no lugar de número, por exemplo) é 422. */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<Object> unreadable(
      HttpMessageNotReadableException error, HttpServletRequest request) {
    if (error.getCause() instanceof MismatchedInputException mismatch) {
      Map<String, String> errors =
          Map.of(
              fieldOf(mismatch), "Precisa ser do tipo " + typeName(mismatch.getTargetType()) + ".");
      return Problems.response(422, INVALID, path(request), errors, HttpHeaders.EMPTY);
    }
    if (error.getCause() == null) {
      // Corpo ausente: os campos obrigatórios faltam todos.
      return Problems.response(
          422, INVALID, path(request), Map.of("body", HttpKit.REQUIRED), HttpHeaders.EMPTY);
    }
    return Problems.response(400, "O corpo da requisição não é um JSON válido.", path(request));
  }

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<Object> notFound(NotFoundException error, HttpServletRequest request) {
    return Problems.response(404, error.getMessage(), path(request));
  }

  @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
  public ResponseEntity<Object> noRoute(HttpServletRequest request) {
    return Problems.response(
        404,
        "Rota " + request.getMethod() + " " + path(request) + " não encontrada.",
        path(request));
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<Object> conflict(ConflictException error, HttpServletRequest request) {
    return Problems.response(409, error.getMessage(), path(request));
  }

  @ExceptionHandler(UnauthenticatedException.class)
  public ResponseEntity<Object> unauthenticated(
      UnauthenticatedException error, HttpServletRequest request) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    return Problems.response(401, error.getMessage(), path(request), null, headers);
  }

  @ExceptionHandler(TooManyRequestsException.class)
  public ResponseEntity<Object> tooMany(
      TooManyRequestsException error, HttpServletRequest request) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(error.retryAfterSeconds()));
    return Problems.response(429, error.getMessage(), path(request), null, headers);
  }

  /** Método errado numa rota que existe: 405 com o cabeçalho Allow. */
  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<Object> methodNotAllowed(
      HttpRequestMethodNotSupportedException error, HttpServletRequest request) {
    Collection<String> methods =
        error.getSupportedHttpMethods() == null
            ? List.of()
            : error.getSupportedHttpMethods().stream().map(Object::toString).toList();
    String allowed = String.join(", ", methods);
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.ALLOW, allowed);
    String detail =
        "Método " + request.getMethod() + " não permitido nesta rota. Use: " + allowed + ".";
    return Problems.response(405, detail, path(request), null, headers);
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<Object> unsupportedMediaType(HttpServletRequest request) {
    return Problems.response(
        415, "Content-Type não suportado; envie application/json.", path(request));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Object> unexpected(Exception error, HttpServletRequest request) {
    LOG.error("erro não tratado em {} {}", request.getMethod(), path(request), error);
    return Problems.response(500, "Erro interno. Tente de novo mais tarde.", path(request));
  }

  private static String path(HttpServletRequest request) {
    return request.getRequestURI();
  }

  /** "windows", 0, "start" vira "windows[0].start"; a raiz do corpo vira "body". */
  static String fieldOf(JacksonException error) {
    StringBuilder field = new StringBuilder();
    for (JacksonException.Reference reference : error.getPath()) {
      if (reference.getIndex() >= 0) {
        field.append('[').append(reference.getIndex()).append(']');
      } else if (reference.getPropertyName() != null) {
        field.append(field.isEmpty() ? "" : ".").append(reference.getPropertyName());
      }
    }
    return field.isEmpty() ? "body" : field.toString();
  }

  static String typeName(Class<?> type) {
    if (type == null) {
      return "válido";
    }
    if (type == Integer.class || type == int.class || type == Long.class || type == long.class) {
      return "inteiro";
    }
    if (type == String.class) {
      return "texto";
    }
    if (type == Boolean.class || type == boolean.class) {
      return "booleano";
    }
    if (Collection.class.isAssignableFrom(type) || type.isArray()) {
      return "lista";
    }
    return "objeto";
  }
}
