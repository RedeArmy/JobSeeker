package com.usac.jobseeker.ats.infrastructure.config;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import com.usac.jobseeker.ats.application.support.ApplicationCvPort;
import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.ats.application.support.CompanyPostingsPort;
import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.PastCandidates;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpService;
import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpUseCase;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsService;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageService;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageUseCase;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationService;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileService;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileUseCase;
import com.usac.jobseeker.ats.application.usecase.eraseanswerfiles.EraseAnswerFilesService;
import com.usac.jobseeker.ats.application.usecase.eraseanswerfiles.EraseAnswerFilesUseCase;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationanswers.EraseApplicationAnswersService;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationanswers.EraseApplicationAnswersUseCase;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationnotes.EraseApplicationNotesService;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationnotes.EraseApplicationNotesUseCase;
import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersService;
import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersUseCase;
import com.usac.jobseeker.ats.application.usecase.erasesavedcandidates.EraseSavedCandidatesService;
import com.usac.jobseeker.ats.application.usecase.erasesavedcandidates.EraseSavedCandidatesUseCase;
import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvService;
import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvUseCase;
import com.usac.jobseeker.ats.application.usecase.getapplication.GetApplicationService;
import com.usac.jobseeker.ats.application.usecase.getapplication.GetApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvService;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvUseCase;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.GetCompanyHistoryService;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.GetCompanyHistoryUseCase;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.ColleaguePostingsPort;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesService;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesUseCase;
import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageService;
import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageUseCase;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.DirectInvitationPort;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationService;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationUseCase;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateService;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateUseCase;
import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesService;
import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesUseCase;
import com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates.ListBrandedCvTemplatesService;
import com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates.ListBrandedCvTemplatesUseCase;
import com.usac.jobseeker.ats.application.usecase.listcandidateapplications.ListCandidateApplicationsService;
import com.usac.jobseeker.ats.application.usecase.listcandidateapplications.ListCandidateApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsService;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsService;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers.ListMyApplicationAnswersService;
import com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers.ListMyApplicationAnswersUseCase;
import com.usac.jobseeker.ats.application.usecase.listmyinvitations.ListMyInvitationsService;
import com.usac.jobseeker.ats.application.usecase.listmyinvitations.ListMyInvitationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.ListPastCandidatesService;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.ListPastCandidatesUseCase;
import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesService;
import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesUseCase;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesService;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesUseCase;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesService;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesUseCase;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.ManageSavedCandidatesService;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.ManageSavedCandidatesUseCase;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesService;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesUseCase;
import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesService;
import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesUseCase;
import com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate.NotifyApplicationUpdateService;
import com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate.NotifyApplicationUpdateUseCase;
import com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles.AnswerFileReconciliationPolicy;
import com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles.ReconcileOrphanAnswerFilesService;
import com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles.ReconcileOrphanAnswerFilesUseCase;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationService;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactAvailabilityPort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactQuota;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RecruiterKindPort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactService;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactUseCase;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.SuggestedCandidatePort;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpService;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpUseCase;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationService;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationUseCase;
import com.usac.jobseeker.ats.application.usecase.submitapplication.ApplicantReadinessPort;
import com.usac.jobseeker.ats.application.usecase.submitapplication.ApplicationFormPort;
import com.usac.jobseeker.ats.application.usecase.submitapplication.JobApplicationGatePort;
import com.usac.jobseeker.ats.application.usecase.submitapplication.JobEligibilityPort;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationService;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFilePolicy;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileService;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.ats.application.usecase.withdrawapplication.WithdrawApplicationService;
import com.usac.jobseeker.ats.application.usecase.withdrawapplication.WithdrawApplicationUseCase;
import com.usac.jobseeker.ats.infrastructure.adapter.in.event.ApplicationUpdateNoticeConsumer;
import com.usac.jobseeker.ats.infrastructure.adapter.in.event.FollowUpAnswersErasureConsumer;
import com.usac.jobseeker.ats.infrastructure.adapter.in.scheduled.OrphanAnswerFilesJob;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcAnswerFileRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcApplicationAnswersRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcApplicationNotesRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcApplicationRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcAtsPersonalData;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcCompanyProcessRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcFollowUpRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcInvitationRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcSavedCandidateRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcStageMessageRepository;
import com.usac.jobseeker.ats.infrastructure.adapter.out.persistence.JdbcSubstageRepository;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.idempotency.IdempotencyKeysPort;
import com.usac.jobseeker.common.application.idempotency.ProcessedEventsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cableado de `ats` (ADR-0015, ARCH-02): los casos de uso no llevan estereotipos y se registran
 * aquí. Los adaptadores que nombran tipos de otros módulos se registran solos; esta clase solo ve
 * los puertos propios de `ats`.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({AnswerFileProperties.class, ContactQuotaProperties.class})
