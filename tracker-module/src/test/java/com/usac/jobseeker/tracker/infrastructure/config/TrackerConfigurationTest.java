package com.usac.jobseeker.tracker.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class TrackerConfigurationTest {

  @Test
  void theStageMessageUseCaseIsBuiltFromItsPort() {
    assertThat(
            new TrackerConfiguration()
                .getMyStageMessageUseCase((who, id) -> Optional.empty(), (u, o) -> {}))
        .isNotNull();
  }
}
