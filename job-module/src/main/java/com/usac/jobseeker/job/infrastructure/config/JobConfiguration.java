package com.usac.jobseeker.job.infrastructure.config;

import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.CandidateNoticePort;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.HiddenPostingsPort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.OrphanedPostings;
import com.usac.jobseeker.job.application.support.PostingAccess;
import com.usac.jobseeker.job.application.support.PostingVisibility;
import com.usac.jobseeker.job.application.support.PublishingGate;
import com.usac.jobseeker.job.application.support.PublishingPolicy;
import com.usac.jobseeker.job.application.support.QuestionOrigins;
import com.usac.jobseeker.job.application.support.RecruiterBadgePort;
import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import com.usac.jobseeker.job.application.support.RecruiterStandingPort;
import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.application.support.SkillLinkPort;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings.ArchiveExpiredClosedJobPostingsService;
import com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings.ArchiveExpiredClosedJobPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingService;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingUseCase;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionService;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityService;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityUseCase;
import com.usac.jobseeker.job.application.usecase.closereportedjobposting.CloseReportedJobPostingService;
import com.usac.jobseeker.job.application.usecase.closereportedjobposting.CloseReportedJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingService;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.erasepersonalsavedquestions.ErasePersonalSavedQuestionsService;
import com.usac.jobseeker.job.application.usecase.erasepersonalsavedquestions.ErasePersonalSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.erasesavedjobsearches.EraseSavedJobSearchesService;
import com.usac.jobseeker.job.application.usecase.erasesavedjobsearches.EraseSavedJobSearchesUseCase;
import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsService;
import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsUseCase;
import com.usac.jobseeker.job.application.usecase.getapplicationgate.GetApplicationGateService;
import com.usac.jobseeker.job.application.usecase.getapplicationgate.GetApplicationGateUseCase;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsService;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.ColleaguePostingsPort;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.GetColleaguePostingsService;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.GetColleaguePostingsUseCase;
import com.usac.jobseeker.job.application.usecase.getcompanypostings.GetCompanyPostingsService;
import com.usac.jobseeker.job.application.usecase.getcompanypostings.GetCompanyPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesService;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesUseCase;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingService;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.getjobsignals.GetJobSignalsService;
import com.usac.jobseeker.job.application.usecase.getownedjobstate.GetOwnedJobStateService;
import com.usac.jobseeker.job.application.usecase.getownedjobstate.GetOwnedJobStateUseCase;
import com.usac.jobseeker.job.application.usecase.getpostingemployer.GetPostingEmployerUseCase;
import com.usac.jobseeker.job.application.usecase.getpostingsummaries.GetPostingSummariesService;
import com.usac.jobseeker.job.application.usecase.getpostingsummaries.GetPostingSummariesUseCase;
import com.usac.jobseeker.job.application.usecase.getrecontactscope.GetRecontactScopeService;
import com.usac.jobseeker.job.application.usecase.getrecontactscope.GetRecontactScopeUseCase;
import com.usac.jobseeker.job.application.usecase.getrecruiterprofile.GetRecruiterProfileService;
import com.usac.jobseeker.job.application.usecase.getrecruiterprofile.GetRecruiterProfileUseCase;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateService;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateUseCase;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsService;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsUseCase;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsService;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsService;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsUseCase;
import com.usac.jobseeker.job.application.usecase.listorphanedpostings.ListOrphanedPostingsService;
import com.usac.jobseeker.job.application.usecase.listorphanedpostings.ListOrphanedPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.listsavedjobsearches.ListSavedJobSearchesService;
import com.usac.jobseeker.job.application.usecase.listsavedjobsearches.ListSavedJobSearchesUseCase;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.ListSavedQuestionsService;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.ListSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions.ListScheduledJobPostingTransitionsService;
import com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions.ListScheduledJobPostingTransitionsUseCase;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsService;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsService;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesService;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesUseCase;
import com.usac.jobseeker.job.application.usecase.managejobrequirements.ManageJobRequirementsService;
import com.usac.jobseeker.job.application.usecase.managejobrequirements.ManageJobRequirementsUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesService;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.ManageSavedQuestionsService;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.ManageSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.ManageStandardQuestionsService;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.ManageStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany.MoveSavedQuestionsToCompanyService;
import com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany.MoveSavedQuestionsToCompanyUseCase;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormService;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormUseCase;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsService;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsService;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsUseCase;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationService;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationUseCase;
import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsService;
import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsUseCase;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionService;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSearchStorePort;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSemanticRankingPort;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsService;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.setacceptingapplications.SetAcceptingApplicationsService;
import com.usac.jobseeker.job.application.usecase.setacceptingapplications.SetAcceptingApplicationsUseCase;
import com.usac.jobseeker.job.application.usecase.setrecruitingstage.SetRecruitingStageService;
import com.usac.jobseeker.job.application.usecase.setrecruitingstage.SetRecruitingStageUseCase;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionFieldSuggestionPort;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkService;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkUseCase;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingService;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.updatejobposting.UpdateJobPostingService;
import com.usac.jobseeker.job.application.usecase.updatejobposting.UpdateJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityService;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityUseCase;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.OwnerAccountEventsConsumer;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.ReportedJobPostingConsumer;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.SavedQuestionsAccountEventsConsumer;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.SavedSearchesErasureConsumer;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.SkillTaxonomyRelinkConsumer;
import com.usac.jobseeker.job.infrastructure.adapter.in.scheduled.ArchiveClosedJobPostingsJob;
import com.usac.jobseeker.job.infrastructure.adapter.in.scheduled.ExecuteScheduledJobPostingTransitionsJob;
import com.usac.jobseeker.job.infrastructure.adapter.in.scheduled.RunSavedJobSearchAlertsJob;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcApplicationQuestionsRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcCandidateInvitationRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcColleaguePostings;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcEligibilityRulesRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcJobPersonalData;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcJobPostingRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcJobRequirementsRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcJobSearchRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcPostingEmployer;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcSavedJobSearchRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcSavedQuestionsRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcScheduledTransitionRepository;
import com.usac.jobseeker.job.infrastructure.adapter.out.persistence.JdbcStandardQuestionsRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Cablea los casos de uso de `job` como beans: `application` no lleva estereotipos (ADR-0015). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JobProperties.class)
class JobConfiguration {

