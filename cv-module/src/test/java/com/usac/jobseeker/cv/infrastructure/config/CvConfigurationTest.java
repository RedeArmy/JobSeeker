package com.usac.jobseeker.cv.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AccountDeletionsPort;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcAvailabilityExclusionRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCandidateProfileRepository;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.unit.DataSize;

/** El cableado de los casos de uso de visibilidad se construye con sus puertos reales. */
class CvConfigurationTest {

  private final CvConfiguration config = new CvConfiguration();
  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());

  @Test
  void theVisibilityUseCasesAreBuiltFromTheirAdapters() {
    JdbcCandidateProfileRepository profiles = config.jdbcCandidateProfileRepository(jdbc);
    JdbcAvailabilityExclusionRepository exclusions =
        config.jdbcAvailabilityExclusionRepository(jdbc);
    CandidateChange change =
        config.candidateChange(
            profiles,
            config.jdbcCandidateCollectionsRepository(jdbc),
            account -> true,
            event -> {},
            (useCase, outcome) -> {});

    assertThat(config.changeDiscoverabilityUseCase(profiles, change)).isNotNull();
    assertThat(config.changeAvailabilityUseCase(profiles, change)).isNotNull();
    assertThat(
            config.manageAvailabilityExclusionsUseCase(
                exclusions, account -> true, change, (useCase, outcome) -> {}))
        .isNotNull();
    assertThat(config.getVisibleAvailabilityService(profiles, exclusions)).isNotNull();
  }

  // ADR-0019: la taxonomía se arma con los idiomas configurados y el re-enlace con su tamaño de
  // tanda.
  @Test
  void theTaxonomyUseCasesAreBuiltFromTheirAdapters() {
    var properties = new SkillTaxonomyProperties(List.of("es", "en"), 250);
    var repository = config.jdbcSkillTaxonomyRepository(jdbc);
    var resolve = config.resolveSkillsUseCase(repository, (useCase, outcome) -> {});
    var source = config.escoZipTaxonomySource(properties);

    assertThat(source.localSeed().concepts()).isNotEmpty();
    assertThat(config.importSkillTaxonomyUseCase(source, repository, event -> {}, (u, o) -> {}))
        .isNotNull();
    var relink = config.relinkCandidateSkillsUseCase(jdbc, resolve, (u, o) -> {});
    assertThat(config.skillTaxonomyRelinkConsumer(relink, properties).name())
        .isEqualTo("cv-relink-candidate-skills");
  }

  @Test
  void theExperienceUseCaseIsBuiltWithItsClock() {
    var change =
        config.profileChange(
            config.jdbcProfessionalProfileRepository(jdbc),
            config.jdbcProfileCollectionsRepository(jdbc),
            account -> true,
            event -> {},
            (useCase, outcome) -> {});

    assertThat(config.manageExperiencesUseCase(jdbc, change)).isNotNull();
  }

  @Test
  void theSnapshotUseCaseIsBuiltFromTheReadAdapters() {
    assertThat(
            config.getProfileSnapshotService(
                account -> true,
                config.jdbcProfessionalProfileRepository(jdbc),
                config.jdbcProfileCollectionsRepository(jdbc),
                config.jdbcCandidateProfileRepository(jdbc),
                config.jdbcCandidateCollectionsRepository(jdbc),
                config.jdbcProfileModerationRepository(jdbc),
                (useCase, outcome) -> {}))
        .isNotNull();
  }

  // TD-087: retirar un perfil denunciado se arma con su repositorio y publica por la bandeja.
  @Test
  void theModerationUseCaseAndItsConsumerAreBuilt() {
    var hide =
        config.hideReportedProfileUseCase(
            config.jdbcProfileModerationRepository(jdbc), event -> {}, (useCase, outcome) -> {});

    assertThat(config.reportedProfileConsumer(hide).name()).isEqualTo("cv-hide-reported-profile");
    assertThat(
            config.restoreReportedProfileUseCase(
                account -> false,
                config.jdbcProfileModerationRepository(jdbc),
                event -> {},
                entry -> {},
                (useCase, outcome) -> {}))
        .isNotNull();
  }

  @Test
  void theAnonymizationUseCaseIsBuiltFromItsAdapter() {
    assertThat(
            config.anonymizeProfileDataUseCase(
                config.jdbcAnonymizationRepository(jdbc), event -> {}, (useCase, outcome) -> {}))
        .isNotNull();
  }

  // El lote de anonimización toma su tamaño de la configuración y una transacción por cuenta.
  @Test
  void theAnonymizationBatchIsBuiltFromItsStepAndBatchSize() {
    List<Integer> limits = new ArrayList<>();
    AccountDeletionsPort accounts =
        new AccountDeletionsPort() {
          @Override
          public List<AccountId> expired(int limit) {
            limits.add(limit);
            return List.of();
          }

          @Override
          public boolean complete(AccountId account) {
            return false;
          }
        };
    var properties =
        new CvFileProperties(
            DataSize.ofMegabytes(5),
            20,
            Duration.ofHours(24),
            500,
            10_000,
            500,
            DataSize.ofMegabytes(2),
            512,
            40_000_000,
            7);
    var step = config.anonymizeExpiredAccount(accounts, command -> null);
    var batch =
        config.anonymizeExpiredAccountDeletionsUseCase(
            accounts, step, (useCase, outcome) -> {}, properties);

    assertThat(batch.execute().found()).isZero();
    assertThat(limits).containsExactly(7);
    assertThat(config.accountAnonymizationJob(batch)).isNotNull();
  }

  // Los tres casos de uso de la foto comparten su adaptador y los límites de la configuración.
  @Test
  void thePhotoUseCasesAreBuiltFromTheirAdaptersAndLimits() {
    var properties =
        new CvFileProperties(
            DataSize.ofMegabytes(5),
            20,
            Duration.ofHours(24),
            500,
            10_000,
            500,
            DataSize.ofMegabytes(2),
            512,
            40_000_000,
            100);
    var photos = config.jdbcProfilePhotoRepository(jdbc);
    ObjectStoragePort storage =
        (ObjectStoragePort)
            java.lang.reflect.Proxy.newProxyInstance(
                ObjectStoragePort.class.getClassLoader(),
                new Class<?>[] {ObjectStoragePort.class},
                (proxy, method, args) -> {
                  throw new UnsupportedOperationException(method.getName());
                });
    MalwareScanPort scanner = content -> new MalwareScanPort.ScanVerdict.Clean();

    assertThat(
            config.uploadProfilePhotoUseCase(
                config.profilePhotoSources(
                    photos,
                    storage,
                    scanner,
                    config.imageIoPhotoProcessor(properties),
                    new org.springframework.jdbc.datasource.DataSourceTransactionManager(
                        CvPostgres.dataSource())),
                properties,
                event -> {},
                (useCase, outcome) -> {}))
        .isNotNull();
    assertThat(config.removeProfilePhotoUseCase(photos, event -> {}, (useCase, outcome) -> {}))
        .isNotNull();
    assertThat(config.getMyProfilePhotoUseCase(photos, storage, (useCase, outcome) -> {}))
        .isNotNull();
  }
}
