package com.goomer.menu.support;

import com.goomer.menu.shared.domain.Clock;
import java.time.Duration;
import java.time.Instant;

/** Relógio parado num instante; o padrão é quarta-feira, 2/12/2026, 18:30 em São Paulo. */
public final class FixedClock implements Clock {
  public static final String WEDNESDAY_1830_SAO_PAULO = "2026-12-02T21:30:00Z";

  private Instant instant;

  public FixedClock() {
    this(WEDNESDAY_1830_SAO_PAULO);
  }

  public FixedClock(String iso) {
    this.instant = Instant.parse(iso);
  }

  @Override
  public Instant now() {
    return instant;
  }

  public void set(String iso) {
    instant = Instant.parse(iso);
  }

  public void advanceMinutes(long minutes) {
    instant = instant.plus(Duration.ofMinutes(minutes));
  }

  public void reset() {
    set(WEDNESDAY_1830_SAO_PAULO);
  }
}
