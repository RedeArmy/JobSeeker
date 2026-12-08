package com.usac.jobseeker.common.application.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class KeysetBatchesTest {

  // Sigue desde la última clave mientras la tanda venga llena y suma lo leído y lo cambiado.
  @Test
  void walksFromTheLastKeyUntilABatchComesShort() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    List<UUID> asked = new ArrayList<>();

    KeysetBatches.Batch total =
        KeysetBatches.walk(
            2,
            previous -> {
              asked.add(previous.last());
              return switch (asked.size()) {
                case 1 -> new KeysetBatches.Batch(first, 2, 1);
                case 2 -> new KeysetBatches.Batch(second, 1, 1);
                default -> throw new AssertionError("una tanda de más");
              };
            });

    assertThat(asked).containsExactly(null, first);
    assertThat(total).isEqualTo(new KeysetBatches.Batch(second, 3, 2));
  }

  @Test
  void anEmptyTableTakesOneBatch() {
    KeysetBatches.Batch total =
        KeysetBatches.walk(500, previous -> new KeysetBatches.Batch(null, 0, 0));

    assertThat(total).isEqualTo(new KeysetBatches.Batch(null, 0, 0));
  }
}
