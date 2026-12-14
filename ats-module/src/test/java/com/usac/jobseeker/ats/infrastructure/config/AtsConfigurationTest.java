package com.usac.jobseeker.ats.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** El cableado de los estados internos del reclutador se arma con sus puertos reales. */
class AtsConfigurationTest {

  private final AtsConfiguration config = new AtsConfiguration();
  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId accountId) {
          return false;
        }

        @Override
        public boolean isRecruiter(AccountId accountId) {
          return true;
        }
      };

  @Test
  void theStageMessageUseCasesAreBuiltFromTheirAdapters() {
    var messages = config.jdbcStageMessageRepository(jdbc);
    var applications = config.jdbcApplicationRepository(jdbc);

    assertThat(
            config.manageStageMessagesUseCase(
                capabilities, (owner, job) -> Optional.empty(), messages, (u, o) -> {}))
        .isNotNull();
    assertThat(
            config.listStageMessagesUseCase(
                capabilities, (owner, job) -> Optional.empty(), messages))
        .isNotNull();
    assertThat(config.getStageMessageUseCase(applications, messages)).isNotNull();
  }

  // BR-CVGEN-04: el CV de marca se arma con la autorización del pipeline y el puerto de `cv`.
  @Test
  void theBrandedCvUseCasesAreBuilt() {
    var applications = config.jdbcApplicationRepository(jdbc);
    var anyone =
        new com.usac.jobseeker.ats.application.support.ActorCapabilityPort() {
          @Override
          public boolean isCandidate(com.usac.jobseeker.common.domain.model.AccountId account) {
            return false;
          }

          @Override
          public boolean isRecruiter(com.usac.jobseeker.common.domain.model.AccountId account) {
            return true;
          }
        };
    var cvs =
        new com.usac.jobseeker.ats.application.support.BrandedCvPort() {
          @Override
          public Rendered render(
              com.usac.jobseeker.common.domain.model.AccountId recruiter,
              java.util.UUID template,
              com.usac.jobseeker.common.domain.model.AccountId candidate,
              boolean contact) {
            throw new UnsupportedOperationException();
          }

          @Override
          public java.util.List<Template> templatesOf(
              com.usac.jobseeker.common.domain.model.AccountId recruiter) {
            return java.util.List.of();
          }
        };

    assertThat(
            config.generateBrandedCvUseCase(
                anyone,
                (owner, job) -> java.util.Optional.empty(),
                applications,
                cvs,
                (useCase, outcome) -> {},
                entry -> {}))
        .isNotNull();
    assertThat(
            config.listBrandedCvTemplatesUseCase(
                anyone, (owner, job) -> java.util.Optional.empty(), applications, cvs))
        .isNotNull();
  }

  @Test
  void theErasureConsumerGathersEveryErasure() {
    assertThat(config.followUpAnswersErasureConsumer(a -> {}, a -> {}, a -> {}, a -> {}, a -> {}))
        .isNotNull();
  }

  @Test
  void theBulkUseCaseIsBuiltFromTheSingleMoves() {
    var applications = config.jdbcApplicationRepository(jdbc);

    assertThat(
            config.bulkChangeApplicationsUseCase(
                capabilities,
                (owner, job) -> Optional.empty(),
                applications,
                com.usac.jobseeker.common.application.features.FeatureFlagsPort.NONE,
                command -> null,
                command -> null,
                (u, o) -> {}))
        .isNotNull();
  }

  @Test
  void theNoteUseCasesAreBuiltFromTheirAdapters() {
    var notes = config.jdbcApplicationNotesRepository(jdbc);
    var applications = config.jdbcApplicationRepository(jdbc);

    assertThat(
            config.manageApplicationNotesUseCase(
                capabilities,
                (owner, job) -> Optional.empty(),
                applications,
                notes,
                (u, o) -> {},
                entry -> {}))
        .isNotNull();
    assertThat(
            config.listApplicationNotesUseCase(
                capabilities, (owner, job) -> Optional.empty(), applications, notes, entry -> {}))
        .isNotNull();
    assertThat(config.eraseApplicationNotesUseCase(notes, (u, o) -> {})).isNotNull();
  }

  @Test
  void theSubstageUseCasesAreBuiltFromTheirAdapters() {
    var substages = config.jdbcSubstageRepository(jdbc);
    var applications = config.jdbcApplicationRepository(jdbc);
    var moves =
        new RecruiterMoves(
            capabilities,
            (owner, job) -> Optional.empty(),
            applications,
            new RecruiterMoves.Records(event -> {}, entry -> {}),
            (useCase, outcome) -> {},
            UUID::randomUUID,
            Clock.systemUTC());
    ApplicationSnapshotPort snapshots =
        new ApplicationSnapshotPort() {
          @Override
          public void snapshotOnSubmit(AccountId account, UUID job, ApplicationId id) {
            // Esta prueba solo arma el cableado: no hay foto que guardar.
          }

          @Override
          public void snapshotOnStageChange(AccountId account, UUID job, ApplicationId id) {
            // Esta prueba solo arma el cableado: no hay foto que guardar.
          }
        };

    assertThat(config.changeApplicationStageUseCase(moves, snapshots, substages)).isNotNull();
    assertThat(
            config.manageSubstagesUseCase(
                capabilities, (owner, job) -> Optional.empty(), substages, (u, o) -> {}))
        .isNotNull();
    assertThat(
            config.listSubstagesUseCase(
                capabilities, (owner, job) -> Optional.empty(), substages, applications))
        .isNotNull();
  }
}
