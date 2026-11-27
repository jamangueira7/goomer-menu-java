package com.goomer.menu.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.goomer.menu.bootstrap.GoomerMenuApplication;
import com.goomer.menu.support.FixedClock;
import com.goomer.menu.support.TestDatabase;
import com.goomer.menu.user.application.CreateUserUseCase;
import com.goomer.menu.user.application.CreateUserUseCase.NewUser;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * A aplicação Spring inteira (contexto real, banco de teste, Mailpit de verdade) com o relógio fixo
 * numa quarta-feira às 18:30 de São Paulo. As requisições passam pelo MockMvc, com o filtro do
 * Spring Security, sem abrir porta; o IP de origem é controlado pelo teste.
 */
@SpringBootTest(classes = GoomerMenuApplication.class, properties = "spring.profiles.active=test")
@AutoConfigureMockMvc
@Import(ApiTestBase.FixedClockConfig.class)
abstract class ApiTestBase {
  static final String ADMIN_EMAIL = "admin@bardojoao.com";
  static final String ADMIN_PASSWORD = "goomer123";
  static final String MAILPIT =
      Objects.requireNonNullElse(System.getenv("MAILPIT_URL"), "http://mailpit:8025")
          .replaceAll("/$", "");

  @Autowired MockMvc mvc;
  @Autowired FixedClock clock;
  @Autowired JsonMapper json;
  @Autowired CreateUserUseCase createUser;

  JdbcClient db;
  String remoteAddress;

  @TestConfiguration(proxyBeanMethods = false)
  static class FixedClockConfig {
    @Bean
    @Primary
    FixedClock fixedClock() {
      return new FixedClock();
    }
  }

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", TestDatabase::url);
    registry.add("spring.datasource.username", TestDatabase::user);
    registry.add("spring.datasource.password", TestDatabase::password);
    registry.add("spring.flyway.enabled", () -> "false");
    registry.add("goomer.jwt-secret", () -> "test-secret-com-pelo-menos-32-caracteres");
    registry.add(
        "spring.mail.host",
        () -> Objects.requireNonNullElse(System.getenv("MAIL_HOST"), "mailpit"));
  }

  @BeforeEach
  void resetApp() {
    db = TestDatabase.reset();
    clock.reset();
    remoteAddress = "10.0.0.1";
    createUser.execute(1, new NewUser("Admin", ADMIN_EMAIL, ADMIN_PASSWORD));
  }

  /** Resposta simplificada: status, cabeçalhos e corpo em texto. */
  record Response(int status, String body, MockHttpServletResponse raw) {
    String header(String name) {
      return raw.getHeader(name);
    }

    Map<String, Object> json() {
      return JsonMapper.builder()
          .build()
          .readValue(body, new TypeReference<Map<String, Object>>() {});
    }

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> data() {
      return (List<Map<String, Object>>) json().get("data");
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> map(String field) {
      return (Map<String, Object>) json().get(field);
    }

    long id() {
      return ((Number) json().get("id")).longValue();
    }
  }

  Response request(String method, String url) {
    return request(method, url, null, null);
  }

  Response request(String method, String url, Object body) {
    return request(method, url, body, null);
  }

  Response request(String method, String url, Object body, String token) {
    String address = remoteAddress;
    MockHttpServletRequestBuilder request =
        MockMvcRequestBuilders.request(HttpMethod.valueOf(method), URI.create(url))
            .with(
                r -> {
                  r.setRemoteAddr(address);
                  return r;
                });
    if (body != null) {
      request
          .contentType(MediaType.APPLICATION_JSON)
          .content(body instanceof String text ? text : json.writeValueAsString(body));
    }
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    try {
      MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
      return new Response(
          response.getStatus(), response.getContentAsString(StandardCharsets.UTF_8), response);
    } catch (Exception error) {
      throw new IllegalStateException(error);
    }
  }

  String login() {
    return login(ADMIN_EMAIL, ADMIN_PASSWORD);
  }

  String login(String email, String password) {
    Response response =
        request("POST", "/api/v1/auth/login", Map.of("email", email, "password", password));
    assertThat(response.status()).as(response.body()).isEqualTo(200);
    return (String) response.json().get("accessToken");
  }

  long createProduct(String token, Map<String, Object> product) {
    Response response = request("POST", "/api/v1/products", product, token);
    assertThat(response.status()).as(response.body()).isEqualTo(201);
    return response.id();
  }

  long adminId() {
    return db.sql("SELECT id FROM users WHERE email = ?")
        .param(ADMIN_EMAIL)
        .query(Long.class)
        .single();
  }

  static Map<String, Object> window(int weekday, String start, String end) {
    return Map.of("weekday", weekday, "start", start, "end", end);
  }
}
