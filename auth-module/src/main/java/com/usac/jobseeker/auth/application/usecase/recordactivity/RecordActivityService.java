package com.usac.jobseeker.auth.application.usecase.recordactivity;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El día es UTC. No lleva
 * métrica propia: se llama en cada petición que cambia algo y la métrica ya es la de esa petición.
 */
public class RecordActivityService implements RecordActivityUseCase {

  private final ActivityStorePort activity;
  private final Clock clock;

  public RecordActivityService(ActivityStorePort activity, Clock clock) {
    this.activity = Objects.requireNonNull(activity, "activity");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(RecordActivityCommand command) {
    activity.record(
        command.account(), LocalDate.now(clock.withZone(ZoneOffset.UTC)), command.category());
  }
}
