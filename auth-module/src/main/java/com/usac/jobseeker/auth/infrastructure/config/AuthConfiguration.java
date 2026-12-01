package com.usac.jobseeker.auth.infrastructure.config;

import com.usac.jobseeker.auth.application.support.AccountDeletionPolicy;
import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.BackupLinks;
import com.usac.jobseeker.auth.application.support.CompanyDeparture;
import com.usac.jobseeker.auth.application.support.DeletionEvents;
import com.usac.jobseeker.auth.application.support.LegalPolicy;
import com.usac.jobseeker.auth.application.usecase.acceptbackup.AcceptBackupService;
import com.usac.jobseeker.auth.application.usecase.acceptbackup.AcceptBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsService;
import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsUseCase;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationService;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceService;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceUseCase;
import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.configurebackup.ConfigureBackupService;
import com.usac.jobseeker.auth.application.usecase.configurebackup.ConfigureBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityService;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityService;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataService;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataUseCase;
import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.auth.application.usecase.getmyaccount.GetMyAccountService;
import com.usac.jobseeker.auth.application.usecase.getmyaccount.GetMyAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyService;
import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.GetRecruiterVerificationService;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.GetRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanService;
import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanUseCase;
import com.usac.jobseeker.auth.application.usecase.handleclavariswebhook.HandleClavarisWebhookService;
import com.usac.jobseeker.auth.application.usecase.handleclavariswebhook.HandleClavarisWebhookUseCase;
import com.usac.jobseeker.auth.application.usecase.leavecompany.LeaveCompanyService;
import com.usac.jobseeker.auth.application.usecase.leavecompany.LeaveCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsService;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsUseCase;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesService;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesUseCase;
import com.usac.jobseeker.auth.application.usecase.listpendingmemberships.ListPendingMembershipsService;
import com.usac.jobseeker.auth.application.usecase.listpendingmemberships.ListPendingMembershipsUseCase;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersService;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersUseCase;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountService;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountService;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.removebackup.RemoveBackupService;
import com.usac.jobseeker.auth.application.usecase.removebackup.RemoveBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipService;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorService;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorsService;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorsUseCase;
import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresService;
import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresUseCase;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipService;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipUseCase;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterService;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterUseCase;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.AccountAnonymizedConsumer;
import com.usac.jobseeker.auth.infrastructure.adapter.in.job.IdentityErasureRetryJob;
import com.usac.jobseeker.auth.infrastructure.adapter.out.metrics.IdentityErasureMetrics;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountDeletionRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAuthPersonalData;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcCompanyRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcIdentityStateRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcLegalAcceptanceRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcRecruiterVerificationRepository;
import com.usac.jobseeker.common.application.account.AccountChangeObserver;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.idempotency.ProcessedEventsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Cablea los casos de uso de `auth` como beans: `application` no lleva estereotipos (ADR-0015). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties.class)
class AuthConfiguration {

  @Bean
  JdbcAccountRepository jdbcAccountRepository(
      JdbcClient jdbc, ObjectProvider<AccountChangeObserver> observer) {
    // Sin nadie que escuche (otro módulo que use `auth` solo, o una prueba) no hay nada que avisar.
    return new JdbcAccountRepository(
        jdbc, observer.getIfAvailable(() -> AccountChangeObserver.NONE));
  }

  @Bean
  ProvisionAccountUseCase provisionAccountUseCase(JdbcAccountRepository repository) {
    return new ProvisionAccountService(repository);
  }

  @Bean
  JdbcIdentityStateRepository jdbcIdentityStateRepository(
      JdbcClient jdbc, ObjectProvider<AccountChangeObserver> observer) {
    return new JdbcIdentityStateRepository(
        jdbc, observer.getIfAvailable(() -> AccountChangeObserver.NONE));
  }

  // El registro de eventos procesados y la bandeja los aporta `app` (ADR-0016): este módulo solo
  // conoce sus puertos.
  @Bean
  HandleClavarisWebhookUseCase handleClavarisWebhookUseCase(
      ProcessedEventsPort processedEvents,
      JdbcIdentityStateRepository identity,
      DomainEventPublisherPort publisher) {
    return new HandleClavarisWebhookService(processedEvents, identity, publisher);
  }

