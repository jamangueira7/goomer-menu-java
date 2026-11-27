package com.goomer.menu.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Autenticação e usuários, ponta a ponta, com o Mailpit de verdade (o token sai do e-mail). */
class AuthAndUsersApiTest extends ApiTestBase {
  private static final HttpClient HTTP = HttpClient.newHttpClient();
  private static final Pattern TOKEN = Pattern.compile("token=([a-f0-9]{64})");
  private static final Pattern MESSAGE_ID = Pattern.compile("\"ID\":\"([^\"]+)\"");

  private static String mailpit(String method, String path) {
    try {
      HttpRequest request =
          HttpRequest.newBuilder(URI.create(MAILPIT + path))
              .method(method, HttpRequest.BodyPublishers.noBody())
              .build();
      return HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
    } catch (IOException | InterruptedException error) {
      throw new IllegalStateException("Mailpit fora do ar em " + MAILPIT, error);
    }
  }

  /** Lê o token do link do e-mail pela API do Mailpit, como faria quem recebeu a mensagem. */
  private static String tokenFromMailpit(String to) throws InterruptedException {
    String query = URLEncoder.encode("to:" + to, StandardCharsets.UTF_8);
    for (int attempt = 0; attempt < 30; attempt++) {
      Matcher id = MESSAGE_ID.matcher(mailpit("GET", "/api/v1/search?query=" + query));
      if (id.find()) {
        Matcher token = TOKEN.matcher(mailpit("GET", "/api/v1/message/" + id.group(1)));
        assertThat(token.find()).as("e-mail com token").isTrue();
        return token.group(1);
      }
      Thread.sleep(100);
    }
    throw new AssertionError("Nenhum e-mail para " + to + " no Mailpit.");
  }

  @Test
  void crudDeUsuarios() {
    String token = login();
    Response create =
        request(
            "POST",
            "/api/v1/users",
            Map.of("name", "Bia", "email", "bia@bardojoao.com", "password", "senha-da-bia"),
            token);
    assertThat(create.status()).as(create.body()).isEqualTo(201);
    long bia = create.id();
    assertThat(create.json()).doesNotContainKey("passwordHash").containsEntry("restaurantId", 1);
    assertThat(create.header("Location")).isEqualTo("/api/v1/users/" + bia);

    Response duplicate =
        request(
            "POST",
            "/api/v1/users",
            Map.of("name", "Bia", "email", "BIA@bardojoao.com", "password", "senha-da-bia"),
            token);
    assertThat(duplicate.status()).isEqualTo(409);
    Response shortPassword =
        request(
            "POST",
            "/api/v1/users",
            Map.of("name", "Curta", "email", "c@bardojoao.com", "password", "123"),
            token);
    assertThat(shortPassword.status()).isEqualTo(422);
    assertThat(shortPassword.map("errors"))
        .containsEntry("password", "A senha precisa ter no mínimo 8 caracteres.");

    Response list = request("GET", "/api/v1/users", null, token);
    assertThat(list.data()).hasSize(2);
    assertThat(list.body()).doesNotContain("argon2");
    assertThat(
            request(
                    "POST",
                    "/api/v1/auth/login",
                    Map.of("email", "bia@bardojoao.com", "password", "senha-da-bia"))
                .status())
        .isEqualTo(200);

    String me = login();
    assertThat(request("DELETE", "/api/v1/users/" + adminId(), null, me).status()).isEqualTo(422);
    assertThat(request("DELETE", "/api/v1/users/" + bia, null, me).status()).isEqualTo(204);
    assertThat(request("DELETE", "/api/v1/users/" + bia, null, me).status()).isEqualTo(404);
  }

  @Test
  void esqueciASenhaERedefinicaoPeloMailpit() throws InterruptedException {
    mailpit("DELETE", "/api/v1/messages");
    Response known = request("POST", "/api/v1/auth/forgot-password", Map.of("email", ADMIN_EMAIL));
    assertThat(known.status()).isEqualTo(202);
    Response unknown =
        request("POST", "/api/v1/auth/forgot-password", Map.of("email", "ninguem@bardojoao.com"));
    assertThat(unknown.status()).isEqualTo(202);
    assertThat(unknown.body()).as("mesma resposta, exista ou não").isEqualTo(known.body());

    String token = tokenFromMailpit(ADMIN_EMAIL);
    assertThat(reset(token, "curta").status()).isEqualTo(422);
    assertThat(reset(token, "senha-nova-123").status()).isEqualTo(204);
    Response reused = reset(token, "outra-senha-123");
    assertThat(reused.status()).as("uso único").isEqualTo(422);
    assertThat(reused.map("errors"))
        .containsEntry("token", "Token de redefinição inválido, já usado ou vencido.");
    assertThat(
            request(
                    "POST",
                    "/api/v1/auth/login",
                    Map.of("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))
                .status())
        .isEqualTo(401);
    login(ADMIN_EMAIL, "senha-nova-123");
  }

  @Test
  void limiteDePedidosDeRecuperacao429ComRetryAfter() {
    remoteAddress = "10.1.1.1";
    for (int i = 0; i < 5; i++) {
      Response response =
          request(
              "POST", "/api/v1/auth/forgot-password", Map.of("email", "x" + i + "@bardojoao.com"));
      assertThat(response.status()).isEqualTo(202);
    }
    Response blocked =
        request("POST", "/api/v1/auth/forgot-password", Map.of("email", "y@bardojoao.com"));
    assertThat(blocked.status()).isEqualTo(429);
    assertThat(blocked.header("Retry-After")).isEqualTo("900");

    clock.advanceMinutes(16);
    assertThat(
            request("POST", "/api/v1/auth/forgot-password", Map.of("email", "y@bardojoao.com"))
                .status())
        .isEqualTo(202);
  }

  private Response reset(String token, String password) {
    return request(
        "POST", "/api/v1/auth/reset-password", Map.of("token", token, "password", password));
  }
}
