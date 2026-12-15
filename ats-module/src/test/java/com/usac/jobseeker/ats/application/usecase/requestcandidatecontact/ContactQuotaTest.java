package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ContactDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContactQuotaTest {

  private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final List<String> calls = new ArrayList<>();
  private final List<UUID> marked = new ArrayList<>();
  private boolean independent;
  private boolean unavailable;
  private ContactLedgerPort.Sent sent = new ContactLedgerPort.Sent(0, 0);

  private final ContactLedgerPort ledger =
      new ContactLedgerPort() {
        @Override
        public void lock(AccountId who) {
          calls.add("lock");
        }

        @Override
        public Sent since(AccountId who, Instant from) {
          assertThat(from).isEqualTo(NOW.minus(Duration.ofHours(24)));
          calls.add("count");
          return sent;
        }

        @Override
        public void markToUnavailable(UUID invitationId) {
          marked.add(invitationId);
        }
      };

  private final ContactQuota quota =
      new ContactQuota(
          new ContactQuotaPolicy(
              new ContactQuotaPolicy.Limit(30, 5),
              new ContactQuotaPolicy.Limit(10, 0),
              Duration.ofHours(24)),
          who -> independent,
          (who, viewer) -> unavailable,
          ledger,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void theLimitsMustMakeSense() {
    var limit = new ContactQuotaPolicy.Limit(1, 1);
    Duration day = Duration.ofHours(24);
    Duration backwards = Duration.ofHours(-1);

    assertThatThrownBy(() -> new ContactQuotaPolicy.Limit(-1, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ContactQuotaPolicy.Limit(1, -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ContactQuotaPolicy.Limit(1, 2))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ContactQuotaPolicy(limit, limit, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ContactQuotaPolicy(limit, limit, backwards))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new ContactQuotaPolicy(limit, limit, day).window()).isEqualTo(day);
  }

  private void assertDenied(ContactDeniedException.Reason reason) {
    assertThatThrownBy(() -> quota.admit(recruiter, candidate))
        .isInstanceOfSatisfying(
            ContactDeniedException.class, e -> assertThat(e.reason()).isEqualTo(reason));
  }

  @Test
  void aCompanyRecruiterStopsAtThirtyAndCountsUnderTheLock() {
    sent = new ContactLedgerPort.Sent(29, 0);
    assertThat(quota.admit(recruiter, candidate).unavailable()).isFalse();
    assertThat(calls).containsExactly("lock", "count");

    sent = new ContactLedgerPort.Sent(30, 0);
    assertDenied(ContactDeniedException.Reason.QUOTA_EXCEEDED);
  }

  @Test
  void onlyFiveOfThoseContactsMayGoToUnavailableCandidates() {
    unavailable = true;
    sent = new ContactLedgerPort.Sent(4, 4);
    var admission = quota.admit(recruiter, candidate);
    UUID invitation = UUID.randomUUID();
    quota.settle(admission, invitation);
    assertThat(marked).containsExactly(invitation);

    sent = new ContactLedgerPort.Sent(5, 5);
    assertDenied(ContactDeniedException.Reason.QUOTA_EXCEEDED);
    unavailable = false;
    assertThat(quota.admit(recruiter, candidate).unavailable()).isFalse();
  }

  @Test
  void anIndependentStopsAtTenAndNeverWritesToUnavailableCandidates() {
    independent = true;
    sent = new ContactLedgerPort.Sent(10, 0);
    assertDenied(ContactDeniedException.Reason.QUOTA_EXCEEDED);

    sent = new ContactLedgerPort.Sent(0, 0);
    unavailable = true;
    assertDenied(ContactDeniedException.Reason.UNAVAILABLE_NOT_ALLOWED);
  }
}
