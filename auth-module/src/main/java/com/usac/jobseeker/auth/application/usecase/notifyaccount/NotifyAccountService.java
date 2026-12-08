package com.usac.jobseeker.auth.application.usecase.notifyaccount;

import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class NotifyAccountService implements NotifyAccountUseCase {

  private final NoticeStorePort notices;
  private final Clock clock;
  private final Duration groupWindow;

  /**
   * @param groupWindow cuánto tiempo un aviso agrupable sin leer absorbe a los siguientes de su
   *     tipo (TD-061); cero o negativo no agrupa
   */
  public NotifyAccountService(NoticeStorePort notices, Clock clock, Duration groupWindow) {
    this.notices = Objects.requireNonNull(notices, "notices");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.groupWindow = Objects.requireNonNull(groupWindow, "groupWindow");
  }

  // Se une a la transacción de quien avisa: el aviso queda solo si lo que avisa también queda.
  @Override
  @Transactional
  public void execute(AccountId account, String noticeType) {
    NoticeType type = NoticeType.valueOf(noticeType);
    Instant now = clock.instant();
    // TD-061: si ya hay uno igual sin leer y reciente, no se crea otro, y por tanto tampoco sale
    // otro correo. Al leerlo o pasada la ventana, el siguiente vuelve a avisar. Dos eventos
    // simultáneos pueden crear dos: se acepta, porque el peor caso es el comportamiento anterior.
    if (type.grouped()
        && groupWindow.isPositive()
        && notices.hasUnreadSince(account, type, now.minus(groupWindow))) {
      return;
    }
    notices.add(account, type, now);
  }
}
