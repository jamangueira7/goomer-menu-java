package com.goomer.menu.shared.domain;

import java.time.Instant;

/** Relógio injetável: a hora "agora" nunca vem de {@code Instant.now()} espalhado pelo código. */
@FunctionalInterface
public interface Clock {
  Instant now();
}