  @Bean
  JdbcJobPostingRepository jdbcJobPostingRepository(JdbcClient jdbc) {
    return new JdbcJobPostingRepository(jdbc);
  }

  @Bean
  JdbcJobRequirementsRepository jdbcJobRequirementsRepository(JdbcClient jdbc) {
    return new JdbcJobRequirementsRepository(jdbc);
  }

  // La bandeja la aporta `app` (ADR-0016) y el reloj de dominio es el del sistema en UTC; los
  // identificadores se generan aquí para que el caso de uso sea determinista en las pruebas.
  // BR-JOB-26: quién gestiona una vacante, en un solo sitio.
  @Bean
  PostingAccess postingAccess(JdbcJobPostingRepository postings, SuccessionPort succession) {
    return new PostingAccess(postings, succession);
  }

  @Bean
  JobChange jobChange(
      JdbcJobPostingRepository postings,
      JdbcJobRequirementsRepository requirements,
      CapabilityPort capabilities,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      PostingAccess access) {
    return new JobChange(
        postings, requirements, capabilities, events, metrics, UUID::randomUUID, access);
  }

  // BR-JOB-06: el archivado automático; el plazo sale de la configuración y no del código.
  @Bean
  ArchiveExpiredClosedJobPostingsUseCase archiveExpiredClosedJobPostingsUseCase(
      JdbcJobPostingRepository postings, JobChange change, JobProperties properties) {
    JobProperties.Lifecycle lifecycle = properties.lifecycle();
    return new ArchiveExpiredClosedJobPostingsService(
        postings,
        change,
        Clock.systemUTC(),
        java.time.Duration.ofDays(lifecycle.archivalDelayDays()),
        lifecycle.archivalBatchSize());
  }

