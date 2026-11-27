package com.goomer.menu.bootstrap;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Ponto de entrada. Sem argumentos, sobe a API. Com {@code seed} ou {@code create-admin}, roda o
 * comando sem servidor web e encerra (é o que o serviço {@code migrate} do compose usa).
 */
@SpringBootApplication(scanBasePackages = "com.goomer.menu")
@ConfigurationPropertiesScan
public class GoomerMenuApplication {

  public static void main(String[] args) {
    if (args.length > 0 && Commands.NAMES.contains(args[0])) {
      System.exit(runCommand(args));
    }
    SpringApplication.run(GoomerMenuApplication.class, args);
  }

  private static int runCommand(String[] args) {
    SpringApplication app = new SpringApplication(GoomerMenuApplication.class);
    app.setWebApplicationType(WebApplicationType.NONE);
    // O perfil "migrate" liga o Flyway: as migrations rodam antes do seed.
    app.setAdditionalProfiles(args[0].equals(Commands.SEED) ? "migrate" : "cli");
    String[] options = Arrays.copyOfRange(args, 1, args.length);
    try (ConfigurableApplicationContext context = app.run()) {
      return context.getBean(Commands.class).run(args[0], options);
    }
  }
}
