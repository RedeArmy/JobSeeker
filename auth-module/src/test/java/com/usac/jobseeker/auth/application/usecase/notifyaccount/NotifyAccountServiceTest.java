package com.usac.jobseeker.auth.application.usecase.notifyaccount;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.company.InMemoryCompanies;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TD-061: los cambios de una postulación se agrupan mientras el aviso anterior siga sin leer. */
class NotifyAccountServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);

  private final InMemoryCompanies notices = new InMemoryCompanies();
  private final AccountId ana = new AccountId(UUID.randomUUID());

  private NotifyAccountService service(Duration window) {
    return new NotifyAccountService(notices, CLOCK, window);
  }

  @Test
  void anUnreadApplicationUpdateAbsorbsTheNextOnesButOtherTypesAlwaysNotify() {
    NotifyAccountService service = service(Duration.ofHours(1));

    service.execute(ana, "APPLICATION_UPDATED");
    service.execute(ana, "APPLICATION_UPDATED");
    service.execute(ana, "FOLLOW_UP_REQUEST");
    service.execute(ana, "FOLLOW_UP_REQUEST");

    assertThat(notices.noticesOf(ana))
        .containsExactly(
            NoticeType.APPLICATION_UPDATED,
            NoticeType.FOLLOW_UP_REQUEST,
            NoticeType.FOLLOW_UP_REQUEST);
  }

  @Test
  void onceReadOrWithoutAWindowEveryChangeNotifies() {
    service(Duration.ofHours(1)).execute(ana, "APPLICATION_UPDATED");
    notices.markAllRead(ana, CLOCK.instant());
    service(Duration.ofHours(1)).execute(ana, "APPLICATION_UPDATED");
    service(Duration.ZERO).execute(ana, "APPLICATION_UPDATED");

    assertThat(notices.noticesOf(ana)).hasSize(3);
  }
}