  @Bean
  ArchiveClosedJobPostingsJob archiveClosedJobPostingsJob(
      ArchiveExpiredClosedJobPostingsUseCase archive) {
    return new ArchiveClosedJobPostingsJob(archive);
  }

  // REQ-C-02: búsquedas guardadas con alerta.
  @Bean
  JdbcSavedJobSearchRepository jdbcSavedJobSearchRepository(JdbcClient jdbc) {
    return new JdbcSavedJobSearchRepository(jdbc);
  }

  @Bean
  ManageSavedJobSearchesUseCase manageSavedJobSearchesUseCase(
      CapabilityPort capabilities,
      JdbcSavedJobSearchRepository searches,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    return new ManageSavedJobSearchesService(
        capabilities, searches, flags, metrics, UUID::randomUUID, Clock.systemUTC());
  }

  @Bean
  ListSavedJobSearchesUseCase listSavedJobSearchesUseCase(
      CapabilityPort capabilities, JdbcSavedJobSearchRepository searches, FeatureFlagsPort flags) {
    return new ListSavedJobSearchesService(capabilities, searches, flags);
  }

  @Bean
  EraseSavedJobSearchesUseCase eraseSavedJobSearchesUseCase(
      JdbcSavedJobSearchRepository searches, UseCaseMetricsPort metrics) {
    return new EraseSavedJobSearchesService(searches, metrics);
  }

  @Bean
  SavedSearchesErasureConsumer savedSearchesErasureConsumer(EraseSavedJobSearchesUseCase erase) {
    return new SavedSearchesErasureConsumer(erase);
  }

  @Bean
  RunSavedJobSearchAlertsUseCase runSavedJobSearchAlertsUseCase(
      JdbcSavedJobSearchRepository searches,
      JobSearchStorePort search,
      JdbcJobPostingRepository postings,
      CapabilityPort capabilities,
      FeatureFlagsPort flags,
      CandidateFactsPort facts,
      HiddenPostingsPort hidden,
      CandidateNoticePort notices,
      UseCaseMetricsPort metrics) {
    return new RunSavedJobSearchAlertsService(
        searches,
        search,
        postings,
        new RunSavedJobSearchAlertsService.Effects(
            capabilities, flags, facts, hidden, notices, metrics),
        Clock.systemUTC(),
        200);
  }

  @Bean
  RunSavedJobSearchAlertsJob runSavedJobSearchAlertsJob(RunSavedJobSearchAlertsUseCase alerts) {
    return new RunSavedJobSearchAlertsJob(alerts);
  }

  // REQ-P-05: una denuncia atendida por un operador cierra la vacante.
  @Bean
  CloseReportedJobPostingUseCase closeReportedJobPostingUseCase(
      JdbcJobPostingRepository postings, JobChange change) {
    return new CloseReportedJobPostingService(postings, change, Clock.systemUTC());
  }

  @Bean
  ReportedJobPostingConsumer reportedJobPostingConsumer(CloseReportedJobPostingUseCase close) {
    return new ReportedJobPostingConsumer(close);
  }

  // BR-JOB-23 a 25: qué pasa con las vacantes de quien se va.
  @Bean
  ReassignOwnerPostingsUseCase reassignOwnerPostingsUseCase(
      JdbcJobPostingRepository postings, SuccessionPort succession, JobChange change) {
    return new ReassignOwnerPostingsService(
        new ReassignOwnerPostingsService.Stores(postings, postings),
        succession,
        change,
        Clock.systemUTC());
  }

  @Bean
  OwnerAccountEventsConsumer ownerAccountEventsConsumer(ReassignOwnerPostingsUseCase reassign) {
    return new OwnerAccountEventsConsumer(reassign);
  }

  // ---- vacantes sin gestor (BR-JOB-27) y alcance para volver a invitar (BR-VIS-09 y 10) ----

  @Bean
  OrphanedPostings orphanedPostings(JdbcJobPostingRepository postings, SuccessionPort succession) {
    return new OrphanedPostings(postings, succession);
  }

  @Bean
  ListOrphanedPostingsUseCase listOrphanedPostingsUseCase(
      OperatorPolicyPort operators, OrphanedPostings orphans) {
    return new ListOrphanedPostingsService(operators, orphans);
  }