  @Bean
  GetMyAccountUseCase getMyAccountUseCase(
      JdbcAccountRepository repository, UseCaseMetricsPort metrics) {
    return new GetMyAccountService(repository, metrics);
  }

  @Bean
  ResolveActorUseCase resolveActorUseCase(JdbcAccountRepository repository) {
    return new ResolveActorService(repository);
  }

  // La resolución por lotes (TD-039) no pasa por el decorador por petición: lee varias cuentas y no
  // hay nada que reutilizar entre peticiones.
  @Bean
  ResolveActorsUseCase resolveActorsUseCase(JdbcAccountRepository repository) {
    return new ResolveActorsService(repository);
  }

  @Bean
  JdbcRecruiterVerificationRepository jdbcRecruiterVerificationRepository(
      JdbcClient jdbc, ObjectProvider<AccountChangeObserver> observer) {
    return new JdbcRecruiterVerificationRepository(
        jdbc, observer.getIfAvailable(() -> AccountChangeObserver.NONE));
  }

  @Bean
  GetRecruiterVerificationUseCase getRecruiterVerificationUseCase(
      JdbcRecruiterVerificationRepository repository, UseCaseMetricsPort metrics) {
    return new GetRecruiterVerificationService(repository, metrics);
  }

  @Bean
  ChangeRecruiterVerificationUseCase changeRecruiterVerificationUseCase(
      JdbcRecruiterVerificationRepository repository, UseCaseMetricsPort metrics) {
    return new ChangeRecruiterVerificationService(repository, metrics);
  }

  // ---- ciclo de eliminación de la cuenta (tdd/account-lifecycle.md) ----

  @Bean
  JdbcAccountDeletionRepository jdbcAccountDeletionRepository(
      JdbcClient jdbc, ObjectProvider<AccountChangeObserver> observer) {
    return new JdbcAccountDeletionRepository(
        jdbc, observer.getIfAvailable(() -> AccountChangeObserver.NONE));
  }

  @Bean
  RequestAccountDeletionUseCase requestAccountDeletionUseCase(
      JdbcAccountDeletionRepository accounts,
      AuthProperties properties,
      DeletionEvents events,
      UseCaseMetricsPort metrics) {
    return new RequestAccountDeletionService(
        accounts,
        new AccountDeletionPolicy(properties.accountDeletion().gracePeriodDays()),
        metrics,
        Clock.systemUTC(),
        events);
  }

  @Bean
  CancelAccountDeletionUseCase cancelAccountDeletionUseCase(
      JdbcAccountDeletionRepository accounts, DeletionEvents events, UseCaseMetricsPort metrics) {
    return new CancelAccountDeletionService(accounts, metrics, Clock.systemUTC(), events);
  }

  @Bean
  ListExpiredAccountDeletionsUseCase listExpiredAccountDeletionsUseCase(
      JdbcAccountDeletionRepository accounts) {
    return new ListExpiredAccountDeletionsService(accounts, Clock.systemUTC());
  }

  @Bean
  CompleteAccountDeletionUseCase completeAccountDeletionUseCase(
      JdbcAccountDeletionRepository accounts,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new CompleteAccountDeletionService(
        accounts, events, metrics, Clock.systemUTC(), UUID::randomUUID, audit);
  }

  // La credencial de Clavaris la custodia `app`, que aporta el puerto (ADR-0013).
  @Bean
  EraseClavarisIdentityUseCase eraseClavarisIdentityUseCase(
      JdbcAccountDeletionRepository accounts,
      IdentityErasurePort clavaris,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new EraseClavarisIdentityService(accounts, clavaris, metrics, Clock.systemUTC(), audit);
  }

