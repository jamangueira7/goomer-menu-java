package com.goomer.menu.bootstrap;

import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.ProductDtos.ProductData;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.PromotionDtos.PromotionData;
import com.goomer.menu.shared.application.Actor;
import com.goomer.menu.shared.application.WindowData;
import com.goomer.menu.shared.domain.DomainException;
import com.goomer.menu.user.application.CreateUserUseCase;
import com.goomer.menu.user.application.CreateUserUseCase.NewUser;
import com.goomer.menu.user.application.UserOutput;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Comandos de linha de comando: {@code seed} (idempotente, roda depois das migrations) e {@code
 * create-admin}. Usam os próprios casos de uso, então as regras de negócio valem aqui também.
 */
@Component
public class Commands {
  static final String SEED = "seed";
  static final String CREATE_ADMIN = "create-admin";
  static final List<String> NAMES = List.of(SEED, CREATE_ADMIN);

  private final JdbcClient jdbc;
  private final CreateUserUseCase users;
  private final CreateProductUseCase products;
  private final CreatePromotionUseCase promotions;

  public Commands(
      JdbcClient jdbc,
      CreateUserUseCase users,
      CreateProductUseCase products,
      CreatePromotionUseCase promotions) {
    this.jdbc = jdbc;
    this.users = users;
    this.products = products;
    this.promotions = promotions;
  }

  /** Código de saída do processo: 0 deu certo, 1 não. */
  public int run(String command, String... options) {
    return command.equals(SEED) ? seed() : createAdmin(parse(options));
  }

  /** Restaurante "Bar do João", admin de exemplo e um cardápio pequeno. */
  int seed() {
    long existing =
        jdbc.sql("SELECT count(*) FROM restaurants WHERE id = 1").query(Long.class).single();
    if (existing > 0) {
      System.out.println("Seed já aplicado; nada a fazer.");
      return 0;
    }
    jdbc.sql(
            "INSERT INTO restaurants (id, name, timezone)"
                + " VALUES (1, 'Bar do João', 'America/Sao_Paulo')")
        .update();
    jdbc.sql("SELECT setval(pg_get_serial_sequence('restaurants', 'id'), 1)").query().singleRow();

    UserOutput admin =
        users.execute(1, new NewUser("Admin do Bar do João", "admin@bardojoao.com", "goomer123"));
    // O admin assina as entradas do log de auditoria geradas pelo seed.
    Actor actor = new Actor(admin.id(), admin.email(), 1, null);
    long chopp = product(actor, "Chopp 300 ml", 1400, "bebidas", null, null);
    product(actor, "Refrigerante lata", 700, "bebidas", null, null);
    product(actor, "Bolinho de bacalhau (6 un.)", 3200, "entradas", null, null);
    product(actor, "Picanha na chapa", 8900, "pratos_principais", null, null);
    product(
        actor,
        "Feijoada (só sábado no almoço)",
        6500,
        "pratos_principais",
        null,
        List.of(new WindowData(6, "11:00", "16:00")));
    product(actor, "Pudim de leite", 1800, "sobremesas", null, null);
    product(actor, "Prato secreto do chef", 9900, "pratos_principais", false, null);

    promotions.execute(
        actor,
        chopp,
        new PromotionData(
            "Happy hour: chopp pela metade do preço",
            700,
            IntStream.rangeClosed(1, 5)
                .mapToObj(day -> new WindowData(day, "18:00", "20:00"))
                .toList()));
    System.out.println(
        "Seed aplicado: restaurante 1 (Bar do João), admin admin@bardojoao.com / goomer123.");
    return 0;
  }

  private long product(
      Actor actor,
      String name,
      int price,
      String category,
      Boolean visible,
      List<WindowData> availability) {
    return products
        .execute(actor, new ProductData(name, price, category, visible, availability))
        .id();
  }

  /** Uso: create-admin --email=ana@bar.com --password=segredo123 [--name=Ana] [--restaurant=1]. */
  int createAdmin(Map<String, String> options) {
    String email = options.get("email");
    String password = options.get("password");
    if (email == null || email.isBlank() || password == null || password.isBlank()) {
      System.err.println(
          "Uso: create-admin --email=<e-mail> --password=<senha> [--name=<nome>]"
              + " [--restaurant=<id>]");
      return 1;
    }
    try {
      long restaurant = Long.parseLong(options.getOrDefault("restaurant", "1"));
      UserOutput user =
          users.execute(
              restaurant,
              new NewUser(options.getOrDefault("name", "Administrador"), email, password));
      System.out.printf(
          "Usuário %d criado: %s (restaurante %d).%n",
          user.id(), user.email(), user.restaurantId());
      return 0;
    } catch (DomainException | NumberFormatException error) {
      System.err.println("Erro: " + error.getMessage());
      return 1;
    }
  }

  static Map<String, String> parse(String... options) {
    Map<String, String> parsed = new HashMap<>();
    for (String option : options) {
      if (option.startsWith("--") && option.contains("=")) {
        int equals = option.indexOf('=');
        parsed.put(option.substring(2, equals), option.substring(equals + 1));
      }
    }
    return parsed;
  }
}
