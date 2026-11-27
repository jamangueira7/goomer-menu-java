package com.goomer.menu.shared.infrastructure;

import com.goomer.menu.shared.domain.Clock;
import java.time.Instant;

public final class SystemClock implements Clock {
  @Override
  public Instant now() {
    return Instant.now();
  }
}
