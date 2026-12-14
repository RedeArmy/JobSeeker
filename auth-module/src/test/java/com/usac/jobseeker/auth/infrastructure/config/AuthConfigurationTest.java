package com.usac.jobseeker.auth.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountCommand;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountResult;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorQuery;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcIdentityStateRepository;
import com.usac.jobseeker.common.application.account.AccountChangeObserver;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.Capability;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * La raíz de composición del módulo, sin Spring: se ensamblan los casos de uso con la misma
 * configuración y se recorre un login de punta a punta contra la tabla real. Comprueba el cableado
 * (que ambos casos de uso hablen con el mismo almacén) sin arrancar la aplicación.
 */
class AuthConfigurationTest {

  private final AuthConfiguration configuration = new AuthConfiguration();
  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcAccountRepository repository =
      configuration.jdbcAccountRepository(jdbc, providerOf(null));
  private final ProvisionAccountUseCase provision =
      configuration.provisionAccountUseCase(repository);
  private final ResolveActorUseCase resolve = configuration.resolveActorUseCase(repository);

  /** El proveedor que Spring inyectaría: con un observador registrado o sin ninguno. */
  // Sin proveedor de correo: `app` lo aporta y aquí no hay ninguno.
  private static ObjectProvider<com.usac.jobseeker.common.application.mail.EmailSenderPort>
      noMail() {
    return new StaticListableBeanFactory()
        .getBeanProvider(com.usac.jobseeker.common.application.mail.EmailSenderPort.class);
  }

  private static ObjectProvider<AccountChangeObserver> providerOf(AccountChangeObserver observer) {
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    if (observer != null) {
      beans.addBean("observer", observer);
    }
    return beans.getBeanProvider(AccountChangeObserver.class);
  }

  @Test
  void theAssembledUseCasesShareTheSameStoreFromFirstLoginToResolution() {
    AccountId id = new AccountId(UUID.randomUUID());

    ProvisionAccountResult firstLogin = provision.execute(new ProvisionAccountCommand(id));
    ActorResolution resolution = resolve.execute(new ResolveActorQuery(id));

    assertThat(firstLogin.created()).isTrue();
    assertThat(resolution)
        .isInstanceOfSatisfying(
            ActorResolution.Resolved.class,
            resolved -> {
              assertThat(resolved.actor().id()).isEqualTo(id);
              assertThat(resolved.actor().capabilities()).containsExactly(Capability.CANDIDATE);
            });
  }

  @Test
  void theAbuseReportUseCasesAreBuiltFromTheirAdapters() {
    var reports =
        new com.usac.jobseeker.auth.infrastructure.adapter.out.persistence
            .JdbcAbuseReportRepository(
            org.springframework.jdbc.core.simple.JdbcClient.create(
                com.usac.jobseeker.auth.infrastructure.AuthPostgres.dataSource()));

    assertThat(configuration.reportAbuseUseCase(reports, (u, o) -> {})).isNotNull();
    assertThat(configuration.listAbuseReportsUseCase(a -> false, reports, e -> {}, (u, o) -> {}))
        .isNotNull();
    assertThat(
            configuration.resolveAbuseReportUseCase(
                a -> false, reports, e -> {}, en -> {}, (u, o) -> {}))
        .isNotNull();
    assertThat(
            configuration.jdbcAbuseReportRepository(
                org.springframework.jdbc.core.simple.JdbcClient.create(
                    com.usac.jobseeker.auth.infrastructure.AuthPostgres.dataSource())))
        .isNotNull();
  }

  @Test
  void anAccountThatWasNeverProvisionedResolvesAsNotProvisioned() {
    AccountId unknown = new AccountId(UUID.randomUUID());

    assertThat(resolve.execute(new ResolveActorQuery(unknown)))
        .isEqualTo(new ActorResolution.Rejected(ActorResolution.Reason.NOT_PROVISIONED));
  }