  @Bean
  AssignOrphanedPostingUseCase assignOrphanedPostingUseCase(
      OperatorPolicyPort operators,
      OrphanedPostings orphans,
      JdbcJobPostingRepository postings,
      SuccessionPort succession,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new AssignOrphanedPostingService(
        operators,
        orphans,
        new AssignOrphanedPostingService.Effects(postings, succession, audit),
        metrics,
        Clock.systemUTC());
  }

  @Bean
  GetRecontactScopeUseCase getRecontactScopeUseCase(
      JdbcJobPostingRepository postings, PostingAccess access, SuccessionPort succession) {
    return new GetRecontactScopeService(postings, postings, access, succession);
  }

  @Bean
  CreateJobPostingUseCase createJobPostingUseCase(
      JdbcJobPostingRepository postings, JobChange change, SuccessionPort succession) {
    return new CreateJobPostingService(
        postings, change, Clock.systemUTC(), UUID::randomUUID, postings, succession);
  }

  @Bean
  UpdateJobPostingUseCase updateJobPostingUseCase(JobChange change) {
    return new UpdateJobPostingService(change, Clock.systemUTC());
  }

  @Bean
  GetPostingEmployerUseCase getPostingEmployerUseCase(JdbcClient jdbc) {
    return new JdbcPostingEmployer(jdbc);
  }

  @Bean
  GetCompanyPostingsUseCase getCompanyPostingsUseCase(
      ColleaguePostingsPort.Companies companies, JdbcClient jdbc) {
    return new GetCompanyPostingsService(companies, new JdbcColleaguePostings(jdbc));
  }

  @Bean
  GetColleaguePostingsUseCase getColleaguePostingsUseCase(
      ColleaguePostingsPort.Companies companies, JdbcClient jdbc) {
    return new GetColleaguePostingsService(companies, new JdbcColleaguePostings(jdbc));
  }

  @Bean
  PostingVisibility postingVisibility(
      JdbcJobPostingRepository postings, HiddenPostingsPort hidden) {
    return new PostingVisibility(postings, hidden);
  }

  @Bean
  GetJobPostingUseCase getJobPostingUseCase(
      JdbcJobPostingRepository postings,
      JdbcJobRequirementsRepository requirements,
      CapabilityPort capabilities,
      UseCaseMetricsPort metrics,
      PostingAccess access,
      ValidateJobEligibilityUseCase eligibility,
      PostingVisibility visibility) {
    return new GetJobPostingService(
        postings, requirements, capabilities, metrics, access, eligibility, visibility);
  }

  @Bean
  ListJobPostingsUseCase listJobPostingsUseCase(
      JdbcJobPostingRepository postings,
      CapabilityPort capabilities,
      UseCaseMetricsPort metrics,
      SuccessionPort succession,
      CandidateFactsPort facts,
      HiddenPostingsPort hidden) {
    return new ListJobPostingsService(postings, capabilities, metrics, succession, facts, hidden);
  }

  // ADR-0023: el umbral de trigramas es un valor inicial sin calibrar (TD-058).
  @Bean
  JdbcJobSearchRepository jobSearchRepository(
      JdbcClient jdbc, @Value("${jobseeker.job.search.typo-threshold:0.45}") double threshold) {
    return new JdbcJobSearchRepository(jdbc, threshold);
  }

  // La parte semántica la aporta `matching`; sin él, la búsqueda es solo por texto.
  @Bean
  SearchJobPostingsUseCase searchJobPostingsUseCase(
      JdbcJobSearchRepository search,
      JdbcJobPostingRepository postings,
      CapabilityPort capabilities,
      ObjectProvider<JobSemanticRankingPort> semantic,
      UseCaseMetricsPort metrics,
      CandidateFactsPort facts,
      HiddenPostingsPort hidden) {
    return new SearchJobPostingsService(
        search,
        postings,
        capabilities,
        semantic.getIfAvailable(() -> text -> Optional.empty()),
        metrics,
        facts,
        hidden);
  }

