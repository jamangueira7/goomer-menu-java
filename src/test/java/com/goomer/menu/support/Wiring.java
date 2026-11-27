package com.goomer.menu.support;

import com.goomer.menu.audit.infrastructure.JdbcAuditLog;
import com.goomer.menu.shared.application.AuditLog;
import com.goomer.menu.shared.application.Auditor;
import com.goomer.menu.shared.application.TransactionManager;
import com.goomer.menu.shared.domain.Clock;
import com.goomer.menu.shared.infrastructure.SpringTransactionManager;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

/** Montagem à mão das peças de infraestrutura para os testes de integração (sem Spring). */
public final class Wiring {
  public static final JsonMapper JSON = JsonMapper.builder().build();

  private Wiring() {}

  public static TransactionManager transactions() {
    return new SpringTransactionManager(TestDatabase.transactions());
  }

  public static JdbcAuditLog auditLog(Clock clock) {
    return new JdbcAuditLog(TestDatabase.jdbc(), clock, JSON);
  }

  public static Auditor auditor(Clock clock) {
    return auditor(auditLog(clock));
  }

  public static Auditor auditor(AuditLog log) {
    return new Auditor(log, transactions());
  }

  public static JdbcClient jdbc() {
    return TestDatabase.jdbc();
  }
}
