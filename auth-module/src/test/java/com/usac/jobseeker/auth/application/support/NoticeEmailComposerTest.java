package com.usac.jobseeker.auth.application.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El texto del correo y su baja de un clic (ADR-0022, decisiones 6 y 7). */
class NoticeEmailComposerTest {

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final UnsubscribeTokenPort tokens =
      new UnsubscribeTokenPort() {
        @Override
        public String issue(AccountId who, NotificationCategory category) {
          return "ficha-" + category;
        }

        @Override
        public Optional<Subject> verify(String token) {
          return Optional.empty();
        }
      };
  private final NoticeEmailComposer composer =
      new NoticeEmailComposer(
          "https://jobseeker.example///",
          "/notificaciones/baja",
          "/app/account/notifications",
          tokens);

  private EmailMessage compose(NoticeType type) {
    return composer.compose("ana@example.test", account, type);
  }

  @Test
  void anOptionalNoticeCarriesTheOneClickUnsubscribeInTheBodyAndTheHeaders() {
    EmailMessage message = compose(NoticeType.BACKUP_REQUESTED);

    assertThat(message.subject()).startsWith("JobSeeker: ");
    assertThat(message.body())
        .contains("Un colega te pide ser su reclutador de respaldo.")
        .contains("https://jobseeker.example/app/home")
        .contains("https://jobseeker.example/notificaciones/baja?t=ficha-ACCOUNT")
        .contains("https://jobseeker.example/app/account/notifications");
    assertThat(message.headers())
        .containsEntry(
            "List-Unsubscribe", "<https://jobseeker.example/notificaciones/baja?t=ficha-ACCOUNT>")
        .containsEntry("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
  }

  @Test
  void aMandatoryNoticeOffersNoUnsubscribeAndSaysWhy() {
    EmailMessage message = compose(NoticeType.MEMBERSHIP_APPROVED);

    assertThat(message.headers()).isEmpty();
    assertThat(message.body())
        .doesNotContain("/notificaciones/baja")
        .contains("cambia lo que puedes hacer en tu cuenta");
  }

  @Test
  void aNoticeOfInvitationsUsesItsOwnCategoryInTheToken() {
    assertThat(compose(NoticeType.RECONTACT_INVITATION).body()).contains("t=ficha-INVITATIONS");
  }

  @Test
  void everyTypeComposesAndNeverShowsTheAddress() {
    for (NoticeType type : NoticeType.values()) {
      assertThat(compose(type).body()).as(type.name()).doesNotContain("ana@example.test");
    }
  }

  @Test
  void withoutAPublicUrlItIsNotReady() {
    assertThat(composer.ready()).isTrue();
    assertThat(new NoticeEmailComposer("  ", "/b", "/p", tokens).ready()).isFalse();
    assertThat(new NoticeEmailComposer(null, "/b", "/p", tokens).ready()).isFalse();
  }
}
