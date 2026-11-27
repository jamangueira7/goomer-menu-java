package com.goomer.menu.shared.application;

import java.util.function.Supplier;

/** Porta de transação: tudo o que roda dentro de {@code run} é gravado junto, ou nada é. */
@FunctionalInterface
public interface TransactionManager {
  <T> T run(Supplier<T> work);
}
