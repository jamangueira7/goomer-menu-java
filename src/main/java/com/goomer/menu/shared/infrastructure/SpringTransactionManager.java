package com.goomer.menu.shared.infrastructure;

import com.goomer.menu.shared.application.TransactionManager;
import java.util.function.Supplier;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A porta de transação sobre o {@code TransactionTemplate} do Spring. O {@code JdbcClient} pega a
 * conexão da transação corrente sozinho, então os repositórios não mudam dentro ou fora dela.
 * Transações aninhadas entram na de fora (PROPAGATION_REQUIRED).
 */
public final class SpringTransactionManager implements TransactionManager {
  private final TransactionTemplate template;

  public SpringTransactionManager(PlatformTransactionManager transactions) {
    this.template = new TransactionTemplate(transactions);
  }

  @Override
  public <T> T run(Supplier<T> work) {
    return template.execute(status -> work.get());
  }
}