  // Reglas de elegibilidad (BR-ELIG-01 a 08) e invitación (BR-ELIG-10), TDD de job §6.
  @Bean
  JdbcEligibilityRulesRepository jdbcEligibilityRulesRepository(JdbcClient jdbc) {
    return new JdbcEligibilityRulesRepository(jdbc);
  }

  @Bean
  JdbcCandidateInvitationRepository jdbcCandidateInvitationRepository(JdbcClient jdbc) {
    return new JdbcCandidateInvitationRepository(jdbc);
  }

  @Bean
  ManageEligibilityRulesUseCase manageEligibilityRulesUseCase(
      JdbcEligibilityRulesRepository rules, JobChange change) {
    return new ManageEligibilityRulesService(rules, change, Clock.systemUTC());
  }

  @Bean
  GetEligibilityRulesUseCase getEligibilityRulesUseCase(
      JdbcEligibilityRulesRepository rules, JobChange change, UseCaseMetricsPort metrics) {
    return new GetEligibilityRulesService(rules, change, metrics);
  }

  // Preguntas de postulación (BR-APPQ-01 a 03 y 14), TDD de job §10.9. Configurarlas depende de
  // la bandera `application-questions` (ADR-0033); sin `app` (una prueba), todas apagadas.
  @Bean
  JdbcApplicationQuestionsRepository jdbcApplicationQuestionsRepository(JdbcClient jdbc) {
    return new JdbcApplicationQuestionsRepository(jdbc);
  }

  @Bean
  ManageApplicationQuestionsUseCase manageApplicationQuestionsUseCase(
      JdbcApplicationQuestionsRepository questions,
      QuestionOrigins origins,
      JobChange change,
      ObjectProvider<FeatureFlagsPort> flags) {
    return new ManageApplicationQuestionsService(
        questions,
        origins,
        change,
        flags.getIfAvailable(() -> FeatureFlagsPort.NONE),
        Clock.systemUTC());
  }

  @Bean
  GetApplicationQuestionsUseCase getApplicationQuestionsUseCase(
      JdbcApplicationQuestionsRepository questions,
      JobChange change,
      ObjectProvider<FeatureFlagsPort> flags,
      UseCaseMetricsPort metrics) {
    return new GetApplicationQuestionsService(
        questions, change, flags.getIfAvailable(() -> FeatureFlagsPort.NONE), metrics);
  }

  // BR-APPQ-05 y 13: el formulario del candidato, para `tracker` y para el envío en `ats`.
  @Bean
  PrefillApplicationFormUseCase prefillApplicationFormUseCase(
      JdbcJobPostingRepository postings,
      JdbcApplicationQuestionsRepository questions,
      JdbcEligibilityRulesRepository rules,
      JdbcCandidateInvitationRepository invitations,
      CandidateFactsPort facts,
      PostingVisibility visibility,
      ObjectProvider<FeatureFlagsPort> flags,
      UseCaseMetricsPort metrics) {
    return new PrefillApplicationFormService(
        postings,
        questions,
        new PrefillApplicationFormService.Eligibility(rules, invitations, facts, visibility),
        flags.getIfAvailable(() -> FeatureFlagsPort.NONE),
        metrics);
  }

  // BR-APPQ-04: `matching` aporta el puerto; sin él no hay sugerencia y configurar sigue igual.
  @Bean
  SuggestQuestionLinkUseCase suggestQuestionLinkUseCase(
      ObjectProvider<QuestionFieldSuggestionPort> suggestions,
      JobChange change,
      ObjectProvider<FeatureFlagsPort> flags,
      UseCaseMetricsPort metrics) {
    return new SuggestQuestionLinkService(
        suggestions.getIfAvailable(() -> QuestionFieldSuggestionPort.NONE),
        change,
        flags.getIfAvailable(() -> FeatureFlagsPort.NONE),
        metrics);
  }

  // De dónde viene cada copia y qué bolsa de guardadas ve cada cuenta (BR-APPQ-11 y 12).
  @Bean
  QuestionOrigins questionOrigins(
      JdbcStandardQuestionsRepository standard,
      JdbcSavedQuestionsRepository saved,
      SuccessionPort succession) {
    return new QuestionOrigins(standard, saved, succession);
  }