  // El aviso que invalida la memoria por petición: lo da el adaptador que escribe, no cada caso de
  // uso.
  @Test
  void theWiredObserverIsToldWhenAnAccountIsProvisionedOrItsIdentityChanges() {
    List<AccountId> told = new ArrayList<>();
    AccountId id = new AccountId(UUID.randomUUID());
    JdbcAccountRepository observed =
        configuration.jdbcAccountRepository(jdbc, providerOf(told::add));
    JdbcIdentityStateRepository identity =
        configuration.jdbcIdentityStateRepository(jdbc, providerOf(told::add));

    configuration.provisionAccountUseCase(observed).execute(new ProvisionAccountCommand(id));
    configuration.provisionAccountUseCase(observed).execute(new ProvisionAccountCommand(id));
    identity.applyIdentityEvent(id, IdentityStatus.SUSPENDED, Instant.now(), UUID.randomUUID());

    // La segunda aprovisión no escribe nada y no avisa; las dos escrituras reales, sí.
    assertThat(told).containsExactly(id, id);
  }

  @Test
  void withoutAnObserverTheAdaptersStillWork() {
    AccountId id = new AccountId(UUID.randomUUID());

    assertThat(configuration.jdbcIdentityStateRepository(jdbc, providerOf(null)).accountExists(id))
        .isFalse();
  }

  // El ciclo de eliminación queda montado de punta a punta sobre la misma tabla (BR-DATA-04 a 06).
  @Test
  void theDeletionLifecycleIsAssembledOnTheSameStore() {
    var deletions = configuration.jdbcAccountDeletionRepository(jdbc, providerOf(null));
    var properties =
        new AuthProperties(
            new AuthProperties.AccountDeletion(30, 200),
            new AuthProperties.Legal(
                new AuthProperties.Document(null, null), new AuthProperties.Document(" ", null)),
            new AuthProperties.Notifications(
                null,
                null,
                true,
                false,
                java.time.Duration.ofHours(1),
                java.time.Duration.ofDays(90),
                1000,
                50),
            new AuthProperties.Verification(
                java.util.List.of("gmail.com"), 5, java.time.Duration.ofHours(24), 5, 100));
    var metrics =
        (com.usac.jobseeker.common.application.observability.UseCaseMetricsPort)
            (useCase, outcome) -> {};
    AccountId id = new AccountId(UUID.randomUUID());
    provision.execute(new ProvisionAccountCommand(id));
    var companies = configuration.jdbcCompanyRepository(jdbc, event -> {});
    var announce =
        configuration.deletionEvents(
            configuration.backupLinks(companies), event -> {}, entry -> {});

    var scheduled =
        configuration
            .requestAccountDeletionUseCase(deletions, properties, announce, metrics)
            .execute(
                new com.usac.jobseeker.auth.application.usecase.requestaccountdeletion
                    .RequestAccountDeletionCommand(id));
    boolean cancelled =
        configuration
            .cancelAccountDeletionUseCase(deletions, announce, metrics)
            .execute(
                new com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion
                    .CancelAccountDeletionCommand(id));

    assertThat(scheduled.scheduledAnonymizationAt()).isAfter(scheduled.requestedAt());
    assertThat(cancelled).isTrue();
    assertThat(configuration.listExpiredAccountDeletionsUseCase(deletions)).isNotNull();
    assertThat(
            configuration.completeAccountDeletionUseCase(
                deletions, event -> {}, metrics, entry -> {}))
        .isNotNull();
    var erase =
        configuration.eraseClavarisIdentityUseCase(
            deletions,
            account ->
                com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity
                    .IdentityErasurePort.Outcome.ERASED,
            metrics,
            entry -> {});
    assertThat(configuration.accountAnonymizedConsumer(erase)).isNotNull();
    var retry =
        configuration.retryPendingIdentityErasuresUseCase(deletions, erase, properties, metrics);
    assertThat(configuration.identityErasureRetryJob(retry)).isNotNull();
    assertThat(configuration.identityErasureMetrics(deletions)).isNotNull();
    var purge =
        configuration.purgeNotificationDeliveriesUseCase(
            configuration.jdbcNotificationRepository(jdbc), properties, metrics);
    assertThat(configuration.notificationDeliveriesRetentionJob(purge)).isNotNull();
    new com.usac.jobseeker.auth.infrastructure.adapter.in.job.IdentityErasureRetryJob(() -> null)
        .run();
  }

