package com.goomer.menu.shared.application;

import java.util.function.Supplier;

/**
 * Faz a escrita e grava a entrada de auditoria na mesma transação: se a escrita falhar, não há log;
 * se o log falhar, a escrita é desfeita.
 */
public final class Auditor {
  private final AuditLog log;
  private final TransactionManager transactions;

  public Auditor(AuditLog log, TransactionManager transactions) {
    this.log = log;
    this.transactions = transactions;
  }

  public <T> T run(Actor actor, Supplier<Audit.Audited<T>> work) {
    return transactions.run(
        () -> {
          Audit.Audited<T> done = work.get();
          log.record(Audit.Entry.of(actor, done.audit()));
          return done.result();
        });
  }
}