  // Las preguntas guardadas (BR-APPQ-12): de la empresa activa o personales, con el máximo por
  // bolsa de `jobseeker.job.questions.saved-limit`; siguen a su cuenta por los eventos de `auth`.
  @Bean
  JdbcSavedQuestionsRepository jdbcSavedQuestionsRepository(JdbcClient jdbc) {
    return new JdbcSavedQuestionsRepository(jdbc);
  }

  @Bean
  ListSavedQuestionsUseCase listSavedQuestionsUseCase(
      JdbcSavedQuestionsRepository saved,
      QuestionOrigins origins,
      JobChange change,
      ObjectProvider<FeatureFlagsPort> flags,
      UseCaseMetricsPort metrics,
      JobProperties properties) {
    return new ListSavedQuestionsService(
        saved,
        origins,
        change,
        flags.getIfAvailable(() -> FeatureFlagsPort.NONE),
        metrics,
        properties.questions().savedLimit());
  }

  @Bean
  ManageSavedQuestionsUseCase manageSavedQuestionsUseCase(
      JdbcSavedQuestionsRepository saved,
      QuestionOrigins origins,
      JobChange change,
      ObjectProvider<FeatureFlagsPort> flags,
      AuditPort audit,
      JobProperties properties) {
    return new ManageSavedQuestionsService(
        saved,
        origins,
        change,
        new ManageSavedQuestionsService.Effects(
            flags.getIfAvailable(() -> FeatureFlagsPort.NONE),
            audit,
            Clock.systemUTC(),
            UUID::randomUUID),
        properties.questions().savedLimit());
  }

  @Bean
  MoveSavedQuestionsToCompanyUseCase moveSavedQuestionsToCompanyUseCase(
      JdbcSavedQuestionsRepository saved, UseCaseMetricsPort metrics) {
    return new MoveSavedQuestionsToCompanyService(saved, metrics);
  }

  @Bean
  ErasePersonalSavedQuestionsUseCase erasePersonalSavedQuestionsUseCase(
      JdbcSavedQuestionsRepository saved, UseCaseMetricsPort metrics) {
    return new ErasePersonalSavedQuestionsService(saved, metrics);
  }

  @Bean
  SavedQuestionsAccountEventsConsumer savedQuestionsAccountEventsConsumer(
      MoveSavedQuestionsToCompanyUseCase move, ErasePersonalSavedQuestionsUseCase erase) {
    return new SavedQuestionsAccountEventsConsumer(move, erase);
  }

  // La bolsa estándar (BR-APPQ-10): la leen los reclutadores y la mantienen los operadores, que
  // también necesitan la bandera para escribir mientras la función se valida.
  @Bean
  JdbcStandardQuestionsRepository jdbcStandardQuestionsRepository(JdbcClient jdbc) {
    return new JdbcStandardQuestionsRepository(jdbc);
  }

  @Bean
  ListStandardQuestionsUseCase listStandardQuestionsUseCase(
      JdbcStandardQuestionsRepository standard, JobChange change, UseCaseMetricsPort metrics) {
    return new ListStandardQuestionsService(standard, change, metrics);
  }

  @Bean
  ManageStandardQuestionsUseCase manageStandardQuestionsUseCase(
      JdbcStandardQuestionsRepository standard,
      OperatorPolicyPort operators,
      ObjectProvider<FeatureFlagsPort> flags,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new ManageStandardQuestionsService(
        standard,
        new ManageStandardQuestionsService.Guards(
            operators, flags.getIfAvailable(() -> FeatureFlagsPort.NONE)),
        audit,
        metrics,
        Clock.systemUTC(),
        UUID::randomUUID);
  }

  @Bean
  ValidateJobEligibilityUseCase validateJobEligibilityUseCase(
      JdbcEligibilityRulesRepository rules,
      CandidateFactsPort facts,
      JdbcCandidateInvitationRepository invitations,
      UseCaseMetricsPort metrics) {
    return new ValidateJobEligibilityService(rules, facts, invitations, metrics);
  }

