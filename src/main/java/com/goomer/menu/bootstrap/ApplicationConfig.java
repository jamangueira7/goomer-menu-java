package com.goomer.menu.bootstrap;

import com.goomer.menu.audit.application.ListAuditLogsUseCase;
import com.goomer.menu.audit.infrastructure.JdbcAuditLog;
import com.goomer.menu.auth.application.ForgotPasswordUseCase;
import com.goomer.menu.auth.application.LoginUseCase;
import com.goomer.menu.auth.application.ResetPasswordUseCase;
import com.goomer.menu.auth.infrastructure.JdbcAuthStores;
import com.goomer.menu.auth.infrastructure.JwtAccessTokens;
import com.goomer.menu.auth.infrastructure.SmtpMailer;
import com.goomer.menu.menu.application.GetMenuUseCase;
import com.goomer.menu.menu.infrastructure.JdbcMenuReader;
import com.goomer.menu.menu.infrastructure.JdbcRestaurantRepository;
import com.goomer.menu.product.application.ChangeProductVisibilityUseCase;
import com.goomer.menu.product.application.CreateProductUseCase;
import com.goomer.menu.product.application.DeleteProductUseCase;
import com.goomer.menu.product.application.GetProductUseCase;
import com.goomer.menu.product.application.ListProductsUseCase;
import com.goomer.menu.product.application.ReorderProductsUseCase;
import com.goomer.menu.product.application.UpdateProductUseCase;
import com.goomer.menu.product.infrastructure.JdbcProductRepository;
import com.goomer.menu.promotion.application.CreatePromotionUseCase;
import com.goomer.menu.promotion.application.DeletePromotionUseCase;
import com.goomer.menu.promotion.application.GetPromotionUseCase;
import com.goomer.menu.promotion.application.ListPromotionsUseCase;
import com.goomer.menu.promotion.application.UpdatePromotionUseCase;
import com.goomer.menu.promotion.infrastructure.JdbcPromotionRepository;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.application.TransactionManager;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.shared.infrastructure.SpringTransactionManager;
import com.goomer.menu.shared.infrastructure.SystemClock;
import com.goomer.menu.user.application.CreateUserUseCase;
import com.goomer.menu.user.application.DeleteUserUseCase;
import com.goomer.menu.user.application.ListUsersUseCase;
import com.goomer.menu.user.infrastructure.Argon2idPasswordHasher;
import com.goomer.menu.user.infrastructure.JdbcUserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * Único ponto de composição: liga cada porta à sua implementação. Domínio e aplicação não têm
 * nenhuma anotação do Spring; os casos de uso nascem aqui, com {@code new}.
 */
@Configuration(proxyBeanMethods = false)
public class ApplicationConfig {

  @Bean
  Clock clock() {
    return new SystemClock();
  }

  /** As peças de infraestrutura, montadas uma vez e compartilhadas pelos casos de uso. */
  record Infrastructure(
      JdbcProductRepository products,
      JdbcPromotionRepository promotions,
      JdbcUserRepository users,
      JdbcRestaurantRepository restaurants,
      JdbcAuthStores authStores,
      JdbcAuditLog auditLog,
      Argon2idPasswordHasher hasher,
      Auditor auditor) {}

  @Bean
  Infrastructure infrastructure(
      JdbcClient jdbc, PlatformTransactionManager platform, Clock clock, JsonMapper json) {
    TransactionManager transactions = new SpringTransactionManager(platform);
    JdbcAuditLog auditLog = new JdbcAuditLog(jdbc, clock, json);
    return new Infrastructure(
        new JdbcProductRepository(jdbc, transactions),
        new JdbcPromotionRepository(jdbc, transactions),
        new JdbcUserRepository(jdbc),
        new JdbcRestaurantRepository(jdbc),
        new JdbcAuthStores(jdbc),
        auditLog,
        new Argon2idPasswordHasher(),
        // Toda escrita de negócio passa pelo Auditor: escrita e log na mesma transação.
        new Auditor(auditLog, transactions));
  }

