package com.goomer.menu.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * A regra de dependência das camadas, checada a cada build: domínio puro, aplicação sem framework e
 * as camadas de fora sem se conhecerem.
 */
@AnalyzeClasses(packages = "com.goomer.menu", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  /** Só o próprio domínio e o básico do JDK: nada de application, Spring, Jackson ou java.sql. */
  @ArchTest
  static final ArchRule DOMAIN_IS_PURE =
      classes()
          .that()
          .resideInAPackage("com.goomer.menu..domain..")
          .should()
          .onlyDependOnClassesThat()
          .resideInAnyPackage(
              "com.goomer.menu..domain..",
              "java.lang..",
              "java.util..",
              "java.time..",
              "java.math..")
          .because("o domínio se testa só com new, sem framework nem banco");

  @ArchTest
  static final ArchRule APPLICATION_IGNORES_THE_OUTSIDE =
      noClasses()
          .that()
          .resideInAPackage("com.goomer.menu..application..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "com.goomer.menu..infrastructure..",
              "com.goomer.menu..http..",
              "com.goomer.menu.bootstrap..",
              "org.springframework..",
              "jakarta..",
              "tools.jackson..",
              "com.fasterxml..",
              "java.sql..")
          .because("os casos de uso são classes simples, instanciadas no ponto de composição");

  @ArchTest
  static final ArchRule INFRASTRUCTURE_IGNORES_HTTP =
      noClasses()
          .that()
          .resideInAPackage("com.goomer.menu..infrastructure..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("com.goomer.menu..http..", "com.goomer.menu.bootstrap..");

  @ArchTest
  static final ArchRule HTTP_IGNORES_INFRASTRUCTURE =
      noClasses()
          .that()
          .resideInAPackage("com.goomer.menu..http..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("com.goomer.menu..infrastructure..", "com.goomer.menu.bootstrap..");

  @ArchTest
  static final ArchRule NO_SPRING_ANNOTATIONS_IN_THE_CORE =
      noClasses()
          .that()
          .resideInAnyPackage("com.goomer.menu..domain..", "com.goomer.menu..application..")
          .should()
          .beAnnotatedWith("org.springframework.stereotype.Component")
          .orShould()
          .beAnnotatedWith("org.springframework.stereotype.Service");
}