  // BR-ELIG-09 a 13: la invitación directa y lo que el reclutador ve antes de invitar.
  @Bean
  InviteCandidateUseCase eligibilityInviteCandidateUseCase(
      JdbcCandidateInvitationRepository invitations,
      JobChange change,
      CandidateNoticePort notices,
      AuditPort audit) {
    return new InviteCandidateService(
        invitations,
        change,
        new InviteCandidateService.Effects(notices, audit),
        Clock.systemUTC(),
        UUID::randomUUID);
  }

  @Bean
  RevokeInvitationUseCase eligibilityRevokeInvitationUseCase(
      JdbcCandidateInvitationRepository invitations, JobChange change, AuditPort audit) {
    return new RevokeInvitationService(invitations, change, audit, Clock.systemUTC());
  }

  @Bean
  ListJobInvitationsUseCase listJobInvitationsUseCase(
      JdbcCandidateInvitationRepository invitations, JobChange change) {
    return new ListJobInvitationsService(invitations, change);
  }

  @Bean
  ListMyEligibilityInvitationsUseCase listMyEligibilityInvitationsUseCase(
      JdbcCandidateInvitationRepository invitations,
      JdbcJobPostingRepository postings,
      UseCaseMetricsPort metrics) {
    return new ListMyEligibilityInvitationsService(invitations, postings, metrics);
  }

  @Bean
  CheckCandidatesEligibilityUseCase checkCandidatesEligibilityUseCase(
      JdbcEligibilityRulesRepository rules,
      CandidateFactsPort facts,
      JdbcCandidateInvitationRepository invitations,
      JobChange change) {
    return new CheckCandidatesEligibilityService(rules, facts, invitations, change);
  }

  @Bean
  ManageJobRequirementsUseCase manageJobRequirementsUseCase(
      JdbcJobRequirementsRepository requirements, JobChange change, SkillLinkPort skills) {
    return new ManageJobRequirementsService(requirements, change, skills, Clock.systemUTC());
  }

  @Bean
  RelinkJobRequirementsUseCase relinkJobRequirementsUseCase(
      JdbcJobRequirementsRepository requirements,
      SkillLinkPort skills,
      UseCaseMetricsPort metrics) {
    return new RelinkJobRequirementsService(requirements, skills, metrics);
  }

  @Bean
  SkillTaxonomyRelinkConsumer jobSkillTaxonomyRelinkConsumer(
      RelinkJobRequirementsUseCase relink,
      @Value("${jobseeker.job.taxonomy.relink-batch-size:500}") int batchSize) {
    return new SkillTaxonomyRelinkConsumer(relink, batchSize);
  }

  @Bean
  PublishingGate publishingGate(
      RecruiterStandingPort standings,
      JdbcJobPostingRepository postings,
      JobProperties properties) {
    JobProperties.Publishing limits = properties.publishing();
    return new PublishingGate(
        standings,
        postings,
        new PublishingPolicy(limits.unverifiedMaxPublished(), limits.verifiedMaxPublished()));
  }

  @Bean
  TransitionJobPostingUseCase transitionJobPostingUseCase(
      JobChange change,
      PublishingGate gate,
      AuditPort audit,
      ScheduledTransitionStorePort schedules) {
    return new TransitionJobPostingService(change, gate, Clock.systemUTC(), audit, schedules);
  }

  // BR-ACCT-08: el perfil público del reclutador, visible mientras tenga una vacante publicada.
  @Bean
  GetRecruiterProfileUseCase getRecruiterProfileUseCase(
      GetJobPostingUseCase postings,
      JdbcJobPostingRepository store,
      RecruiterCardPort cards,
      RecruiterBadgePort badges,
      FeatureFlagsPort flags) {
    return new GetRecruiterProfileService(postings, store, cards, badges, flags);
  }

  // BR-JOB-12 a 20 y 29: las transiciones programadas. Todo plazo sale de la configuración.
  @Bean
  JdbcScheduledTransitionRepository jdbcScheduledTransitionRepository(JdbcClient jdbc) {
    return new JdbcScheduledTransitionRepository(jdbc);
  }