class AtsConfiguration {

  @Bean
  JdbcApplicationRepository jdbcApplicationRepository(JdbcClient jdbc) {
    return new JdbcApplicationRepository(jdbc);
  }

  @Bean
  GetCompanyProcessesUseCase getCompanyProcessesUseCase(
      ColleaguePostingsPort postings,
      CompanyPostingsPort companyPostings,
      JdbcClient jdbc,
      FeatureFlagsPort flags) {
    return new GetCompanyProcessesService(
        postings, companyPostings, new JdbcCompanyProcessRepository(jdbc), flags);
  }

  @Bean
  JdbcApplicationAnswersRepository jdbcApplicationAnswersRepository(JdbcClient jdbc) {
    return new JdbcApplicationAnswersRepository(jdbc);
  }

  // La bandeja y las claves de idempotencia las aporta `app` (ADR-0016, TD-010). El reloj es el
  // del sistema en UTC y los identificadores se generan aquí para que el caso de uso sea
  // determinista en las pruebas.
  @Bean
  SubmitApplicationUseCase submitApplicationUseCase(
      ActorCapabilityPort capabilities,
      IdempotencyKeysPort idempotency,
      JobApplicationGatePort gate,
      JobEligibilityPort eligibility,
      ApplicantReadinessPort readiness,
      JdbcApplicationRepository store,
      ApplicationSnapshotPort snapshots,
      DomainEventPublisherPort events,
      ApplicationFormPort forms,
      JdbcApplicationAnswersRepository answers,
      JdbcAnswerFileRepository files,
      UseCaseMetricsPort metrics) {
    return new SubmitApplicationService(
        new SubmitApplicationService.Ports(
            capabilities, idempotency, gate, eligibility, readiness, store, snapshots, events),
        new SubmitApplicationService.Forms(forms, answers, files),
        metrics,
        UUID::randomUUID,
        Clock.systemUTC());
  }

  @Bean
  WithdrawApplicationUseCase withdrawApplicationUseCase(
      ActorCapabilityPort capabilities,
      JdbcApplicationRepository store,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new WithdrawApplicationService(
        capabilities, store, events, metrics, UUID::randomUUID, Clock.systemUTC(), audit);
  }

  // Interna para `tracker`, que no tiene tablas (ADR-0027).
  @Bean
  ListCandidateApplicationsUseCase listCandidateApplicationsUseCase(
      JdbcApplicationRepository store, UseCaseMetricsPort metrics) {
    return new ListCandidateApplicationsService(store, metrics);
  }

  // Regla 6 del TDD: por encima de este tope el pipeline necesitaría la proyección de D4.
  static final int PIPELINE_CAP = 1000;

