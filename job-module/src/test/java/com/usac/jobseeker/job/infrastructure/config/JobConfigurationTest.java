package com.usac.jobseeker.job.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcJobPostingRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcJobRequirementsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** El cableado de los casos de uso se construye con sus puertos reales. */
class JobConfigurationTest {

  private final JobConfiguration config = new JobConfiguration();
  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());

  // Una prueba de cableado: cada aserción es un caso de uso que debe poder construirse.
  @SuppressWarnings("java:S5961")
  @Test
  void everyUseCaseIsBuiltFromItsAdapters() {
    JdbcJobPostingRepository postings = config.jdbcJobPostingRepository(jdbc);
    JdbcJobRequirementsRepository requirements = config.jdbcJobRequirementsRepository(jdbc);
    var succession =
        new com.usac.jobseeker.job.application.support.SuccessionPort() {
          @Override
          public Plan plan(com.usac.jobseeker.common.domain.model.AccountId account) {
            return new Plan(java.util.Optional.empty(), java.util.Optional.empty());
          }

          @Override
          public boolean canReceive(
              com.usac.jobseeker.common.domain.model.AccountId backup, java.util.UUID companyId) {
            return false;
          }

          @Override
          public Standing standing(com.usac.jobseeker.common.domain.model.AccountId account) {
            return Standing.ACTIVE;
          }

          @Override
          public void notify(
              com.usac.jobseeker.common.domain.model.AccountId account, String noticeType) {
            // Esta prueba solo comprueba el cableado: nadie llega a avisar.
          }
        };
    var access = config.postingAccess(postings, succession);
    JobChange change =
        config.jobChange(
            postings, requirements, new AllowAll(), event -> {}, (useCase, outcome) -> {}, access);
    assertThat(config.createJobPostingUseCase(postings, change, succession)).isNotNull();
    var orphans = config.orphanedPostings(postings, succession);
    assertThat(config.listOrphanedPostingsUseCase(account -> false, orphans)).isNotNull();
    assertThat(
            config.assignOrphanedPostingUseCase(
                account -> false, orphans, postings, succession, entry -> {}, (u, o) -> {}))
        .isNotNull();
    assertThat(config.getRecontactScopeUseCase(postings, access, succession)).isNotNull();
    var reassign = config.reassignOwnerPostingsUseCase(postings, succession, change);
    assertThat(config.ownerAccountEventsConsumer(reassign)).isNotNull();
    assertThat(config.updateJobPostingUseCase(change)).isNotNull();
    var rules = config.jdbcEligibilityRulesRepository(jdbc);
    var invitations = config.jdbcCandidateInvitationRepository(jdbc);
    com.usac.jobseeker.job.application.support.CandidateFactsPort noFacts =
        account -> com.usac.jobseeker.job.domain.model.CandidateFacts.NONE;
    var eligibility =
        config.validateJobEligibilityUseCase(rules, noFacts, invitations, (u, o) -> {});
    assertThat(eligibility).isNotNull();
    assertThat(config.manageEligibilityRulesUseCase(rules, change)).isNotNull();
    assertThat(config.getEligibilityRulesUseCase(rules, change, (u, o) -> {})).isNotNull();
    assertThat(
            config.getJobPostingUseCase(
                postings,
                requirements,
                new AllowAll(),
                (u, o) -> {},
                access,
                eligibility,
                new com.usac.jobseeker.job.application.support.PostingVisibility(
                    postings, a -> com.usac.jobseeker.job.application.support.HiddenPostings.NONE)))
        .isNotNull();
    com.usac.jobseeker.job.application.support.SkillLinkPort skillLinks =
        names -> java.util.Map.of();
    assertThat(config.manageJobRequirementsUseCase(requirements, change, skillLinks)).isNotNull();
    var relink = config.relinkJobRequirementsUseCase(requirements, skillLinks, (u, o) -> {});
    assertThat(config.jobSkillTaxonomyRelinkConsumer(relink, 500).name())
        .isEqualTo("job-relink-requirements");
    var gate =
        config.publishingGate(
            account -> RecruiterVerification.VERIFIED,
            postings,
            new JobProperties(
                new JobProperties.Publishing(2, 100),
                new JobProperties.Questions(200),
                new JobProperties.Lifecycle(4, 200),
                new JobProperties.Scheduling(365, 24, 100, "America/Guatemala")));
    assertThat(
            config.transitionJobPostingUseCase(
                change, gate, entry -> {}, config.jdbcScheduledTransitionRepository(jdbc)))
        .isNotNull();
    var lifecycle = new JobProperties(null, null, new JobProperties.Lifecycle(4, 200), null);
    var archive = config.archiveExpiredClosedJobPostingsUseCase(postings, change, lifecycle);
    assertThat(config.archiveClosedJobPostingsJob(archive)).isNotNull();
    var closeReported = config.closeReportedJobPostingUseCase(postings, change);
    assertThat(config.reportedJobPostingConsumer(closeReported)).isNotNull();
    var saved = config.jdbcSavedJobSearchRepository(jdbc);
    var ports = com.usac.jobseeker.common.application.features.FeatureFlagsPort.NONE;
    assertThat(config.manageSavedJobSearchesUseCase(new AllowAll(), saved, ports, (u, o) -> {}))
        .isNotNull();
    assertThat(config.listSavedJobSearchesUseCase(new AllowAll(), saved, ports)).isNotNull();
    var erase = config.eraseSavedJobSearchesUseCase(saved, (u, o) -> {});
    assertThat(config.savedSearchesErasureConsumer(erase)).isNotNull();
    var alerts =
        config.runSavedJobSearchAlertsUseCase(
            saved,
            (criteria, semantic, facts, hidden) ->
                new com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSearchStorePort
                    .Hits(java.util.List.of(), 0),
            postings,
            new AllowAll(),
            ports,
            account -> com.usac.jobseeker.job.domain.model.CandidateFacts.NONE,
            account -> com.usac.jobseeker.job.application.support.HiddenPostings.NONE,
            (account, type) -> {},
            (u, o) -> {});
    assertThat(config.runSavedJobSearchAlertsJob(alerts)).isNotNull();
    var detail =
        config.getJobPostingUseCase(
            postings,
            requirements,
            new AllowAll(),
            (u, o) -> {},
            access,
            eligibility,
            new com.usac.jobseeker.job.application.support.PostingVisibility(
                postings, a -> com.usac.jobseeker.job.application.support.HiddenPostings.NONE));
    var noCards =
        new com.usac.jobseeker.job.application.support.RecruiterCardPort() {
          @Override
          public java.util.Optional<Card> byAccount(
              com.usac.jobseeker.common.domain.model.AccountId account) {
            return java.util.Optional.empty();
          }

          @Override
          public java.util.Optional<Card> byPublicId(java.util.UUID publicId) {
            return java.util.Optional.empty();
          }

          @Override
          public java.util.Optional<Photo> photoOf(
              com.usac.jobseeker.common.domain.model.AccountId account) {
            return java.util.Optional.empty();
          }
        };
    assertThat(
            config.getRecruiterProfileUseCase(
                detail,
                postings,
                noCards,
                account -> com.usac.jobseeker.common.domain.model.RecruiterBadge.COMPANY,
                ports))
        .isNotNull();
    var schedules = config.jdbcScheduledTransitionRepository(jdbc);
    var scheduling = new JobProperties.Scheduling(365, 24, 100, "America/Guatemala");
    var withScheduling = new JobProperties(null, null, null, scheduling);
    assertThat(
            config.scheduleJobPostingTransitionUseCase(
                change, schedules, ports, entry -> {}, withScheduling))
        .isNotNull();
    assertThat(
            config.cancelScheduledJobPostingTransitionUseCase(
                change, schedules, ports, entry -> {}))
        .isNotNull();
    assertThat(config.listScheduledJobPostingTransitionsUseCase(change, schedules, ports))
        .isNotNull();
    var execute =
        config.executeScheduledJobPostingTransitionsUseCase(
            schedules,
            postings,
            change,
            gate,
            new AllowAll(),
            ports,
            succession,
            entry -> {},
            withScheduling);
    assertThat(config.executeScheduledJobPostingTransitionsJob(execute)).isNotNull();
    assertThat(config.setAcceptingApplicationsUseCase(change)).isNotNull();
    assertThat(config.setRecruitingStageUseCase(change)).isNotNull();
    assertThat(config.getJobSignalsUseCase(postings, requirements, (u, o) -> {})).isNotNull();
  }

  // BR-JOB-06: el plazo de archivado vive entre 3 y 5 días y la tanda no puede ser vacía.
  @Test
  void theArchivalDelayMustStayInsideTheRuleAndTheBatchBePositive() {
    for (int days : new int[] {3, 4, 5}) {
      assertThat(new JobProperties.Lifecycle(days, 1).archivalDelayDays()).isEqualTo(days);
    }
    for (int days : new int[] {2, 6, 0, -1}) {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> new JobProperties.Lifecycle(days, 200))
          .isInstanceOf(IllegalArgumentException.class);
    }
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> new JobProperties.Lifecycle(4, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // BR-JOB-29: los plazos de la programación son positivos y la zona existe.
  @Test
  void theSchedulingSettingsAreValidated() {
    assertThat(new JobProperties.Scheduling(1, 1, 1, "UTC").zone()).isEqualTo("UTC");
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new JobProperties.Scheduling(0, 24, 100, "UTC"))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new JobProperties.Scheduling(365, 0, 100, "UTC"))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new JobProperties.Scheduling(365, 24, 0, "UTC"))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new JobProperties.Scheduling(365, 24, 100, "Marte/Olimpo"))
        .isInstanceOf(java.time.DateTimeException.class);
  }

  private static final class AllowAll
      implements com.usac.jobseeker.job.application.support.CapabilityPort {

    @Override
    public boolean isRecruiter(com.usac.jobseeker.common.domain.model.AccountId accountId) {
      return true;
    }

    @Override
    public boolean isCandidate(com.usac.jobseeker.common.domain.model.AccountId accountId) {
      return true;
    }
  }
}