  @Bean
  ScheduleJobPostingTransitionUseCase scheduleJobPostingTransitionUseCase(
      JobChange change,
      JdbcScheduledTransitionRepository schedules,
      FeatureFlagsPort flags,
      AuditPort audit,
      JobProperties properties) {
    return new ScheduleJobPostingTransitionService(
        change,
        schedules,
        flags,
        audit,
        Clock.systemUTC(),
        java.time.Duration.ofDays(properties.scheduling().horizonDays()),
        UUID::randomUUID);
  }

  @Bean
  CancelScheduledJobPostingTransitionUseCase cancelScheduledJobPostingTransitionUseCase(
      JobChange change,
      JdbcScheduledTransitionRepository schedules,
      FeatureFlagsPort flags,
      AuditPort audit) {
    return new CancelScheduledJobPostingTransitionService(
        change, schedules, flags, audit, Clock.systemUTC());
  }

  @Bean
  ListScheduledJobPostingTransitionsUseCase listScheduledJobPostingTransitionsUseCase(
      JobChange change, JdbcScheduledTransitionRepository schedules, FeatureFlagsPort flags) {
    return new ListScheduledJobPostingTransitionsService(change, schedules, flags);
  }

  @Bean
  ExecuteScheduledJobPostingTransitionsUseCase executeScheduledJobPostingTransitionsUseCase(
      JdbcScheduledTransitionRepository schedules,
      JdbcJobPostingRepository postings,
      JobChange change,
      PublishingGate gate,
      CapabilityPort capabilities,
      FeatureFlagsPort flags,
      SuccessionPort succession,
      AuditPort audit,
      JobProperties properties) {
    JobProperties.Scheduling scheduling = properties.scheduling();
    return new ExecuteScheduledJobPostingTransitionsService(
        schedules,
        postings,
        change,
        gate,
        capabilities,
        flags,
        succession,
        audit,
        Clock.systemUTC(),
        java.time.Duration.ofHours(scheduling.maxLatenessHours()),
        scheduling.batchSize());
  }

  @Bean
  ExecuteScheduledJobPostingTransitionsJob executeScheduledJobPostingTransitionsJob(
      ExecuteScheduledJobPostingTransitionsUseCase execute) {
    return new ExecuteScheduledJobPostingTransitionsJob(execute);
  }

  @Bean
  SetAcceptingApplicationsUseCase setAcceptingApplicationsUseCase(JobChange change) {
    return new SetAcceptingApplicationsService(change, Clock.systemUTC());
  }

  @Bean
  SetRecruitingStageUseCase setRecruitingStageUseCase(JobChange change) {
    return new SetRecruitingStageService(change, Clock.systemUTC());
  }

  // Interna para `tracker`: título y estado, también de las eliminadas (BR-JOB-09).
  @Bean
  GetPostingSummariesUseCase getPostingSummariesUseCase(
      JdbcJobPostingRepository postings, UseCaseMetricsPort metrics) {
    return new GetPostingSummariesService(postings, metrics);
  }

  // Interna para `ats`: si una cuenta puede postular (tdd/ats-tracker-modules.md §5).
  @Bean
  GetApplicationGateUseCase getApplicationGateUseCase(
      JdbcJobPostingRepository postings, UseCaseMetricsPort metrics, PostingVisibility visibility) {
    return new GetApplicationGateService(postings, metrics, visibility);
  }

  @Bean
  GetOwnedJobStateUseCase getOwnedJobStateUseCase(
      JdbcJobPostingRepository postings, UseCaseMetricsPort metrics, PostingAccess access) {
    return new GetOwnedJobStateService(postings, metrics, access);
  }

  // Un solo bean para la lectura individual y la de lotes: dos instancias darían a Spring dos
  // candidatos para cada interfaz (coding-standards §8.1).
  @Bean
  GetJobSignalsService getJobSignalsUseCase(
      JdbcJobPostingRepository postings,
      JdbcJobRequirementsRepository requirements,
      UseCaseMetricsPort metrics) {
    return new GetJobSignalsService(postings, requirements, metrics);
  }

  @Bean
  JdbcJobPersonalData jobPersonalData(JdbcClient jdbc) {
    return new JdbcJobPersonalData(jdbc);
  }
}