  @Bean
  ListJobApplicationsUseCase listJobApplicationsUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository store,
      ApplicantScoresPort scores,
      ApplicantProfilesPort profiles,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new ListJobApplicationsService(
        capabilities,
        jobs,
        store,
        scores,
        profiles,
        new ListJobApplicationsService.Observers(metrics, audit),
        PIPELINE_CAP);
  }

  @Bean
  GetApplicationUseCase getApplicationUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository store,
      ApplicantScoresPort scores,
      ApplicantProfilesPort profiles,
      JdbcApplicationAnswersRepository answers,
      JdbcAnswerFileRepository files,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new GetApplicationService(
        capabilities,
        jobs,
        store,
        scores,
        profiles,
        new GetApplicationService.Answers(answers, files),
        new GetApplicationService.Observers(metrics, audit));
  }

  // El flujo común de los movimientos del reclutador: autorización, versión, historial y evento.
  @Bean
  RecruiterMoves recruiterMoves(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository store,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new RecruiterMoves(
        capabilities,
        jobs,
        store,
        new RecruiterMoves.Records(events, audit),
        metrics,
        UUID::randomUUID,
        Clock.systemUTC());
  }

  @Bean
  JdbcSubstageRepository jdbcSubstageRepository(JdbcClient jdbc) {
    return new JdbcSubstageRepository(jdbc);
  }

  @Bean
  ChangeApplicationStageUseCase changeApplicationStageUseCase(
      RecruiterMoves moves, ApplicationSnapshotPort snapshots, JdbcSubstageRepository substages) {
    return new ChangeApplicationStageService(moves, snapshots, substages, Clock.systemUTC());
  }

  // REQ-R-06: el mensaje por columna que el candidato ve dentro de la aplicación.
  @Bean
  JdbcStageMessageRepository jdbcStageMessageRepository(JdbcClient jdbc) {
    return new JdbcStageMessageRepository(jdbc);
  }

  @Bean
  ManageStageMessagesUseCase manageStageMessagesUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcStageMessageRepository messages,
      UseCaseMetricsPort metrics) {
    return new ManageStageMessagesService(capabilities, jobs, messages, metrics, Clock.systemUTC());
  }

  @Bean
  ListStageMessagesUseCase listStageMessagesUseCase(
      ActorCapabilityPort capabilities, OwnedJobPort jobs, JdbcStageMessageRepository messages) {
    return new ListStageMessagesService(capabilities, jobs, messages);
  }

  @Bean
  GetStageMessageUseCase getStageMessageUseCase(
      JdbcApplicationRepository applications, JdbcStageMessageRepository messages) {
    return new GetStageMessageService(applications, messages);
  }

  // REQ-R-05: acciones en lote; reutiliza los movimientos individuales, cada uno en su transacción.
  @Bean
  BulkChangeApplicationsUseCase bulkChangeApplicationsUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository applications,
      FeatureFlagsPort flags,
      ChangeApplicationStageUseCase stage,
      DecideApplicationUseCase decide,
      UseCaseMetricsPort metrics) {
    return new BulkChangeApplicationsService(
        capabilities,
        jobs,
        applications,
        flags,
        new BulkChangeApplicationsService.Moves(stage, decide),
        metrics);
  }

  // REQ-R-01: los estados internos del reclutador dentro de las columnas fijas (BR-TRACK-03).
  @Bean
  ManageSubstagesUseCase manageSubstagesUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcSubstageRepository substages,
      UseCaseMetricsPort metrics) {
    return new ManageSubstagesService(
        capabilities, jobs, substages, metrics, UUID::randomUUID, Clock.systemUTC());
  }

  @Bean
  ListSubstagesUseCase listSubstagesUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcSubstageRepository substages,
      JdbcApplicationRepository applications) {
    return new ListSubstagesService(capabilities, jobs, substages, applications);
  }

  @Bean
  DecideApplicationUseCase decideApplicationUseCase(RecruiterMoves moves) {
    return new DecideApplicationService(moves);
  }

  @Bean
  ReopenApplicationUseCase reopenApplicationUseCase(RecruiterMoves moves) {
    return new ReopenApplicationService(moves);
  }

  @Bean
  GetApplicationCvUseCase getApplicationCvUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository store,
      ApplicationCvPort cvs,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new GetApplicationCvService(capabilities, jobs, store, cvs, metrics, audit);
  }

  // ---- BR-CVGEN-04: el CV de marca de un postulante ----

  @Bean
  GenerateBrandedCvUseCase generateBrandedCvUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository store,
      BrandedCvPort cvs,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new GenerateBrandedCvService(capabilities, jobs, store, cvs, metrics, audit);
  }

  @Bean
  ListBrandedCvTemplatesUseCase listBrandedCvTemplatesUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository store,
      BrandedCvPort cvs) {
    return new ListBrandedCvTemplatesService(capabilities, jobs, store, cvs);
  }

  // ---- volver a invitar desde la empresa nueva (BR-VIS-09 a 11, TD-056) ----

  @Bean
  JdbcInvitationRepository jdbcInvitationRepository(JdbcClient jdbc) {
    return new JdbcInvitationRepository(jdbc);
  }

  @Bean
  PastCandidates pastCandidates(
      JdbcInvitationRepository store,
      RecontactScopePort scope,
      ContactableCandidatesPort contactable) {
    return new PastCandidates(store, scope, contactable);
  }

  @Bean
  ListPastCandidatesUseCase listPastCandidatesUseCase(
      ActorCapabilityPort capabilities, PastCandidates past, UseCaseMetricsPort metrics) {
    return new ListPastCandidatesService(capabilities, past, metrics);
  }

  @Bean
  InviteCandidateUseCase inviteCandidateUseCase(
      ActorCapabilityPort capabilities,
      RecontactScopePort scope,
      PastCandidates past,
      JdbcInvitationRepository store,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new InviteCandidateService(
        capabilities,
        new InviteCandidateService.Targets(scope, past),
        new InviteCandidateService.Writes(store, notices, audit),
        metrics,
        Clock.systemUTC(),
        UUID::randomUUID);
  }

  // BR-VIS-12: la misma invitación con otro origen; quién es el sugerido lo resuelve `matching`.
  // BR-ELIG-09 a 12: invitar a un sugerido pese a las reglas; la invitación la guarda `job`.
  @Bean
  GrantDirectInvitationUseCase grantDirectInvitationUseCase(
      ActorCapabilityPort capabilities,
      SuggestedCandidatePort suggested,
      DirectInvitationPort invitations,
      UseCaseMetricsPort metrics) {
    return new GrantDirectInvitationService(capabilities, suggested, invitations, metrics);
  }

  @Bean
  RequestCandidateContactUseCase requestCandidateContactUseCase(
      ActorCapabilityPort capabilities,
      SuggestedCandidatePort suggested,
      RecontactScopePort scope,
      JdbcInvitationRepository store,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      AuditPort audit,
      RecruiterKindPort kinds,
      ContactAvailabilityPort availability,
      ContactQuotaProperties quota) {
    return new RequestCandidateContactService(
        capabilities,
        new RequestCandidateContactService.Reach(
            suggested,
            scope,
            new ContactQuota(quota.policy(), kinds, availability, store, Clock.systemUTC())),
        new RequestCandidateContactService.Writes(store, notices, audit),
        metrics,
        Clock.systemUTC(),
        UUID::randomUUID);
  }

  @Bean
  ListMyInvitationsUseCase listMyInvitationsUseCase(
      ActorCapabilityPort capabilities, JdbcInvitationRepository store) {
    return new ListMyInvitationsService(capabilities, store);
  }

  @Bean
  RespondInvitationUseCase respondInvitationUseCase(
      JdbcInvitationRepository store,
      RecontactScopePort scope,
      SubmitApplicationUseCase submit,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new RespondInvitationService(
        store, scope, submit, notices, metrics, Clock.systemUTC(), audit);
  }

  // ADR-0022, sub-paso 4: los avisos de cambios de estado, detrás de su bandera (ADR-0033). Sin
  // `app`, que aporta las banderas y el registro de eventos, la bandera está apagada.
  @Bean
  NotifyApplicationUpdateUseCase notifyApplicationUpdateUseCase(
      ProcessedEventsPort processedEvents,
      JdbcApplicationRepository applications,
      ObjectProvider<FeatureFlagsPort> flags,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics) {
    return new NotifyApplicationUpdateService(
        processedEvents,
        applications,
        flags.getIfAvailable(() -> FeatureFlagsPort.NONE),
        notices,
        metrics);
  }

  @Bean
  ApplicationUpdateNoticeConsumer applicationUpdateNoticeConsumer(
      NotifyApplicationUpdateUseCase notify) {
    return new ApplicationUpdateNoticeConsumer(notify);
  }

  // ---- solicitudes de información adicional (BR-FUP-01 a 05) ----

  @Bean
  JdbcFollowUpRepository jdbcFollowUpRepository(JdbcClient jdbc) {
    return new JdbcFollowUpRepository(jdbc);
  }

  @Bean
  RequestFollowUpUseCase requestFollowUpUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository applications,
      FollowUpStorePort store,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new RequestFollowUpService(
        capabilities,
        jobs,
        applications,
        new RequestFollowUpService.Writes(store, notices, audit),
        metrics,
        Clock.systemUTC(),
        UUID::randomUUID);
  }

  @Bean
  AnswerFollowUpUseCase answerFollowUpUseCase(
      FollowUpStorePort store,
      JdbcAnswerFileRepository files,
      JdbcApplicationRepository applications,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics) {
    return new AnswerFollowUpService(
        store, files, applications, notices, metrics, Clock.systemUTC());
  }

  @Bean
  ListFollowUpsUseCase listFollowUpsUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository applications,
      FollowUpStorePort store,
      JdbcAnswerFileRepository files,
      UseCaseMetricsPort metrics) {
    return new ListFollowUpsService(capabilities, jobs, applications, store, files, metrics);
  }

  @Bean
  EraseFollowUpAnswersUseCase eraseFollowUpAnswersUseCase(
      FollowUpStorePort store, UseCaseMetricsPort metrics) {
    return new EraseFollowUpAnswersService(store, metrics);
  }

  // BR-APPQ-09: el candidato ve lo que respondió en el detalle de su postulación (`tracker`).
  @Bean
  ListMyApplicationAnswersUseCase listMyApplicationAnswersUseCase(
      JdbcApplicationRepository store,
      JdbcApplicationAnswersRepository answers,
      JdbcAnswerFileRepository files,
      UseCaseMetricsPort metrics) {
    return new ListMyApplicationAnswersService(store, answers, files, metrics);
  }

  // REQ-R-02: notas internas del reclutador sobre una postulación.
  @Bean
  JdbcApplicationNotesRepository jdbcApplicationNotesRepository(JdbcClient jdbc) {
    return new JdbcApplicationNotesRepository(jdbc);
  }

  @Bean
  ManageApplicationNotesUseCase manageApplicationNotesUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository applications,
      JdbcApplicationNotesRepository notes,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new ManageApplicationNotesService(
        capabilities,
        jobs,
        applications,
        notes,
        new ManageApplicationNotesService.Records(metrics, audit),
        UUID::randomUUID,
        Clock.systemUTC());
  }

  @Bean
  ListApplicationNotesUseCase listApplicationNotesUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository applications,
      JdbcApplicationNotesRepository notes,
      AuditPort audit) {
    return new ListApplicationNotesService(capabilities, jobs, applications, notes, audit);
  }

  @Bean
  EraseApplicationNotesUseCase eraseApplicationNotesUseCase(
      JdbcApplicationNotesRepository notes, UseCaseMetricsPort metrics) {
    return new EraseApplicationNotesService(notes, metrics, Clock.systemUTC());
  }

  // ---- candidatos guardados e historial de la empresa (ADR-0035 §5 y §8) ----

  @Bean
  JdbcSavedCandidateRepository jdbcSavedCandidateRepository(JdbcClient jdbc) {
    return new JdbcSavedCandidateRepository(jdbc);
  }

  @Bean
  EraseSavedCandidatesUseCase eraseSavedCandidatesUseCase(JdbcSavedCandidateRepository store) {
    return new EraseSavedCandidatesService(store);
  }

  @Bean
  ManageSavedCandidatesUseCase manageSavedCandidatesUseCase(
      ActorCapabilityPort capabilities,
      FeatureFlagsPort flags,
      SuggestedCandidatePort suggested,
      JdbcApplicationRepository applications,
      OwnedJobPort jobs,
      ContactableCandidatesPort contactable,
      JdbcSavedCandidateRepository store) {
    return new ManageSavedCandidatesService(
        new ManageSavedCandidatesService.Access(capabilities, flags),
        new ManageSavedCandidatesService.Sources(suggested, applications, jobs, contactable),
        store,
        Clock.systemUTC());
  }

  @Bean
  GetCompanyHistoryUseCase getCompanyHistoryUseCase(
      GetCompanyHistoryService.Access access,
      GetCompanyHistoryService.Targets targets,
      GetCompanyHistoryService.Records records) {
    return new GetCompanyHistoryService(access, targets, records);
  }

  @Bean
  GetCompanyHistoryService.Access companyHistoryAccess(
      ActorCapabilityPort capabilities, FeatureFlagsPort flags, AuditPort audit) {
    return new GetCompanyHistoryService.Access(capabilities, flags, audit);
  }

  @Bean
  GetCompanyHistoryService.Targets companyHistoryTargets(
      SuggestedCandidatePort suggested,
      JdbcSavedCandidateRepository saved,
      ContactableCandidatesPort contactable) {
    return new GetCompanyHistoryService.Targets(suggested, saved, contactable);
  }

  @Bean
  GetCompanyHistoryService.Records companyHistoryRecords(
      CompanyPostingsPort postings,
      JdbcApplicationRepository applications,
      JdbcApplicationNotesRepository notes,
      ApplicantProfilesPort names) {
    return new GetCompanyHistoryService.Records(postings, applications, notes, names);
  }

  @Bean
  EraseApplicationAnswersUseCase eraseApplicationAnswersUseCase(
      JdbcApplicationAnswersRepository answers, UseCaseMetricsPort metrics) {
    return new EraseApplicationAnswersService(answers, metrics);
  }

  @Bean
  FollowUpAnswersErasureConsumer followUpAnswersErasureConsumer(
      EraseFollowUpAnswersUseCase erase,
      EraseApplicationAnswersUseCase eraseForms,
      EraseAnswerFilesUseCase eraseFiles,
      EraseApplicationNotesUseCase eraseNotes,
      EraseSavedCandidatesUseCase eraseSaved) {
    return new FollowUpAnswersErasureConsumer(
        erase, eraseForms, eraseFiles, eraseNotes, eraseSaved);
  }

  // ---- archivos de respuesta (BR-APPQ-01, ADR-0021, sub-paso 6 del TDD de job §10.9) ----

  @Bean
  JdbcAnswerFileRepository jdbcAnswerFileRepository(JdbcClient jdbc) {
    return new JdbcAnswerFileRepository(jdbc);
  }

  // TD-044: la subida solo abre una transacción corta para registrar el archivo; el escaneo y el
  // `put` van antes y no retienen una conexión del pool.
  @Bean
  UploadAnswerFileUseCase uploadAnswerFileUseCase(
      ActorCapabilityPort capabilities,
      JdbcAnswerFileRepository files,
      ObjectStoragePort storage,
      MalwareScanPort scanner,
      PlatformTransactionManager transactions,
      AnswerFileProperties properties,
      UseCaseMetricsPort metrics) {
    return new UploadAnswerFileService(
        capabilities,
        new UploadAnswerFileService.Sources(
            files, storage, scanner, new TransactionTemplate(transactions)),
        new AnswerFilePolicy(properties.maxSize().toBytes(), properties.pendingMax()),
        metrics,
        UUID::randomUUID,
        Clock.systemUTC());
  }

  @Bean
  DownloadAnswerFileUseCase downloadAnswerFileUseCase(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      JdbcApplicationRepository applications,
      JdbcAnswerFileRepository files,
      ObjectStoragePort storage,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    return new DownloadAnswerFileService(
        capabilities, jobs, applications, files, storage, metrics, audit);
  }

  @Bean
  EraseAnswerFilesUseCase eraseAnswerFilesUseCase(
      JdbcAnswerFileRepository files, DomainEventPublisherPort events, UseCaseMetricsPort metrics) {
    return new EraseAnswerFilesService(files, events, metrics, UUID::randomUUID);
  }

  @Bean
  ReconcileOrphanAnswerFilesUseCase reconcileOrphanAnswerFilesUseCase(
      ObjectStoragePort storage,
      JdbcAnswerFileRepository files,
      PlatformTransactionManager transactions,
      AnswerFileProperties properties,
      UseCaseMetricsPort metrics) {
    return new ReconcileOrphanAnswerFilesService(
        storage,
        files,
        new TransactionTemplate(transactions),
        new AnswerFileReconciliationPolicy(
            properties.orphanGrace(),
            properties.orphanPageSize(),
            properties.orphanScanLimit(),
            properties.orphanDeleteLimit(),
            properties.orphanExpiredBatch()),
        metrics,
        Clock.systemUTC());
  }

  @Bean
  OrphanAnswerFilesJob orphanAnswerFilesJob(ReconcileOrphanAnswerFilesUseCase reconcile) {
    return new OrphanAnswerFilesJob(reconcile);
  }

  @Bean
  JdbcAtsPersonalData atsPersonalData(JdbcClient jdbc) {
    return new JdbcAtsPersonalData(jdbc);
  }
}
