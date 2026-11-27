package com.goomer.menu.auth.http;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.UnauthenticatedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Entrega às rotas protegidas o {@link AuthContext} do token e o {@link Actor} (token mais o IP da
 * requisição). O restaurante vem sempre daqui, nunca da URL.
 */
public class CurrentUserResolver implements HandlerMethodArgumentResolver {

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    Class<?> type = parameter.getParameterType();
    return type == AuthContext.class || type == Actor.class;
  }

  @Override
  public Object resolveArgument(
      MethodParameter parameter,
      ModelAndViewContainer mavContainer,
      NativeWebRequest webRequest,
      WebDataBinderFactory binderFactory) {
    AuthContext auth = current();
    if (parameter.getParameterType() == AuthContext.class) {
      return auth;
    }
    HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
    String ip = request == null ? null : request.getRemoteAddr();
    return new Actor(auth.userId(), auth.email(), auth.restaurantId(), ip);
  }

  private static AuthContext current() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.getPrincipal() instanceof AuthContext context) {
      return context;
    }
    throw new UnauthenticatedException("Requisição sem autenticação.");
  }
}
