package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.application.usecase.getmycompany.MyCompany;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesUseCase;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipCommand;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las rutas de empresa, respaldo y avisos solo traducen. */
class CompanyControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId colleague = new AccountId(UUID.randomUUID());
  private final List<Object> received = new ArrayList<>();

  private final CompanyController company =
      new CompanyController(
          account ->
              new MyCompany(
                  Optional.of(new MyCompany.Membership("Acme", true)),
                  List.of(colleague),
                  Optional.of(new MyCompany.Backup(colleague, true)),
                  List.of(),
                  List.of(colleague)),
          received::add,
          received::add,
          received::add,
          received::add,
          received::add);

  @Test
  void myCompanyListsIdentifiersOnly() {
    var view = company.company(principal);

    assertThat(view.companyName()).isEqualTo("Acme");
    assertThat(view.status()).isEqualTo("ACTIVE");
    assertThat(view.backupAccountId()).isEqualTo(colleague.toString());
    assertThat(view.backupAccepted()).isTrue();
    assertThat(view.backingFor()).containsExactly(colleague.toString());
  }

  @Test
  void everyActionPassesTheCallerOn() {
    company.requestMembership(principal, new CompanyController.CompanyName("Acme"));
    company.leaveCompany(principal);
    company.configureBackup(principal, new CompanyController.BackupChoice(colleague.value()));
    company.removeBackup(principal);
    company.acceptBackup(principal, colleague.toString());

    assertThat(received).hasSize(5);
    var empty = new CompanyController.BackupChoice(null);
    assertThatThrownBy(() -> company.configureBackup(principal, empty))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> company.acceptBackup(principal, "x"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theOperatorChannelPassesEachDecision() {
    List<ReviewCompanyMembershipCommand> decisions = new ArrayList<>();
    var review =
        new CompanyReviewController(
            operator ->
                List.of(
                    new CompanyMembership(
                        colleague, null, "Acme", CompanyMembership.Status.PENDING, Instant.EPOCH)),
            decisions::add);

    assertThat(review.pendingMemberships(principal))
        .singleElement()
        .satisfies(p -> assertThat(p.companyName()).isEqualTo("Acme"));
    review.approveMembership(principal, colleague.toString());
    review.rejectMembership(principal, colleague.toString());
    review.removeMember(principal, colleague.toString());

    assertThat(decisions)
        .extracting(ReviewCompanyMembershipCommand::decision)
        .containsExactly(
            ReviewCompanyMembershipCommand.Decision.APPROVE,
            ReviewCompanyMembershipCommand.Decision.REJECT,
            ReviewCompanyMembershipCommand.Decision.REMOVE);
  }

  @Test
  void noticesCarryTheirCode() {
    ListMyNoticesUseCase notices =
        new ListMyNoticesUseCase() {
          @Override
          public List<NoticeStorePort.Notice> execute(AccountId account) {
            return List.of(
                new NoticeStorePort.Notice(NoticeType.BACKUP_REMOVED, Instant.EPOCH, false));
          }

          @Override
          public long countUnread(AccountId account) {
            return 1;
          }

          @Override
          public void markAllRead(AccountId account) {
            received.add(account);
          }
        };

    assertThat(new NoticeController(notices).myNotices(principal))
        .singleElement()
        .satisfies(n -> assertThat(n.type()).isEqualTo("BACKUP_REMOVED"));
    assertThat(received).isEmpty();
  }
}