  @Bean
  JwtAccessTokens accessTokens(AppProperties properties, Clock clock) {
    return new JwtAccessTokens(properties.jwtSecret(), clock);
  }

  @Bean
  GetMenuUseCase getMenu(Infrastructure infra, JdbcClient jdbc, Clock clock) {
    return new GetMenuUseCase(infra.restaurants(), new JdbcMenuReader(jdbc), clock);
  }

  @Bean
  ListAuditLogsUseCase listAuditLogs(Infrastructure infra, Clock clock) {
    return new ListAuditLogsUseCase(infra.restaurants(), infra.users(), infra.auditLog(), clock);
  }

  @Bean
  LoginUseCase login(Infrastructure infra, JwtAccessTokens tokens) {
    return new LoginUseCase(infra.users(), infra.hasher(), tokens);
  }

  @Bean
  ForgotPasswordUseCase forgotPassword(
      Infrastructure infra, JavaMailSender mailSender, AppProperties properties, Clock clock) {
    return new ForgotPasswordUseCase(
        infra.users(),
        infra.authStores(),
        infra.authStores(),
        new SmtpMailer(mailSender, properties.mailFrom()),
        clock,
        infra.auditor(),
        properties.resetUrl());
  }

  @Bean
  ResetPasswordUseCase resetPassword(Infrastructure infra, Clock clock) {
    return new ResetPasswordUseCase(
        infra.users(), infra.authStores(), infra.hasher(), clock, infra.auditor());
  }

  @Bean
  ListProductsUseCase listProducts(Infrastructure infra) {
    return new ListProductsUseCase(infra.products());
  }

  @Bean
  CreateProductUseCase createProduct(Infrastructure infra) {
    return new CreateProductUseCase(infra.products(), infra.auditor());
  }

  @Bean
  GetProductUseCase getProduct(Infrastructure infra) {
    return new GetProductUseCase(infra.products());
  }

  @Bean
  UpdateProductUseCase updateProduct(Infrastructure infra) {
    return new UpdateProductUseCase(infra.products(), infra.auditor());
  }

  @Bean
  ChangeProductVisibilityUseCase changeProductVisibility(Infrastructure infra) {
    return new ChangeProductVisibilityUseCase(infra.products(), infra.auditor());
  }

  @Bean
  ReorderProductsUseCase reorderProducts(Infrastructure infra) {
    return new ReorderProductsUseCase(infra.products(), infra.auditor());
  }

  @Bean
  DeleteProductUseCase deleteProduct(Infrastructure infra) {
    return new DeleteProductUseCase(infra.products(), infra.promotions(), infra.auditor());
  }

  @Bean
  ListPromotionsUseCase listPromotions(Infrastructure infra) {
    return new ListPromotionsUseCase(infra.promotions());
  }

  @Bean
  CreatePromotionUseCase createPromotion(Infrastructure infra) {
    return new CreatePromotionUseCase(infra.products(), infra.promotions(), infra.auditor());
  }

  @Bean
  GetPromotionUseCase getPromotion(Infrastructure infra) {
    return new GetPromotionUseCase(infra.promotions());
  }

  @Bean
  UpdatePromotionUseCase updatePromotion(Infrastructure infra) {
    return new UpdatePromotionUseCase(infra.products(), infra.promotions(), infra.auditor());
  }

  @Bean
  DeletePromotionUseCase deletePromotion(Infrastructure infra) {
    return new DeletePromotionUseCase(infra.promotions(), infra.auditor());
  }

  @Bean
  ListUsersUseCase listUsers(Infrastructure infra) {
    return new ListUsersUseCase(infra.users());
  }

  @Bean
  CreateUserUseCase createUser(Infrastructure infra) {
    return new CreateUserUseCase(infra.users(), infra.hasher(), infra.auditor());
  }

  @Bean
  DeleteUserUseCase deleteUser(Infrastructure infra) {
    return new DeleteUserUseCase(infra.users(), infra.auditor());
  }
}
