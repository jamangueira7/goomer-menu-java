package com.goomer.menu.shared.application;

/** Porta do log de auditoria (só INSERT). A hora da entrada vem do Clock, na implementação. */
@FunctionalInterface
public interface AuditLog {
  void record(Audit.Entry entry);
}
