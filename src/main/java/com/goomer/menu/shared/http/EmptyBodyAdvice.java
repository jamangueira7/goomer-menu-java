package com.goomer.menu.shared.http;

import java.lang.reflect.Type;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Corpo JSON vazio vira {@code {}}: o Bean Validation então aponta os campos que faltam (422), em
 * vez de um 400 genérico.
 */
@ControllerAdvice
public class EmptyBodyAdvice extends RequestBodyAdviceAdapter {
  private final JsonMapper json;

  public EmptyBodyAdvice(JsonMapper json) {
    this.json = json;
  }

  @Override
  public boolean supports(
      MethodParameter parameter,
      Type targetType,
      Class<? extends HttpMessageConverter<?>> converterType) {
    return true;
  }

  @Override
  public Object handleEmptyBody(
      Object body,
      HttpInputMessage inputMessage,
      MethodParameter parameter,
      Type targetType,
      Class<? extends HttpMessageConverter<?>> converterType) {
    if (body != null) {
      return body;
    }
    return json.readValue("{}", json.getTypeFactory().constructType(targetType));
  }
}