  @Bean
  RetryPendingIdentityErasuresUseCase retryPendingIdentityErasuresUseCase(
      JdbcAccountDeletionRepository accounts,
      EraseClavarisIdentityUseCase erase,
      AuthProperties properties,
      UseCaseMetricsPort metrics) {
    return new RetryPendingIdentityErasuresService(
        accounts, erase, metrics, properties.accountDeletion().erasureRetryBatchSize());
  }

  @Bean
  IdentityErasureRetryJob identityErasureRetryJob(RetryPendingIdentityErasuresUseCase retry) {
    return new IdentityErasureRetryJob(retry);
  }

  // Spring Boot enlaza al registro de métricas cualquier `MeterBinder`.
  @Bean
  IdentityErasureMetrics identityErasureMetrics(JdbcAccountDeletionRepository accounts) {
    return new IdentityErasureMetrics(accounts, Clock.systemUTC());
  }

  @Bean
  AccountAnonymizedConsumer accountAnonymizedConsumer(EraseClavarisIdentityUseCase erase) {
    return new AccountAnonymizedConsumer(erase);
  }

  // ---- aceptación de los documentos legales (TD-052) ----

  @Bean
  LegalPolicy legalPolicy(AuthProperties properties) {
    return legalPolicyOf(properties.legal());
  }

  // Solo se exige un documento con versión; una versión sin dónde leerla es un error de
  // configuración y no arranca, en vez de pedir aceptar algo que nadie puede leer.
  static LegalPolicy legalPolicyOf(AuthProperties.Legal legal) {
    List<LegalDocument> required = new ArrayList<>();
    add(required, LegalDocument.Kind.TERMS, legal.terms());
    add(required, LegalDocument.Kind.PRIVACY, legal.privacy());
    return new LegalPolicy(required);
  }

  private static void add(
      List<LegalDocument> required, LegalDocument.Kind kind, AuthProperties.Document document) {
    if (document == null || !document.required()) {
      return;
    }
    if (document.url() == null || document.url().isBlank()) {
      throw new IllegalStateException(
          "jobseeker.auth.legal: " + kind + " tiene versión pero no la URL donde leerla");
    }
    required.add(new LegalDocument(kind, document.version().strip(), document.url().strip()));
  }

  @Bean
  JdbcLegalAcceptanceRepository jdbcLegalAcceptanceRepository(JdbcClient jdbc) {
    return new JdbcLegalAcceptanceRepository(jdbc);
  }

  @Bean
  CheckLegalAcceptanceUseCase checkLegalAcceptanceUseCase(
      JdbcLegalAcceptanceRepository acceptances, LegalPolicy policy) {
    return new CheckLegalAcceptanceService(acceptances, policy);
  }

  @Bean
  AcceptLegalDocumentsUseCase acceptLegalDocumentsUseCase(
      JdbcLegalAcceptanceRepository acceptances, LegalPolicy policy, UseCaseMetricsPort metrics) {
    return new AcceptLegalDocumentsService(acceptances, policy, metrics, Clock.systemUTC());
  }

  // ---- empresa y reclutador de respaldo (ADR-0024, tdd/company-backup.md) ----

  @Bean
  JdbcCompanyRepository jdbcCompanyRepository(JdbcClient jdbc) {
    return new JdbcCompanyRepository(jdbc);
  }

  @Bean
  BackupEligibility backupEligibility(
      JdbcCompanyRepository companies, JdbcRecruiterVerificationRepository recruiters) {
    return new BackupEligibility(companies, recruiters);
  }

  @Bean
  BackupLinks backupLinks(JdbcCompanyRepository companies) {
    return new BackupLinks(companies, companies);
  }

  @Bean
  CompanyDeparture companyDeparture(
      JdbcCompanyRepository companies, BackupLinks links, DomainEventPublisherPort events) {
    return new CompanyDeparture(companies, links, events, UUID::randomUUID);
  }

  @Bean
  DeletionEvents deletionEvents(
      BackupLinks links, DomainEventPublisherPort events, AuditPort audit) {
    return new DeletionEvents(links, events, UUID::randomUUID, audit);
  }

