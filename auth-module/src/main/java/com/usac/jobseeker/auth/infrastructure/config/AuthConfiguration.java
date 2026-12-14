package com.usac.jobseeker.auth.infrastructure.config;

import com.usac.jobseeker.auth.application.support.AccountDeletionPolicy;
import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.BackupLinks;
import com.usac.jobseeker.auth.application.support.CompanyDeparture;
import com.usac.jobseeker.auth.application.support.DeletionEvents;
import com.usac.jobseeker.auth.application.support.LegalPolicy;
import com.usac.jobseeker.auth.application.support.NoticeEmailComposer;
import com.usac.jobseeker.auth.application.support.RecruiterEmailComposer;
import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.auth.application.support.RevokeCompanyVerificationOnDeparture;
import com.usac.jobseeker.auth.application.support.UnsubscribeTokenPort;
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
import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationService;
import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityService;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityUseCase;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterService;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityService;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort;
import com.usac.jobseeker.auth.application.usecase.expirerecruiteremailchallenges.ExpireRecruiterEmailChallengesService;
import com.usac.jobseeker.auth.application.usecase.expirerecruiteremailchallenges.ExpireRecruiterEmailChallengesUseCase;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataService;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataUseCase;
import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.auth.application.usecase.getcompanymembers.GetCompanyMembersService;
import com.usac.jobseeker.auth.application.usecase.getcompanymembers.GetCompanyMembersUseCase;
import com.usac.jobseeker.auth.application.usecase.getcompanyname.GetCompanyNameUseCase;
import com.usac.jobseeker.auth.application.usecase.getmyaccount.GetMyAccountService;
import com.usac.jobseeker.auth.application.usecase.getmyaccount.GetMyAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyService;
import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesService;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterbadge.GetRecruiterBadgeService;
import com.usac.jobseeker.auth.application.usecase.getrecruiterbadge.GetRecruiterBadgeUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruitercompany.GetRecruiterCompanyService;
import com.usac.jobseeker.auth.application.usecase.getrecruitercompany.GetRecruiterCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.GetRecruiterVerificationService;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.GetRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.GetRecruiterVerificationStatusService;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.GetRecruiterVerificationStatusUseCase;
import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanService;
import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanUseCase;
import com.usac.jobseeker.auth.application.usecase.handleclavariswebhook.HandleClavarisWebhookService;
import com.usac.jobseeker.auth.application.usecase.handleclavariswebhook.HandleClavarisWebhookUseCase;
import com.usac.jobseeker.auth.application.usecase.leavecompany.LeaveCompanyService;
import com.usac.jobseeker.auth.application.usecase.leavecompany.LeaveCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsService;
import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsUseCase;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsService;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsUseCase;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesService;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesUseCase;
import com.usac.jobseeker.auth.application.usecase.listpendingmemberships.ListPendingMembershipsService;
import com.usac.jobseeker.auth.application.usecase.listpendingmemberships.ListPendingMembershipsUseCase;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersService;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersUseCase;
import com.usac.jobseeker.auth.application.usecase.managecompanyaliases.ManageCompanyAliasesService;
import com.usac.jobseeker.auth.application.usecase.managecompanyaliases.ManageCompanyAliasesUseCase;
import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsService;
import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsUseCase;
import com.usac.jobseeker.auth.application.usecase.normalizecompanyname.NormalizeCompanyNameService;
import com.usac.jobseeker.auth.application.usecase.normalizecompanyname.NormalizeCompanyNameUseCase;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountService;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountService;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.purgenotificationdeliveries.PurgeNotificationDeliveriesService;
import com.usac.jobseeker.auth.application.usecase.purgenotificationdeliveries.PurgeNotificationDeliveriesUseCase;
import com.usac.jobseeker.auth.application.usecase.recordaccountcontact.RecordAccountContactService;
import com.usac.jobseeker.auth.application.usecase.recordaccountcontact.RecordAccountContactUseCase;
import com.usac.jobseeker.auth.application.usecase.removebackup.RemoveBackupService;
import com.usac.jobseeker.auth.application.usecase.removebackup.RemoveBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.reportabuse.ReportAbuseService;
import com.usac.jobseeker.auth.application.usecase.reportabuse.ReportAbuseUseCase;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipService;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipUseCase;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationService;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportService;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorService;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorsService;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorsUseCase;
import com.usac.jobseeker.auth.application.usecase.resolvecompany.ResolveCompanyService;
import com.usac.jobseeker.auth.application.usecase.resolvecompany.ResolveCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresService;
import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresUseCase;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipService;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipUseCase;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterService;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterUseCase;
import com.usac.jobseeker.auth.application.usecase.sendnoticeemail.SendNoticeEmailService;
import com.usac.jobseeker.auth.application.usecase.sendnoticeemail.SendNoticeEmailUseCase;
import com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge.SendRecruiterEmailChallengeService;
import com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge.SendRecruiterEmailChallengeUseCase;
import com.usac.jobseeker.auth.application.usecase.setnotificationpreference.SetNotificationPreferenceService;
import com.usac.jobseeker.auth.application.usecase.setnotificationpreference.SetNotificationPreferenceUseCase;
import com.usac.jobseeker.auth.application.usecase.suggestcompanynames.SuggestCompanyNamesService;
import com.usac.jobseeker.auth.application.usecase.suggestcompanynames.SuggestCompanyNamesUseCase;
import com.usac.jobseeker.auth.application.usecase.unsubscribefromnotifications.UnsubscribeFromNotificationsService;
import com.usac.jobseeker.auth.application.usecase.unsubscribefromnotifications.UnsubscribeFromNotificationsUseCase;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterService;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterUseCase;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.AccountAnonymizedConsumer;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.SendNoticeEmailConsumer;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.SendRecruiterEmailChallengeConsumer;
import com.usac.jobseeker.auth.infrastructure.adapter.in.job.ExpireRecruiterEmailChallengesJob;
import com.usac.jobseeker.auth.infrastructure.adapter.in.job.IdentityErasureRetryJob;
import com.usac.jobseeker.auth.infrastructure.adapter.in.job.NotificationDeliveriesRetentionJob;
import com.usac.jobseeker.auth.infrastructure.adapter.in.web.NotificationPreferencesScreenController;
import com.usac.jobseeker.auth.infrastructure.adapter.in.web.RecruiterEmailConfirmScreenController;
import com.usac.jobseeker.auth.infrastructure.adapter.in.web.UnsubscribeController;
import com.usac.jobseeker.auth.infrastructure.adapter.out.metrics.IdentityErasureMetrics;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAbuseReportRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountContactRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountDeletionRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAuthPersonalData;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcCompanyAliasRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcCompanyEmailDomainRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcCompanyNames;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcCompanyRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcIdentityStateRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcLegalAcceptanceRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcNotificationRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcRecruiterEmailChallengeRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcRecruiterEndorsementRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcRecruiterVerificationRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcVerificationBasisRepository;
import com.usac.jobseeker.auth.infrastructure.adapter.out.token.HmacRecruiterEmailTokens;
import com.usac.jobseeker.auth.infrastructure.adapter.out.token.HmacUnsubscribeTokens;
import com.usac.jobseeker.common.application.account.AccountChangeObserver;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.idempotency.ProcessedEventsPort;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
      DomainEventPublisherPort publisher,
      JdbcAccountContactRepository contacts) {
    return new HandleClavarisWebhookService(processedEvents, identity, publisher, contacts);
  }

  // ---- correo de los avisos (ADR-0022, tdd/notifications.md) ----

  @Bean
  JdbcNotificationRepository jdbcNotificationRepository(JdbcClient jdbc) {
    return new JdbcNotificationRepository(jdbc);
  }

  // Sin clave la ficha no se puede firmar: se arma con una clave imposible de adivinar y el correo
  // queda desactivado (`NoticeEmailComposer.ready`), en vez de firmar con una clave vacía. Con
  // `required` (perfil `prod`) la aplicación no arranca sin ella.
  @Bean
  UnsubscribeTokenPort unsubscribeTokenPort(AuthProperties properties) {
    AuthProperties.Notifications notifications = properties.notifications();
    boolean hasKey =
        notifications.unsubscribeKey() != null && !notifications.unsubscribeKey().isBlank();
    if (notifications.required() && !hasKey) {
      throw new IllegalStateException(
          "NOTIFICATIONS_UNSUBSCRIBE_KEY es obligatoria con jobseeker.auth.notifications.required");
    }
    return new HmacUnsubscribeTokens(
        hasKey ? notifications.unsubscribeKey() : UUID.randomUUID() + UUID.randomUUID().toString());
  }

  @Bean
  NoticeEmailComposer noticeEmailComposer(AuthProperties properties, UnsubscribeTokenPort tokens) {
    AuthProperties.Notifications notifications = properties.notifications();
    boolean hasKey =
        notifications.unsubscribeKey() != null && !notifications.unsubscribeKey().isBlank();
    boolean hasUrl = notifications.baseUrl() != null && !notifications.baseUrl().isBlank();
    if (notifications.required() && !hasUrl) {
      throw new IllegalStateException(
          "NOTIFICATIONS_BASE_URL es obligatoria con jobseeker.auth.notifications.required");
    }
    // Sin clave real no hay baja posible: no se arman enlaces.
    return new NoticeEmailComposer(
        hasKey && hasUrl ? notifications.baseUrl() : "",
        UnsubscribeController.PATH,
        NotificationPreferencesScreenController.PATH,
        tokens);
  }

  // El proveedor de correo lo aporta `app` (ADR-0022); sin él, `NONE` y los avisos se omiten.
  @Bean
  SendNoticeEmailUseCase sendNoticeEmailUseCase(
      JdbcNotificationRepository notifications,
      JdbcAccountContactRepository contacts,
      ObjectProvider<EmailSenderPort> sender,
      NoticeEmailComposer composer,
      UseCaseMetricsPort metrics,
      AuthProperties properties) {
    return new SendNoticeEmailService(
        notifications,
        contacts,
        notifications,
        sender.getIfAvailable(() -> EmailSenderPort.NONE),
        composer,
        metrics,
        new SendNoticeEmailService.Settings(
            Clock.systemUTC(), properties.notifications().requireVerifiedEmail()));
  }

  @Bean
  GetNotificationPreferencesUseCase getNotificationPreferencesUseCase(
      JdbcNotificationRepository notifications, UseCaseMetricsPort metrics) {
    return new GetNotificationPreferencesService(notifications, metrics);
  }

  @Bean
  SetNotificationPreferenceUseCase setNotificationPreferenceUseCase(
      JdbcNotificationRepository notifications, UseCaseMetricsPort metrics) {
    return new SetNotificationPreferenceService(notifications, metrics, Clock.systemUTC());
  }

  @Bean
  UnsubscribeFromNotificationsUseCase unsubscribeFromNotificationsUseCase(
      UnsubscribeTokenPort tokens,
      JdbcNotificationRepository notifications,
      UseCaseMetricsPort metrics) {
    return new UnsubscribeFromNotificationsService(
        tokens, notifications, metrics, Clock.systemUTC());
  }

  @Bean
  SendNoticeEmailConsumer sendNoticeEmailConsumer(SendNoticeEmailUseCase sendEmail) {
    return new SendNoticeEmailConsumer(sendEmail);
  }

  // Copia del correo de la cuenta (ADR-0022): la escribe el login y `account.email_changed`.
  @Bean
  JdbcAccountContactRepository jdbcAccountContactRepository(JdbcClient jdbc) {
    return new JdbcAccountContactRepository(jdbc);
  }

  @Bean
  RecordAccountContactUseCase recordAccountContactUseCase(
      JdbcAccountContactRepository contacts, UseCaseMetricsPort metrics) {
    return new RecordAccountContactService(contacts, metrics);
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

  // ADR-0029 enmienda 1: correo corporativo, aval e independiente. Las fichas del enlace usan la
  // clave de las bajas con un prefijo propio; sin clave real no hay correo posible, como con los
  // avisos.
  @Bean
  JdbcRecruiterEmailChallengeRepository jdbcRecruiterEmailChallengeRepository(JdbcClient jdbc) {
    return new JdbcRecruiterEmailChallengeRepository(jdbc);
  }

  @Bean
  JdbcCompanyEmailDomainRepository jdbcCompanyEmailDomainRepository(JdbcClient jdbc) {
    return new JdbcCompanyEmailDomainRepository(jdbc);
  }

  @Bean
  JdbcRecruiterEndorsementRepository jdbcRecruiterEndorsementRepository(JdbcClient jdbc) {
    return new JdbcRecruiterEndorsementRepository(jdbc);
  }

  @Bean
  RecruiterEmailTokenPort recruiterEmailTokenPort(AuthProperties properties) {
    String key = properties.notifications().unsubscribeKey();
    boolean hasKey = key != null && !key.isBlank();
    return new HmacRecruiterEmailTokens(
        hasKey ? key : UUID.randomUUID() + UUID.randomUUID().toString());
  }

  @Bean
  RecruiterEmailComposer recruiterEmailComposer(AuthProperties properties) {
    AuthProperties.Notifications notifications = properties.notifications();
    boolean hasKey =
        notifications.unsubscribeKey() != null && !notifications.unsubscribeKey().isBlank();
    boolean hasUrl = notifications.baseUrl() != null && !notifications.baseUrl().isBlank();
    return new RecruiterEmailComposer(
        hasKey && hasUrl ? notifications.baseUrl() : "",
        RecruiterEmailConfirmScreenController.PATH);
  }

  @Bean
  JdbcCompanyAliasRepository jdbcCompanyAliasRepository(JdbcClient jdbc) {
    return new JdbcCompanyAliasRepository(jdbc);
  }

  @Bean
  ManageCompanyAliasesUseCase manageCompanyAliasesUseCase(
      OperatorPolicyPort operators,
      JdbcCompanyAliasRepository aliases,
      FeatureFlagsPort flags,
      AuditPort audit,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new ManageCompanyAliasesService(
        operators,
        aliases,
        flags,
        new ManageCompanyAliasesService.Trail(audit, events),
        metrics,
        Clock.systemUTC(),
        UUID::randomUUID);
  }

  @Bean
  ResolveCompanyUseCase resolveCompanyUseCase(JdbcCompanyAliasRepository aliases) {
    return new ResolveCompanyService(aliases);
  }

  @Bean
  SuggestCompanyNamesUseCase suggestCompanyNamesUseCase(JdbcClient jdbc) {
    return new SuggestCompanyNamesService(new JdbcCompanyNames(jdbc));
  }

  @Bean
  GetCompanyNameUseCase getCompanyNameUseCase(JdbcClient jdbc) {
    return new JdbcCompanyNames(jdbc);
  }

  @Bean
  GetRecruiterCompanyUseCase getRecruiterCompanyUseCase(
      JdbcCompanyRepository companies, JdbcCompanyAliasRepository aliases) {
    return new GetRecruiterCompanyService(companies, aliases);
  }

  @Bean
  NormalizeCompanyNameUseCase normalizeCompanyNameUseCase() {
    return new NormalizeCompanyNameService();
  }

  @Bean
  GetCompanyMembersUseCase getCompanyMembersUseCase(JdbcCompanyRepository companies) {
    return new GetCompanyMembersService(companies);
  }

  @Bean
  ManageCompanyEmailDomainsUseCase manageCompanyEmailDomainsUseCase(
      OperatorPolicyPort operators,
      JdbcCompanyEmailDomainRepository domains,
      FeatureFlagsPort flags,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      AuthProperties properties) {
    return new ManageCompanyEmailDomainsService(
        operators,
        domains,
        flags,
        audit,
        metrics,
        Set.copyOf(properties.verification().genericDomains()),
        Clock.systemUTC());
  }

  @Bean
  RequestRecruiterEmailVerificationUseCase requestRecruiterEmailVerificationUseCase(
      FeatureFlagsPort flags,
      JdbcRecruiterVerificationRepository verifications,
      JdbcCompanyRepository companies,
      JdbcCompanyEmailDomainRepository domains,
      JdbcRecruiterEmailChallengeRepository challenges,
      DomainEventPublisherPort events,
      ObjectProvider<EmailSenderPort> sender,
      UseCaseMetricsPort metrics,
      AuthProperties properties) {
    return new RequestRecruiterEmailVerificationService(
        flags,
        verifications,
        companies,
        domains,
        challenges,
        events,
        sender.getIfAvailable(() -> EmailSenderPort.NONE),
        metrics,
        new RequestRecruiterEmailVerificationService.Settings(
            Clock.systemUTC(),
            properties.verification().challengeValidity(),
            properties.verification().maxChallengesPerDay()),
        UUID::randomUUID);
  }

  @Bean
  SendRecruiterEmailChallengeUseCase sendRecruiterEmailChallengeUseCase(
      JdbcRecruiterEmailChallengeRepository challenges,
      RecruiterEmailTokenPort tokens,
      RecruiterEmailComposer composer,
      ObjectProvider<EmailSenderPort> sender,
      UseCaseMetricsPort metrics) {
    return new SendRecruiterEmailChallengeService(
        challenges,
        tokens,
        composer,
        sender.getIfAvailable(() -> EmailSenderPort.NONE),
        metrics,
        Clock.systemUTC());
  }

  @Bean
  SendRecruiterEmailChallengeConsumer sendRecruiterEmailChallengeConsumer(
      SendRecruiterEmailChallengeUseCase send) {
    return new SendRecruiterEmailChallengeConsumer(send);
  }

  @Bean
  ConfirmRecruiterEmailVerificationUseCase confirmRecruiterEmailVerificationUseCase(
      FeatureFlagsPort flags,
      RecruiterEmailTokenPort tokens,
      JdbcRecruiterEmailChallengeRepository challenges,
      JdbcCompanyRepository companies,
      JdbcRecruiterVerificationRepository verifications,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ConfirmRecruiterEmailVerificationService(
        flags,
        tokens,
        challenges,
        companies,
        verifications,
        change,
        audit,
        metrics,
        Clock.systemUTC());
  }

  @Bean
  EndorseRecruiterUseCase endorseRecruiterUseCase(
      FeatureFlagsPort flags,
      JdbcRecruiterVerificationRepository verifications,
      JdbcVerificationBasisRepository bases,
      JdbcCompanyRepository companies,
      JdbcRecruiterEndorsementRepository endorsements,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      AuthProperties properties) {
    return new EndorseRecruiterService(
        flags,
        verifications,
        bases,
        companies,
        endorsements,
        change,
        audit,
        metrics,
        Clock.systemUTC(),
        properties.verification().maxEndorsements());
  }

  @Bean
  VerifyIndependentRecruiterUseCase verifyIndependentRecruiterUseCase(
      OperatorPolicyPort operators,
      FeatureFlagsPort flags,
      JdbcRecruiterVerificationRepository verifications,
      JdbcCompanyRepository companies,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new VerifyIndependentRecruiterService(
        operators, flags, verifications, companies, change, audit, metrics, Clock.systemUTC());
  }

  @Bean
  GetRecruiterVerificationStatusUseCase getRecruiterVerificationStatusUseCase(
      FeatureFlagsPort flags,
      JdbcRecruiterVerificationRepository verifications,
      JdbcVerificationBasisRepository bases,
      JdbcCompanyRepository companies,
      JdbcCompanyEmailDomainRepository domains,
      JdbcRecruiterEndorsementRepository endorsements,
      AuthProperties properties) {
    return new GetRecruiterVerificationStatusService(
        flags,
        verifications,
        bases,
        companies,
        domains,
        endorsements,
        properties.verification().maxEndorsements());
  }

  @Bean
  ExpireRecruiterEmailChallengesUseCase expireRecruiterEmailChallengesUseCase(
      JdbcRecruiterEmailChallengeRepository challenges,
      UseCaseMetricsPort metrics,
      AuthProperties properties) {
    return new ExpireRecruiterEmailChallengesService(
        challenges, metrics, Clock.systemUTC(), properties.verification().expiryBatchSize());
  }

  @Bean
  ExpireRecruiterEmailChallengesJob expireRecruiterEmailChallengesJob(
      ExpireRecruiterEmailChallengesUseCase expire) {
    return new ExpireRecruiterEmailChallengesJob(expire);
  }

  // ADR-0029 enmienda 1: por qué está verificado un reclutador y la insignia que se muestra.
  @Bean
  JdbcVerificationBasisRepository jdbcVerificationBasisRepository(JdbcClient jdbc) {
    return new JdbcVerificationBasisRepository(jdbc);
  }

  @Bean
  GetRecruiterBadgeUseCase getRecruiterBadgeUseCase(JdbcVerificationBasisRepository bases) {
    return new GetRecruiterBadgeService(bases);
  }

  @Bean
  GetRecruiterVerificationUseCase getRecruiterVerificationUseCase(
      JdbcRecruiterVerificationRepository repository, UseCaseMetricsPort metrics) {
    return new GetRecruiterVerificationService(repository, metrics);
  }

  @Bean
  ChangeRecruiterVerificationUseCase changeRecruiterVerificationUseCase(
      JdbcRecruiterVerificationRepository repository,
      JdbcVerificationBasisRepository bases,
      UseCaseMetricsPort metrics) {
    return new ChangeRecruiterVerificationService(repository, bases, metrics, Clock.systemUTC());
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

  // TD-080: retención de los registros de entrega de correo ya cerrados.
  @Bean
  PurgeNotificationDeliveriesUseCase purgeNotificationDeliveriesUseCase(
      JdbcNotificationRepository deliveries,
      AuthProperties properties,
      UseCaseMetricsPort metrics) {
    AuthProperties.Notifications notifications = properties.notifications();
    return new PurgeNotificationDeliveriesService(
        deliveries,
        metrics,
        Clock.systemUTC(),
        notifications.deliveryRetention(),
        notifications.deliveryPurgeBatchSize(),
        notifications.deliveryPurgeMaxBatches());
  }

  @Bean
  NotificationDeliveriesRetentionJob notificationDeliveriesRetentionJob(
      PurgeNotificationDeliveriesUseCase purge) {
    return new NotificationDeliveriesRetentionJob(purge);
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
  JdbcCompanyRepository jdbcCompanyRepository(JdbcClient jdbc, DomainEventPublisherPort events) {
    return new JdbcCompanyRepository(jdbc, events);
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
      JdbcCompanyRepository companies,
      BackupLinks links,
      DomainEventPublisherPort events,
      JdbcVerificationBasisRepository bases,
      ChangeRecruiterVerificationUseCase change) {
    return new CompanyDeparture(
        companies,
        links,
        events,
        UUID::randomUUID,
        new RevokeCompanyVerificationOnDeparture(bases, change));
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
      DomainEventPublisherPort events,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ReviewCompanyMembershipService(
        operators,
        new ReviewCompanyMembershipService.Stores(companies, companies, departure, events),
        audit,
        metrics,
        Clock.systemUTC(),
        UUID::randomUUID);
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
      JdbcCompanyRepository companies,
      BackupEligibility eligibility,
      JdbcRecruiterVerificationRepository recruiters,
      UseCaseMetricsPort metrics) {
    return new ConfigureBackupService(
        companies, companies, eligibility, recruiters, metrics, Clock.systemUTC());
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
  NotifyAccountUseCase notifyAccountUseCase(
      JdbcCompanyRepository notices, AuthProperties properties) {
    return new NotifyAccountService(
        notices, Clock.systemUTC(), properties.notifications().groupWindow());
  }

  // REQ-P-05: denuncias de abuso y su revisión por los operadores.
  @Bean
  JdbcAbuseReportRepository jdbcAbuseReportRepository(JdbcClient jdbc) {
    return new JdbcAbuseReportRepository(jdbc);
  }

  @Bean
  ReportAbuseUseCase reportAbuseUseCase(
      JdbcAbuseReportRepository reports, UseCaseMetricsPort metrics) {
    return new ReportAbuseService(reports, metrics, UUID::randomUUID, Clock.systemUTC());
  }

  @Bean
  ListAbuseReportsUseCase listAbuseReportsUseCase(
      OperatorPolicyPort operators,
      JdbcAbuseReportRepository reports,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ListAbuseReportsService(operators, reports, audit, metrics);
  }

  @Bean
  ResolveAbuseReportUseCase resolveAbuseReportUseCase(
      OperatorPolicyPort operators,
      JdbcAbuseReportRepository reports,
      DomainEventPublisherPort events,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ResolveAbuseReportService(
        operators, reports, events, audit, metrics, UUID::randomUUID, Clock.systemUTC());
  }

  @Bean
  ReviewRecruiterUseCase reviewRecruiterUseCase(
      OperatorPolicyPort operators,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ReviewRecruiterService(operators, change, audit, metrics, Clock.systemUTC());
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