  // TD-052: sin versión no se exige nada; con versión hace falta saber dónde leerla.
  @Test
  void theLegalPolicyRequiresOnlyDocumentsWithAVersionAndAPlaceToReadThem() {
    var none =
        AuthConfiguration.legalPolicyOf(
            new AuthProperties.Legal(
                new AuthProperties.Document(null, null), new AuthProperties.Document("", "")));
    var terms =
        AuthConfiguration.legalPolicyOf(
            new AuthProperties.Legal(
                new AuthProperties.Document(" 2026-12-01 ", "https://legal.example/terminos"),
                new AuthProperties.Document(null, null)));
    var missingUrl =
        new AuthProperties.Legal(
            new AuthProperties.Document(null, null), new AuthProperties.Document("v1", " "));

    assertThat(none.enabled()).isFalse();
    assertThat(terms.required())
        .singleElement()
        .satisfies(
            d -> {
              assertThat(d.kind())
                  .isEqualTo(com.usac.jobseeker.auth.domain.model.LegalDocument.Kind.TERMS);
              assertThat(d.version()).isEqualTo("2026-12-01");
            });
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> AuthConfiguration.legalPolicyOf(missingUrl))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("PRIVACY");
    var acceptances = configuration.jdbcLegalAcceptanceRepository(jdbc);
    assertThat(configuration.checkLegalAcceptanceUseCase(acceptances, terms)).isNotNull();
    assertThat(
            configuration.acceptLegalDocumentsUseCase(acceptances, terms, (useCase, outcome) -> {}))
        .isNotNull();
    assertThat(
            configuration
                .legalPolicy(
                    new AuthProperties(
                        new AuthProperties.AccountDeletion(30, 200),
                        new AuthProperties.Legal(
                            new AuthProperties.Document(null, null),
                            new AuthProperties.Document(null, null)),
                        new AuthProperties.Notifications(
                            null,
                            null,
                            true,
                            false,
                            java.time.Duration.ofHours(1),
                            java.time.Duration.ofDays(90),
                            1000,
                            50),
                        new AuthProperties.Verification(
                            java.util.List.of("gmail.com"),
                            5,
                            java.time.Duration.ofHours(24),
                            5,
                            100)))
                .enabled())
        .isFalse();
  }

  // ADR-0024: las piezas de empresa y respaldo se montan sobre el mismo repositorio.
  @Test
  void theCompanyAndBackupUseCasesAreAssembled() {
    var companies = configuration.jdbcCompanyRepository(jdbc, event -> {});
    var recruiters = configuration.jdbcRecruiterVerificationRepository(jdbc, providerOf(null));
    com.usac.jobseeker.common.application.observability.UseCaseMetricsPort metrics =
        (useCase, outcome) -> {};
    var eligibility = configuration.backupEligibility(companies, recruiters);
    var links = configuration.backupLinks(companies);
    var bases = configuration.jdbcVerificationBasisRepository(jdbc);
    var change = configuration.changeRecruiterVerificationUseCase(recruiters, bases, metrics);
    var departure = configuration.companyDeparture(companies, links, event -> {}, bases, change);

    assertThat(
            java.util.List.of(
                configuration.requestCompanyMembershipUseCase(companies, recruiters, metrics),
                configuration.reviewCompanyMembershipUseCase(
                    account -> false, companies, departure, event -> {}, entry -> {}, metrics),
                configuration.listPendingMembershipsUseCase(account -> false, companies),
                configuration.leaveCompanyUseCase(departure, metrics),
                configuration.getMyCompanyUseCase(companies, recruiters, eligibility),
                configuration.configureBackupUseCase(companies, eligibility, recruiters, metrics),
                configuration.removeBackupUseCase(companies, metrics),
                configuration.acceptBackupUseCase(companies, eligibility, metrics),
                configuration.getSuccessionPlanUseCase(companies, eligibility),
                configuration.listMyNoticesUseCase(companies),
                configuration.notifyAccountUseCase(
                    companies,
                    new AuthProperties(
                        new AuthProperties.AccountDeletion(30, 200),
                        new AuthProperties.Legal(
                            new AuthProperties.Document(null, null),
                            new AuthProperties.Document(null, null)),
                        new AuthProperties.Notifications(
                            null,
                            null,
                            true,
                            false,
                            java.time.Duration.ofHours(1),
                            java.time.Duration.ofDays(90),
                            1000,
                            50),
                        new AuthProperties.Verification(
                            java.util.List.of("gmail.com"),
                            5,
                            java.time.Duration.ofHours(24),
                            5,
                            100)))))
        .doesNotContainNull();
  }

  // ADR-0029 enmienda 1: las vías nuevas de verificación se arman con sus repositorios reales.
  @Test
  void theRecruiterVerificationUseCasesAreAssembled() {
    com.usac.jobseeker.common.application.observability.UseCaseMetricsPort metrics =
        (useCase, outcome) -> {};
    var flags = com.usac.jobseeker.common.application.features.FeatureFlagsPort.NONE;
    var properties =
        new AuthProperties(
            new AuthProperties.AccountDeletion(30, 200),
            new AuthProperties.Legal(
                new AuthProperties.Document(null, null), new AuthProperties.Document(null, null)),
            new AuthProperties.Notifications(
                "https://jobseeker.example",
                "clave-de-prueba",
                true,
                false,
                java.time.Duration.ofHours(1),
                java.time.Duration.ofDays(90),
                1000,
                50),
            new AuthProperties.Verification(
                java.util.List.of("gmail.com"), 5, java.time.Duration.ofHours(24), 5, 100));
    var recruiters = configuration.jdbcRecruiterVerificationRepository(jdbc, providerOf(null));
    var companies = configuration.jdbcCompanyRepository(jdbc, event -> {});
    var bases = configuration.jdbcVerificationBasisRepository(jdbc);
    var change = configuration.changeRecruiterVerificationUseCase(recruiters, bases, metrics);
    var challenges = configuration.jdbcRecruiterEmailChallengeRepository(jdbc);
    var domains = configuration.jdbcCompanyEmailDomainRepository(jdbc);
    var endorsements = configuration.jdbcRecruiterEndorsementRepository(jdbc);
    var tokens = configuration.recruiterEmailTokenPort(properties);
    var composer = configuration.recruiterEmailComposer(properties);

    assertThat(composer.ready()).isTrue();
    assertThat(
            configuration.manageCompanyEmailDomainsUseCase(
                account -> false, domains, flags, entry -> {}, metrics, properties))
        .isNotNull();
    assertThat(
            configuration.requestRecruiterEmailVerificationUseCase(
                flags,
                recruiters,
                companies,
                domains,
                challenges,
                event -> {},
                noMail(),
                metrics,
                properties))
        .isNotNull();
    var send =
        configuration.sendRecruiterEmailChallengeUseCase(
            challenges, tokens, composer, noMail(), metrics);
    assertThat(configuration.sendRecruiterEmailChallengeConsumer(send)).isNotNull();
    assertThat(
            configuration.confirmRecruiterEmailVerificationUseCase(
                flags, tokens, challenges, companies, recruiters, change, entry -> {}, metrics))
        .isNotNull();
    assertThat(
            configuration.endorseRecruiterUseCase(
                flags,
                recruiters,
                bases,
                companies,
                endorsements,
                change,
                entry -> {},
                metrics,
                properties))
        .isNotNull();
    assertThat(
            configuration.verifyIndependentRecruiterUseCase(
                account -> false, flags, recruiters, companies, change, entry -> {}, metrics))
        .isNotNull();
    assertThat(
            configuration.getRecruiterVerificationStatusUseCase(
                flags, recruiters, bases, companies, domains, endorsements, properties))
        .isNotNull();
    var expire =
        configuration.expireRecruiterEmailChallengesUseCase(challenges, metrics, properties);
    assertThat(configuration.expireRecruiterEmailChallengesJob(expire)).isNotNull();
    assertThat(configuration.getRecruiterBadgeUseCase(bases)).isNotNull();
  }
}