  @Bean
  RequestCompanyMembershipUseCase requestCompanyMembershipUseCase(
      JdbcCompanyRepository companies,
      JdbcRecruiterVerificationRepository recruiters,
      UseCaseMetricsPort metrics) {
    return new RequestCompanyMembershipService(companies, recruiters, metrics, Clock.systemUTC());
  }

  @Bean
  ReviewCompanyMembershipUseCase reviewCompanyMembershipUseCase(
      OperatorPolicyPort operators,
      JdbcCompanyRepository companies,
      CompanyDeparture departure,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ReviewCompanyMembershipService(
        operators,
        new ReviewCompanyMembershipService.Stores(companies, companies, departure),
        audit,
        metrics,
        Clock.systemUTC());
  }

  @Bean
  ListPendingMembershipsUseCase listPendingMembershipsUseCase(
      OperatorPolicyPort operators, JdbcCompanyRepository companies) {
    return new ListPendingMembershipsService(operators, companies);
  }

  @Bean
  LeaveCompanyUseCase leaveCompanyUseCase(CompanyDeparture departure, UseCaseMetricsPort metrics) {
    return new LeaveCompanyService(departure, metrics, Clock.systemUTC());
  }

  @Bean
  GetMyCompanyUseCase getMyCompanyUseCase(
      JdbcCompanyRepository companies,
      JdbcRecruiterVerificationRepository recruiters,
      BackupEligibility eligibility) {
    return new GetMyCompanyService(companies, recruiters, eligibility);
  }

  @Bean
  ConfigureBackupUseCase configureBackupUseCase(
      JdbcCompanyRepository companies, BackupEligibility eligibility, UseCaseMetricsPort metrics) {
    return new ConfigureBackupService(
        companies, companies, eligibility, metrics, Clock.systemUTC());
  }

  @Bean
  RemoveBackupUseCase removeBackupUseCase(
      JdbcCompanyRepository companies, UseCaseMetricsPort metrics) {
    return new RemoveBackupService(companies, metrics);
  }

  @Bean
  AcceptBackupUseCase acceptBackupUseCase(
      JdbcCompanyRepository companies, BackupEligibility eligibility, UseCaseMetricsPort metrics) {
    return new AcceptBackupService(companies, companies, eligibility, metrics, Clock.systemUTC());
  }

  @Bean
  GetSuccessionPlanUseCase getSuccessionPlanUseCase(
      JdbcCompanyRepository companies, BackupEligibility eligibility) {
    return new GetSuccessionPlanService(companies, eligibility);
  }

  @Bean
  ListMyNoticesUseCase listMyNoticesUseCase(JdbcCompanyRepository notices) {
    return new ListMyNoticesService(notices, Clock.systemUTC());
  }

  @Bean
  NotifyAccountUseCase notifyAccountUseCase(JdbcCompanyRepository notices) {
    return new NotifyAccountService(notices, Clock.systemUTC());
  }

  @Bean
  ReviewRecruiterUseCase reviewRecruiterUseCase(
      OperatorPolicyPort operators,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ReviewRecruiterService(operators, change, audit, metrics);
  }

  @Bean
  EnableRecruiterCapabilityUseCase enableRecruiterCapabilityUseCase(
      JdbcAccountRepository accounts,
      JdbcRecruiterVerificationRepository verifications,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new EnableRecruiterCapabilityService(
        accounts, verifications, audit, metrics, Clock.systemUTC());
  }

  @Bean
  ListRecruitersUseCase listRecruitersUseCase(
      OperatorPolicyPort operators,
      JdbcRecruiterVerificationRepository directory,
      UseCaseMetricsPort metrics) {
    return new ListRecruitersService(operators, directory, metrics);
  }

  // REQ-C-05: cada módulo aporta lo suyo; aquí solo se juntan.
  @Bean
  JdbcAuthPersonalData authPersonalData(JdbcClient jdbc) {
    return new JdbcAuthPersonalData(jdbc);
  }

  @Bean
  ExportMyDataUseCase exportMyDataUseCase(
      List<PersonalDataPort> sources, AuditPort audit, UseCaseMetricsPort metrics) {
    return new ExportMyDataService(sources, audit, metrics, Clock.systemUTC());
  }
}
