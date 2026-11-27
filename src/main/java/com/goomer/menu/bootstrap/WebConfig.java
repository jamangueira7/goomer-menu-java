package com.goomer.menu.bootstrap;

import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.auth.http.CurrentUserResolver;
import com.goomer.menu.auth.http.ProblemAuthenticationEntryPoint;
import com.goomer.menu.auth.infrastructure.JwtAccessTokens;
import com.goomer.menu.shared.application.Actor;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;

/**
 * A borda HTTP: JSON sem conversão de tipos, guarda JWT só no grupo de rotas protegidas e OpenAPI
 * em /docs no perfil dev.
 */
@Configuration(proxyBeanMethods = false)
public class WebConfig {

  /**
   * JSON sem coerção: {@code "price": "10"} é 422, não conversão silenciosa (igual ao PHP e ao TS).
   * Campos desconhecidos são ignorados.
   */
  @Bean
  JsonMapper jsonMapper() {
    return JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .withCoercionConfigDefaults(
            config -> {
              for (CoercionInputShape shape :
                  List.of(
                      CoercionInputShape.String,
                      CoercionInputShape.Integer,
                      CoercionInputShape.Float,
                      CoercionInputShape.Boolean,
                      CoercionInputShape.EmptyString)) {
                config.setCoercion(shape, CoercionAction.Fail);
              }
            })
        .build();
  }

  @Bean
  JwtDecoder jwtDecoder(JwtAccessTokens tokens) {
    return tokens.decoder();
  }

  /**
   * Um único guarda JWT, aplicado ao grupo de rotas protegidas; o cardápio, o login e a recuperação
   * de senha ficam de fora de propósito, sem lista de exceções.
   */
  @Bean
  @Order(1)
  @ConditionalOnWebApplication
  SecurityFilterChain protectedRoutes(HttpSecurity http, JwtAccessTokens tokens, JsonMapper json) {
    ProblemAuthenticationEntryPoint entryPoint = new ProblemAuthenticationEntryPoint(json);
    http.securityMatcher("/api/v1/products/**", "/api/v1/promotions/**", "/api/v1/users/**")
        .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
        .oauth2ResourceServer(
            resource ->
                resource
                    .jwt(
                        jwt ->
                            jwt.decoder(tokens.decoder())
                                .jwtAuthenticationConverter(tokens::authenticate))
                    .authenticationEntryPoint(entryPoint))
        .exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint));
    return stateless(http).build();
  }

  @Bean
  @Order(2)
  @ConditionalOnWebApplication
  SecurityFilterChain publicRoutes(HttpSecurity http) {
    http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
    return stateless(http).build();
  }

  private static HttpSecurity stateless(HttpSecurity http) {
    return http.csrf(csrf -> csrf.disable())
        .httpBasic(basic -> basic.disable())
        .formLogin(form -> form.disable())
        .logout(logout -> logout.disable())
        .requestCache(cache -> cache.disable())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
  }

  @Bean
  @ConditionalOnWebApplication
  WebMvcConfigurer currentUser() {
    return new WebMvcConfigurer() {
      @Override
      public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentUserResolver());
      }
    };
  }

  /** OpenAPI em /docs, só no perfil dev (springdoc.* em application-dev). */
  @Bean
  @Profile("dev")
  OpenAPI openApi() {
    // O AuthContext e o Actor vêm do token, não da requisição: ficam fora da documentação.
    SpringDocUtils.getConfig().addRequestWrapperToIgnore(AuthContext.class, Actor.class);
    return new OpenAPI()
        .info(
            new Info()
                .title("Goomer Menu API")
                .version("1.0.0")
                .description(
                    "Produtos, promoções com dia e hora e o cardápio do momento no fuso do"
                        + " restaurante."))
        .components(
            new Components()
                .addSecuritySchemes(
                    "bearerAuth",
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
  }
}
