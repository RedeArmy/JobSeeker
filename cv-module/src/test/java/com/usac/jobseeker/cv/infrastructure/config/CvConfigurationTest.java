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

    var employers =
        com.usac.jobseeker.cv.application.usecase.manageexperiences.EmployerDirectoryPort.NONE;
    assertThat(config.manageExperiencesUseCase(jdbc, change, employers)).isNotNull();
    assertThat(config.getCurrentEmployersUseCase(jdbc)).isNotNull();
    assertThat(config.relinkExperienceEmployersUseCase(jdbc, employers, (useCase, outcome) -> {}))
        .isNotNull();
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

  // BR-CVGEN-01 a 05: el generador de CV se arma con su renderizador y sus repositorios.
  @Test
  void theCvGeneratorUseCasesAreBuilt() {
    var fileProperties =
        new CvFileProperties(
            org.springframework.util.unit.DataSize.ofMegabytes(5),
            20,
            java.time.Duration.ofHours(24),
            500,
            10_000,
            500,
            org.springframework.util.unit.DataSize.ofMegabytes(2),
            512,
            40_000_000L,
            100);
    var renderer = config.cvPdfRenderer(fileProperties);
    var professional = config.jdbcProfessionalProfileRepository(jdbc);
    var collections = config.jdbcProfileCollectionsRepository(jdbc);
    var candidates = config.jdbcCandidateProfileRepository(jdbc);
    var candidateCollections = config.jdbcCandidateCollectionsRepository(jdbc);
    var templates = config.jdbcRecruiterTemplateRepository(jdbc);
    var flags = com.usac.jobseeker.common.application.features.FeatureFlagsPort.NONE;

    var generate =
        config.generateMyCvUseCase(
            account -> true,
            professional,
            collections,
            candidates,
            candidateCollections,
            renderer,
            flags,
            (useCase, outcome) -> {});
    assertThat(config.saveGeneratedCvUseCase(generate, command -> null)).isNotNull();
    assertThat(
            config.manageRecruiterTemplatesUseCase(
                templates,
                account -> true,
                content ->
                    new com.usac.jobseeker.common.application.storage.MalwareScanPort.ScanVerdict
                        .Clean(),
                config.imageIoPhotoProcessor(fileProperties),
                flags,
                (useCase, outcome) -> {},
                fileProperties,
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(
                    CvPostgres.dataSource())))
        .isNotNull();
    assertThat(config.listRecruiterTemplatesUseCase(templates, account -> true, flags)).isNotNull();
    assertThat(
            config.renderBrandedCvUseCase(
                account -> true,
                templates,
                professional,
                collections,
                candidates,
                candidateCollections,
                renderer,
                flags,
                (useCase, outcome) -> {}))
        .isNotNull();
  }

  // BR-ACCT-07 y 08: el perfil de reclutador se arma con su repositorio y el de la presentación.
  @Test
  void theRecruiterProfileUseCasesAreBuilt() {
    var recruiters = config.jdbcRecruiterProfileRepository(jdbc);
    var professional = config.jdbcProfessionalProfileRepository(jdbc);
    var collections = config.jdbcProfileCollectionsRepository(jdbc);

    assertThat(config.saveRecruiterProfileUseCase(recruiters, account -> true, (u, o) -> {}))
        .isNotNull();
    assertThat(config.getMyRecruiterProfileUseCase(recruiters, account -> true)).isNotNull();
    assertThat(
            config.getRecruiterPresentationUseCase(
                professional,
                collections,
                recruiters,
                account -> true,
                new com.usac.jobseeker.cv.application.usecase.getmyprofilephoto
                    .GetMyProfilePhotoUseCase() {
                  @Override
                  public java.util.Optional<
                          com.usac.jobseeker.cv.application.usecase.getmyprofilephoto
                              .ProfilePhotoView>
                      describe(
                          com.usac.jobseeker.cv.application.usecase.getmyprofilephoto
                                  .GetMyProfilePhotoQuery
                              query) {
                    return java.util.Optional.empty();
                  }

                  @Override
                  public java.util.Optional<
                          com.usac.jobseeker.cv.application.usecase.getmyprofilephoto
                              .ProfilePhotoContent>
                      read(
                          com.usac.jobseeker.cv.application.usecase.getmyprofilephoto
                                  .GetMyProfilePhotoQuery
                              query) {
                    return java.util.Optional.empty();
                  }
                }))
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
