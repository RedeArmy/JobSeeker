package com.usac.jobseeker.cv.infrastructure.config;

import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.application.support.ProfileChange;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AccountDeletionsPort;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AnonymizeExpiredAccount;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AnonymizeExpiredAccountDeletionsService;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AnonymizeExpiredAccountDeletionsUseCase;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataService;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataUseCase;
import com.usac.jobseeker.cv.application.usecase.changeavailability.ChangeAvailabilityService;
import com.usac.jobseeker.cv.application.usecase.changeavailability.ChangeAvailabilityUseCase;
import com.usac.jobseeker.cv.application.usecase.changediscoverability.ChangeDiscoverabilityService;
import com.usac.jobseeker.cv.application.usecase.changediscoverability.ChangeDiscoverabilityUseCase;
import com.usac.jobseeker.cv.application.usecase.checkapplicationreadiness.CheckApplicationReadinessService;
import com.usac.jobseeker.cv.application.usecase.checkapplicationreadiness.CheckApplicationReadinessUseCase;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.DecideExperienceProposalService;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.DecideExperienceProposalUseCase;
import com.usac.jobseeker.cv.application.usecase.downloadmycv.DownloadMyCvService;
import com.usac.jobseeker.cv.application.usecase.downloadmycv.DownloadMyCvUseCase;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GenerateMyCvService;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GenerateMyCvUseCase;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesService;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesUseCase;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.GetCandidateIdentitiesService;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.GetCandidateIdentitiesUseCase;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.GetContactRestrictionsService;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.GetContactRestrictionsUseCase;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.RecruiterCompanyPort;
import com.usac.jobseeker.cv.application.usecase.getcurrentemployers.GetCurrentEmployersService;
import com.usac.jobseeker.cv.application.usecase.getcurrentemployers.GetCurrentEmployersUseCase;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.CompanyRegistryPort;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.GetHiddenRecruitingService;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.GetHiddenRecruitingUseCase;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.GetMyCandidateProfileService;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.GetMyCandidateProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.getmycv.GetMyCvService;
import com.usac.jobseeker.cv.application.usecase.getmycv.GetMyCvUseCase;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.GetMyProfessionalProfileService;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.GetMyProfessionalProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoService;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoUseCase;
import com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile.GetMyRecruiterProfileService;
import com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile.GetMyRecruiterProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotService;
import com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation.GetRecruiterPresentationService;
import com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation.GetRecruiterPresentationUseCase;
import com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion.GetSkillTaxonomyVersionService;
import com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion.GetSkillTaxonomyVersionUseCase;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilityService;
import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.HideReportedProfileService;
import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.HideReportedProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.ImportSkillTaxonomyService;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.ImportSkillTaxonomyUseCase;
import com.usac.jobseeker.cv.application.usecase.listrecruitertemplates.ListRecruiterTemplatesService;
import com.usac.jobseeker.cv.application.usecase.listrecruitertemplates.ListRecruiterTemplatesUseCase;
import com.usac.jobseeker.cv.application.usecase.manageavailabilityexclusions.AccountDirectoryPort;
import com.usac.jobseeker.cv.application.usecase.manageavailabilityexclusions.ManageAvailabilityExclusionsService;
import com.usac.jobseeker.cv.application.usecase.manageavailabilityexclusions.ManageAvailabilityExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managecertifications.ManageCertificationsService;
import com.usac.jobseeker.cv.application.usecase.managecertifications.ManageCertificationsUseCase;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.ManageCompanyExclusionsService;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.ManageCompanyExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.manageeducation.ManageEducationService;
import com.usac.jobseeker.cv.application.usecase.manageeducation.ManageEducationUseCase;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.EmployerDirectoryPort;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.ManageExperiencesService;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.ManageExperiencesUseCase;
import com.usac.jobseeker.cv.application.usecase.manageprojects.ManageProjectsService;
import com.usac.jobseeker.cv.application.usecase.manageprojects.ManageProjectsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.ManageRecruiterExclusionsService;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.ManageRecruiterExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesService;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesUseCase;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.PresignCvDownloadService;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.PresignCvDownloadUseCase;
import com.usac.jobseeker.cv.application.usecase.proposeexperience.ProposeExperienceService;
import com.usac.jobseeker.cv.application.usecase.proposeexperience.ProposeExperienceUseCase;
import com.usac.jobseeker.cv.application.usecase.reconcileorphancvfiles.OrphanReconciliationPolicy;
import com.usac.jobseeker.cv.application.usecase.reconcileorphancvfiles.ReconcileOrphanCvFilesService;
import com.usac.jobseeker.cv.application.usecase.reconcileorphancvfiles.ReconcileOrphanCvFilesUseCase;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsService;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsUseCase;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersService;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersUseCase;
import com.usac.jobseeker.cv.application.usecase.removeprofilephoto.RemoveProfilePhotoService;
import com.usac.jobseeker.cv.application.usecase.removeprofilephoto.RemoveProfilePhotoUseCase;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.RenderBrandedCvService;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.RenderBrandedCvUseCase;
import com.usac.jobseeker.cv.application.usecase.replacecandidatelanguages.ReplaceCandidateLanguagesService;
import com.usac.jobseeker.cv.application.usecase.replacecandidatelanguages.ReplaceCandidateLanguagesUseCase;
import com.usac.jobseeker.cv.application.usecase.replacecandidateskills.ReplaceCandidateSkillsService;
import com.usac.jobseeker.cv.application.usecase.replacecandidateskills.ReplaceCandidateSkillsUseCase;
import com.usac.jobseeker.cv.application.usecase.replaceworkauthorizations.ReplaceWorkAuthorizationsService;
import com.usac.jobseeker.cv.application.usecase.replaceworkauthorizations.ReplaceWorkAuthorizationsUseCase;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsService;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsUseCase;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileService;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.savecandidateprofile.SaveCandidateProfileService;
import com.usac.jobseeker.cv.application.usecase.savecandidateprofile.SaveCandidateProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.savegeneratedcv.SaveGeneratedCvService;
import com.usac.jobseeker.cv.application.usecase.savegeneratedcv.SaveGeneratedCvUseCase;
import com.usac.jobseeker.cv.application.usecase.saveprofessionalprofile.CandidateCapabilityPort;
import com.usac.jobseeker.cv.application.usecase.saveprofessionalprofile.SaveProfessionalProfileService;
import com.usac.jobseeker.cv.application.usecase.saveprofessionalprofile.SaveProfessionalProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileService;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.uploadcv.CvFilePolicy;
import com.usac.jobseeker.cv.application.usecase.uploadcv.CvFileSources;
import com.usac.jobseeker.cv.application.usecase.uploadcv.UploadCvService;
import com.usac.jobseeker.cv.application.usecase.uploadcv.UploadCvUseCase;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.ProfilePhotoPolicy;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.ProfilePhotoSources;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.UploadProfilePhotoService;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.UploadProfilePhotoUseCase;
import com.usac.jobseeker.cv.infrastructure.adapter.in.cli.SkillTaxonomyImportRunner;
import com.usac.jobseeker.cv.infrastructure.adapter.in.event.EmployerRelinkConsumer;
import com.usac.jobseeker.cv.infrastructure.adapter.in.event.ReportedProfileConsumer;
import com.usac.jobseeker.cv.infrastructure.adapter.in.event.SkillTaxonomyRelinkConsumer;
import com.usac.jobseeker.cv.infrastructure.adapter.in.scheduled.AccountAnonymizationJob;
import com.usac.jobseeker.cv.infrastructure.adapter.in.scheduled.OrphanCvReconciliationJob;
import com.usac.jobseeker.cv.infrastructure.adapter.out.esco.EscoZipTaxonomySource;
import com.usac.jobseeker.cv.infrastructure.adapter.out.image.ImageIoPhotoProcessor;
import com.usac.jobseeker.cv.infrastructure.adapter.out.pdf.ThymeleafPdfCvRenderer;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcAnonymizationRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcApplicantProfileReader;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcAvailabilityExclusionRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCandidateCollectionsRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCandidateIdentityReader;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCandidateProfileRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCandidateSkillLinksRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCertificationRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcContactExclusionRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCurrentEmployers;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCvFileRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcCvPersonalData;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcEducationRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcExperienceEmployerLinks;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcExperienceProposalRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcExperienceRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcProfessionalProfileRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcProfileCollectionsRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcProfileModerationRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcProfilePhotoRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcProjectRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcRecruiterProfileRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcRecruiterTemplateRepository;
import com.usac.jobseeker.cv.infrastructure.adapter.out.persistence.JdbcSkillTaxonomyRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Cablea los casos de uso de `cv` como beans: `application` no lleva estereotipos (ADR-0015). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({CvFileProperties.class, SkillTaxonomyProperties.class})
class CvConfiguration {

  @Bean
  JdbcProfessionalProfileRepository jdbcProfessionalProfileRepository(JdbcClient jdbc) {
    return new JdbcProfessionalProfileRepository(jdbc);
  }

  @Bean
  JdbcProfileCollectionsRepository jdbcProfileCollectionsRepository(JdbcClient jdbc) {
    return new JdbcProfileCollectionsRepository(jdbc);
  }

  // BR-ACCT-07 y 08: lo que el perfil de reclutador añade y lo que de él se puede mostrar.
  @Bean
  JdbcRecruiterProfileRepository jdbcRecruiterProfileRepository(JdbcClient jdbc) {
    return new JdbcRecruiterProfileRepository(jdbc);
  }

  @Bean
  SaveRecruiterProfileUseCase saveRecruiterProfileUseCase(
      JdbcRecruiterProfileRepository profiles,
      RecruiterCapabilityPort capabilities,
      UseCaseMetricsPort metrics) {
    return new SaveRecruiterProfileService(profiles, capabilities, metrics, Stamp.system());
  }

  @Bean
  GetMyRecruiterProfileUseCase getMyRecruiterProfileUseCase(
      JdbcRecruiterProfileRepository profiles, RecruiterCapabilityPort capabilities) {
    return new GetMyRecruiterProfileService(profiles, capabilities);
  }

  @Bean
  GetRecruiterPresentationUseCase getRecruiterPresentationUseCase(
      JdbcProfessionalProfileRepository professional,
      JdbcProfileCollectionsRepository collections,
      JdbcRecruiterProfileRepository recruiters,
      RecruiterCapabilityPort capabilities,
      GetMyProfilePhotoUseCase photos) {
    return new GetRecruiterPresentationService(
        professional, professional, collections, recruiters, capabilities, photos);
  }

  @Bean
  GetMyProfessionalProfileUseCase getMyProfessionalProfileUseCase(
      JdbcProfessionalProfileRepository repository,
      JdbcProfileCollectionsRepository collections,
      UseCaseMetricsPort metrics) {
    return new GetMyProfessionalProfileService(repository, collections, metrics);
  }

  // La bandeja la aporta `app` (ADR-0016) y el reloj de dominio es el del sistema en UTC; los
  // identificadores se generan aquí para que el caso de uso sea determinista en las pruebas.
  @Bean
  SaveProfessionalProfileUseCase saveProfessionalProfileUseCase(
      JdbcProfessionalProfileRepository repository,
      JdbcProfileCollectionsRepository collections,
      CandidateCapabilityPort capabilities,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new SaveProfessionalProfileService(
        repository, collections, capabilities, events, metrics, Stamp.system());
  }

  // Lo común a las cuatro colecciones (versión, evento, métrica y log) se construye una vez.
  @Bean
  ProfileChange profileChange(
      JdbcProfessionalProfileRepository repository,
      JdbcProfileCollectionsRepository collections,
      CandidateCapabilityPort capabilities,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new ProfileChange(
        repository, collections, capabilities, events, metrics, Stamp.system());
  }

  @Bean
  ManageExperiencesUseCase manageExperiencesUseCase(
      JdbcClient jdbc, ProfileChange change, EmployerDirectoryPort employers) {
    return new ManageExperiencesService(
        new JdbcExperienceRepository(jdbc), change, Clock.systemUTC(), employers);
  }

  @Bean
  GetCurrentEmployersUseCase getCurrentEmployersUseCase(JdbcClient jdbc) {
    return new GetCurrentEmployersService(new JdbcCurrentEmployers(jdbc), Clock.systemUTC());
  }

  @Bean
  RelinkExperienceEmployersUseCase relinkExperienceEmployersUseCase(
      JdbcClient jdbc, EmployerDirectoryPort employers, UseCaseMetricsPort metrics) {
    return new RelinkExperienceEmployersService(
        new JdbcExperienceEmployerLinks(jdbc), employers, metrics);
  }

  // ADR-0035 D4: dos eventos de `auth` obligan a re-enlazar los empleos ya declarados.
  @Bean
  EmployerRelinkConsumer employerRelinkOnAliasChange(
      RelinkExperienceEmployersUseCase relink, SkillTaxonomyProperties properties) {
    return new EmployerRelinkConsumer(
        "cv-relink-employers-on-alias",
        "company.aliases_changed",
        relink,
        properties.relinkBatchSize());
  }

  @Bean
  EmployerRelinkConsumer employerRelinkOnNewCompany(
      RelinkExperienceEmployersUseCase relink, SkillTaxonomyProperties properties) {
    return new EmployerRelinkConsumer(
        "cv-relink-employers-on-member",
        "company.member_joined",
        relink,
        properties.relinkBatchSize());
  }

  // ---- la experiencia propuesta al contratar (ADR-0035 D13) ----

  @Bean
  ProposeExperienceUseCase proposeExperienceUseCase(JdbcClient jdbc, FeatureFlagsPort flags) {
    return new ProposeExperienceService(
        new JdbcExperienceProposalRepository(jdbc), flags, Clock.systemUTC());
  }

  @Bean
  DecideExperienceProposalUseCase decideExperienceProposalUseCase(
      JdbcClient jdbc,
      GetMyProfessionalProfileUseCase profile,
      ManageExperiencesUseCase experiences) {
    return new DecideExperienceProposalService(
        new JdbcExperienceProposalRepository(jdbc), profile, experiences, Clock.systemUTC());
  }

  @Bean
  ManageEducationUseCase manageEducationUseCase(JdbcClient jdbc, ProfileChange change) {
    return new ManageEducationService(new JdbcEducationRepository(jdbc), change);
  }

  @Bean
  ManageCertificationsUseCase manageCertificationsUseCase(JdbcClient jdbc, ProfileChange change) {
    return new ManageCertificationsService(new JdbcCertificationRepository(jdbc), change);
  }

  @Bean
  ManageProjectsUseCase manageProjectsUseCase(JdbcClient jdbc, ProfileChange change) {
    return new ManageProjectsService(new JdbcProjectRepository(jdbc), change);
  }

  // ---- perfil de candidato (sub-paso 3 del diseño de cv) ----

  @Bean
  JdbcCandidateProfileRepository jdbcCandidateProfileRepository(JdbcClient jdbc) {
    return new JdbcCandidateProfileRepository(jdbc);
  }

  @Bean
  JdbcCandidateCollectionsRepository jdbcCandidateCollectionsRepository(JdbcClient jdbc) {
    return new JdbcCandidateCollectionsRepository(jdbc);
  }

  @Bean
  GetMyCandidateProfileUseCase getMyCandidateProfileUseCase(
      JdbcCandidateProfileRepository profiles,
      JdbcCandidateCollectionsRepository collections,
      CandidateCapabilityPort capabilities,
      UseCaseMetricsPort metrics) {
    return new GetMyCandidateProfileService(profiles, collections, capabilities, metrics);
  }

  @Bean
  SaveCandidateProfileUseCase saveCandidateProfileUseCase(
      JdbcCandidateProfileRepository profiles,
      JdbcCandidateCollectionsRepository collections,
      JdbcProfessionalProfileRepository professionalProfiles,
      CandidateCapabilityPort capabilities,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new SaveCandidateProfileService(
        profiles, collections, professionalProfiles, capabilities, events, metrics, Stamp.system());
  }

  // Lo común a los tres conjuntos (capacidad, versión, evento, métrica y log) se construye una vez.
  @Bean
  CandidateChange candidateChange(
      JdbcCandidateProfileRepository profiles,
      JdbcCandidateCollectionsRepository collections,
      CandidateCapabilityPort capabilities,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new CandidateChange(
        profiles, collections, capabilities, events, metrics, Stamp.system());
  }

  @Bean
  JdbcSkillTaxonomyRepository jdbcSkillTaxonomyRepository(JdbcClient jdbc) {
    return new JdbcSkillTaxonomyRepository(jdbc);
  }

  @Bean
  EscoZipTaxonomySource escoZipTaxonomySource(SkillTaxonomyProperties properties) {
    return new EscoZipTaxonomySource(
        java.util.Set.copyOf(properties.languages()), "taxonomy/local-skills.csv");
  }

  @Bean
  ImportSkillTaxonomyUseCase importSkillTaxonomyUseCase(
      EscoZipTaxonomySource source,
      JdbcSkillTaxonomyRepository store,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new ImportSkillTaxonomyService(source, store, events, metrics, Stamp.system());
  }

  // Solo en el perfil `taxonomy-import`, que es un comando y no el servidor; sin versión o archivos
  // el arranque falla y el proceso sale con un código distinto de cero.
  @Bean
  @Profile("taxonomy-import")
  SkillTaxonomyImportRunner skillTaxonomyImportRunner(
      ImportSkillTaxonomyUseCase importer,
      ConfigurableApplicationContext context,
      @Value("${jobseeker.cv.taxonomy.import.version}") String version,
      @Value("${jobseeker.cv.taxonomy.import.files}") String files) {
    return new SkillTaxonomyImportRunner(importer, context, version, files);
  }

  @Bean
  RelinkCandidateSkillsUseCase relinkCandidateSkillsUseCase(
      JdbcClient jdbc, ResolveSkillsUseCase resolveSkills, UseCaseMetricsPort metrics) {
    return new RelinkCandidateSkillsService(
        new JdbcCandidateSkillLinksRepository(jdbc), resolveSkills, metrics);
  }

  @Bean
  SkillTaxonomyRelinkConsumer skillTaxonomyRelinkConsumer(
      RelinkCandidateSkillsUseCase relink, SkillTaxonomyProperties properties) {
    return new SkillTaxonomyRelinkConsumer(relink, properties.relinkBatchSize());
  }

  @Bean
  GetSkillTaxonomyVersionUseCase getSkillTaxonomyVersionUseCase(
      JdbcSkillTaxonomyRepository repository) {
    return new GetSkillTaxonomyVersionService(repository);
  }

  @Bean
  ResolveSkillsUseCase resolveSkillsUseCase(
      JdbcSkillTaxonomyRepository taxonomy, UseCaseMetricsPort metrics) {
    return new ResolveSkillsService(taxonomy, metrics);
  }

  @Bean
  ReplaceCandidateSkillsUseCase replaceCandidateSkillsUseCase(
      JdbcCandidateCollectionsRepository store,
      CandidateChange change,
      ResolveSkillsUseCase resolveSkills) {
    return new ReplaceCandidateSkillsService(store, change, resolveSkills);
  }

  @Bean
  ReplaceCandidateLanguagesUseCase replaceCandidateLanguagesUseCase(
      JdbcCandidateCollectionsRepository store, CandidateChange change) {
    return new ReplaceCandidateLanguagesService(store, change);
  }

  @Bean
  ReplaceWorkAuthorizationsUseCase replaceWorkAuthorizationsUseCase(
      JdbcCandidateCollectionsRepository store, CandidateChange change) {
    return new ReplaceWorkAuthorizationsService(store, change);
  }

  // ---- descubribilidad, disponibilidad y lista de exclusión (sub-paso 4 del diseño de cv) ----

  // ---- exclusiones del descubrimiento (ADR-0035 §4) ----

  @Bean
  JdbcContactExclusionRepository jdbcContactExclusionRepository(JdbcClient jdbc) {
    return new JdbcContactExclusionRepository(jdbc);
  }

  @Bean
  ManageCompanyExclusionsUseCase manageCompanyExclusionsUseCase(
      JdbcContactExclusionRepository exclusions,
      CandidateChange change,
      CompanyRegistryPort registry,
      FeatureFlagsPort flags) {
    return new ManageCompanyExclusionsService(
        exclusions, change, registry, flags, Clock.systemUTC());
  }

  @Bean
  ManageRecruiterExclusionsUseCase manageRecruiterExclusionsUseCase(
      JdbcContactExclusionRepository exclusions,
      RecruiterCapabilityPort recruiters,
      FeatureFlagsPort flags) {
    return new ManageRecruiterExclusionsService(exclusions, recruiters, flags, Clock.systemUTC());
  }

  @Bean
  GetContactRestrictionsUseCase getContactRestrictionsUseCase(
      JdbcContactExclusionRepository restrictions,
      RecruiterCompanyPort companies,
      FeatureFlagsPort flags) {
    return new GetContactRestrictionsService(restrictions, companies, flags, Clock.systemUTC());
  }

  @Bean
  GetCandidateIdentitiesUseCase getCandidateIdentitiesUseCase(
      JdbcClient jdbc, FeatureFlagsPort flags) {
    return new GetCandidateIdentitiesService(new JdbcCandidateIdentityReader(jdbc), flags);
  }

  @Bean
  GetHiddenRecruitingUseCase getHiddenRecruitingUseCase(
      JdbcContactExclusionRepository lists,
      CompanyRegistryPort registry,
      GetCurrentEmployersUseCase employers,
      FeatureFlagsPort flags) {
    return new GetHiddenRecruitingService(lists, registry, employers, flags);
  }

  @Bean
  JdbcAvailabilityExclusionRepository jdbcAvailabilityExclusionRepository(JdbcClient jdbc) {
    return new JdbcAvailabilityExclusionRepository(jdbc);
  }

  @Bean
  ChangeDiscoverabilityUseCase changeDiscoverabilityUseCase(
      JdbcCandidateProfileRepository store, CandidateChange change) {
    return new ChangeDiscoverabilityService(store, change);
  }

  @Bean
  ChangeAvailabilityUseCase changeAvailabilityUseCase(
      JdbcCandidateProfileRepository store, CandidateChange change) {
    return new ChangeAvailabilityService(store, change);
  }

  @Bean
  ManageAvailabilityExclusionsUseCase manageAvailabilityExclusionsUseCase(
      JdbcAvailabilityExclusionRepository exclusions,
      AccountDirectoryPort directory,
      CandidateChange change,
      UseCaseMetricsPort metrics) {
    return new ManageAvailabilityExclusionsService(
        exclusions, directory, change, Stamp.system(), metrics);
  }

  // Un solo bean con las dos interfaces (individual y por lotes): dos instancias del mismo servicio
  // darían dos candidatos para cada tipo (TD-039).
  @Bean
  GetVisibleAvailabilityService getVisibleAvailabilityService(
      JdbcCandidateProfileRepository profiles, JdbcAvailabilityExclusionRepository exclusions) {
    return new GetVisibleAvailabilityService(profiles, exclusions);
  }

  // ---- lectura para otros módulos (sub-paso 5 del diseño de cv) ----

  // Un solo bean con las dos interfaces (individual y por lotes), por la misma razón (TD-039).
  @Bean
  GetProfileSnapshotService getProfileSnapshotService(
      CandidateCapabilityPort capabilities,
      JdbcProfessionalProfileRepository professionals,
      JdbcProfileCollectionsRepository professionalCollections,
      JdbcCandidateProfileRepository candidates,
      JdbcCandidateCollectionsRepository candidateCollections,
      JdbcProfileModerationRepository moderation,
      UseCaseMetricsPort metrics) {
    return new GetProfileSnapshotService(
        capabilities,
        professionals,
        professionalCollections,
        candidates,
        candidateCollections,
        moderation,
        metrics);
  }

  // TD-087: un operador retiró el perfil tras una denuncia; deja de ser descubrible.
  @Bean
  JdbcProfileModerationRepository jdbcProfileModerationRepository(JdbcClient jdbc) {
    return new JdbcProfileModerationRepository(jdbc);
  }

  @Bean
  HideReportedProfileUseCase hideReportedProfileUseCase(
      JdbcProfileModerationRepository moderation,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new HideReportedProfileService(
        moderation, events, metrics, UUID::randomUUID, Clock.systemUTC());
  }

  // TD-089: el camino de vuelta de un retiro, solo para operadores y auditado.
  @Bean
  RestoreReportedProfileUseCase restoreReportedProfileUseCase(
      OperatorPolicyPort operators,
      JdbcProfileModerationRepository moderation,
      DomainEventPublisherPort events,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    return new RestoreReportedProfileService(
        operators, moderation, events, audit, metrics, UUID::randomUUID);
  }

  @Bean
  ReportedProfileConsumer reportedProfileConsumer(HideReportedProfileUseCase hide) {
    return new ReportedProfileConsumer(hide);
  }

  // ---- anonimización (sub-paso 6 del diseño de cv) ----

  @Bean
  JdbcAnonymizationRepository jdbcAnonymizationRepository(JdbcClient jdbc) {
    return new JdbcAnonymizationRepository(jdbc);
  }

  @Bean
  AnonymizeProfileDataUseCase anonymizeProfileDataUseCase(
      JdbcAnonymizationRepository store,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new AnonymizeProfileDataService(store, events, metrics, Stamp.system());
  }

  // ---- lote de anonimización (tdd/account-lifecycle.md) ----

  @Bean
  AnonymizeExpiredAccount anonymizeExpiredAccount(
      AccountDeletionsPort accounts, AnonymizeProfileDataUseCase anonymize) {
    return new AnonymizeExpiredAccount(accounts, anonymize);
  }

  @Bean
  AnonymizeExpiredAccountDeletionsUseCase anonymizeExpiredAccountDeletionsUseCase(
      AccountDeletionsPort accounts,
      AnonymizeExpiredAccount step,
      UseCaseMetricsPort metrics,
      CvFileProperties properties) {
    return new AnonymizeExpiredAccountDeletionsService(
        accounts, step, metrics, properties.accountAnonymizationBatchSize());
  }

  @Bean
  AccountAnonymizationJob accountAnonymizationJob(
      AnonymizeExpiredAccountDeletionsUseCase anonymize) {
    return new AccountAnonymizationJob(anonymize);
  }

  // ---- CV (sub-paso 7 del diseño de cv, ADR-0021) ----

  @Bean
  JdbcCvFileRepository jdbcCvFileRepository(JdbcClient jdbc) {
    return new JdbcCvFileRepository(jdbc);
  }

  @Bean
  CvFilePolicy cvFilePolicy(CvFileProperties properties) {
    return new CvFilePolicy(properties.cvMaxSize().toBytes(), properties.cvMaxVersions());
  }

  // TD-044: la subida solo abre una transacción corta para registrar la versión.
  @Bean
  CvFileSources cvFileSources(
      JdbcCandidateProfileRepository profiles,
      JdbcCvFileRepository files,
      ObjectStoragePort storage,
      MalwareScanPort scanner,
      PlatformTransactionManager transactions) {
    return new CvFileSources(
        profiles, files, storage, scanner, new TransactionTemplate(transactions));
  }

  @Bean
  UploadCvUseCase uploadCvUseCase(
      CandidateChange change,
      CvFileSources sources,
      CvFilePolicy policy,
      UseCaseMetricsPort metrics) {
    return new UploadCvService(change, sources, policy, metrics, Stamp.system());
  }

  // BR-CVGEN-05: el CV propio generado; el tamaño máximo del PDF es el de un CV subido.
  @Bean
  ThymeleafPdfCvRenderer cvPdfRenderer(CvFileProperties properties) {
    return new ThymeleafPdfCvRenderer((int) properties.cvMaxSize().toBytes());
  }

  @Bean
  GenerateMyCvUseCase generateMyCvUseCase(
      CandidateCapabilityPort capabilities,
      JdbcProfessionalProfileRepository professionals,
      JdbcProfileCollectionsRepository collections,
      JdbcCandidateProfileRepository candidates,
      JdbcCandidateCollectionsRepository candidateCollections,
      ThymeleafPdfCvRenderer renderer,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    return new GenerateMyCvService(
        capabilities,
        professionals,
        collections,
        candidates,
        candidateCollections,
        renderer,
        flags,
        metrics);
  }

  @Bean
  SaveGeneratedCvUseCase saveGeneratedCvUseCase(
      GenerateMyCvUseCase generate, UploadCvUseCase upload) {
    return new SaveGeneratedCvService(generate, upload);
  }

  // BR-CVGEN-01 a 04: las plantillas de marca y el CV de marca que `ats` pide.
  @Bean
  JdbcRecruiterTemplateRepository jdbcRecruiterTemplateRepository(JdbcClient jdbc) {
    return new JdbcRecruiterTemplateRepository(jdbc);
  }

  @Bean
  ManageRecruiterTemplatesUseCase manageRecruiterTemplatesUseCase(
      JdbcRecruiterTemplateRepository templates,
      RecruiterCapabilityPort capabilities,
      MalwareScanPort scanner,
      ImageIoPhotoProcessor processor,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics,
      CvFileProperties properties,
      PlatformTransactionManager transactions) {
    return new ManageRecruiterTemplatesService(
        templates,
        capabilities,
        scanner,
        processor,
        flags,
        metrics,
        Stamp.system(),
        new TransactionTemplate(transactions),
        properties.photoMaxSize().toBytes());
  }

  @Bean
  ListRecruiterTemplatesUseCase listRecruiterTemplatesUseCase(
      JdbcRecruiterTemplateRepository templates,
      RecruiterCapabilityPort capabilities,
      FeatureFlagsPort flags) {
    return new ListRecruiterTemplatesService(templates, capabilities, flags);
  }

  @Bean
  RenderBrandedCvUseCase renderBrandedCvUseCase(
      RecruiterCapabilityPort capabilities,
      JdbcRecruiterTemplateRepository templates,
      JdbcProfessionalProfileRepository professionals,
      JdbcProfileCollectionsRepository collections,
      JdbcCandidateProfileRepository candidates,
      JdbcCandidateCollectionsRepository candidateCollections,
      ThymeleafPdfCvRenderer renderer,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    return new RenderBrandedCvService(
        capabilities,
        templates,
        professionals,
        collections,
        candidates,
        candidateCollections,
        templates,
        renderer,
        flags,
        metrics,
        Stamp.system());
  }

  // Interna para `ats`: firma la versión con que se postuló, tras autorizar (ADR-0021 §3).
  @Bean
  PresignCvDownloadUseCase presignCvDownloadUseCase(
      JdbcCvFileRepository files, ObjectStoragePort storage, UseCaseMetricsPort metrics) {
    return new PresignCvDownloadService(files, storage, metrics);
  }

  // Interna para `ats`, solo tras autorizar al reclutador (REQ-C-07, TDD de `ats` §5).
  @Bean
  GetApplicantProfilesUseCase getApplicantProfilesUseCase(
      JdbcClient jdbc, UseCaseMetricsPort metrics) {
    return new GetApplicantProfilesService(new JdbcApplicantProfileReader(jdbc), metrics);
  }

  // Interna para `ats` (BR-CAND-01, `tdd/ats-tracker-modules.md` §5).
  @Bean
  CheckApplicationReadinessUseCase checkApplicationReadinessUseCase(
      JdbcProfessionalProfileRepository professionals,
      JdbcCandidateProfileRepository candidates,
      JdbcCvFileRepository files,
      UseCaseMetricsPort metrics) {
    return new CheckApplicationReadinessService(professionals, candidates, files, metrics);
  }

  @Bean
  GetMyCvUseCase getMyCvUseCase(
      CandidateChange change,
      JdbcCandidateProfileRepository profiles,
      JdbcCvFileRepository files,
      CvFilePolicy policy,
      UseCaseMetricsPort metrics) {
    return new GetMyCvService(change, profiles, files, policy, metrics);
  }

  @Bean
  DownloadMyCvUseCase downloadMyCvUseCase(
      CandidateChange change,
      JdbcCandidateProfileRepository profiles,
      JdbcCvFileRepository files,
      ObjectStoragePort storage,
      UseCaseMetricsPort metrics) {
    return new DownloadMyCvService(change, profiles, files, storage, metrics);
  }

  // ---- reconciliación de CV huérfanos (TD-041) ----

  @Bean
  ReconcileOrphanCvFilesUseCase reconcileOrphanCvFilesUseCase(
      ObjectStoragePort storage,
      JdbcCvFileRepository files,
      CvFileProperties properties,
      UseCaseMetricsPort metrics) {
    return new ReconcileOrphanCvFilesService(
        storage,
        files,
        new OrphanReconciliationPolicy(
            properties.orphanGrace(),
            properties.orphanPageSize(),
            properties.orphanScanLimit(),
            properties.orphanDeleteLimit()),
        metrics,
        Clock.systemUTC());
  }

  @Bean
  OrphanCvReconciliationJob orphanCvReconciliationJob(ReconcileOrphanCvFilesUseCase reconcile) {
    return new OrphanCvReconciliationJob(reconcile);
  }

  // ---- foto de perfil (sub-paso 8 del diseño de cv, ADR-0021) ----

  @Bean
  JdbcProfilePhotoRepository jdbcProfilePhotoRepository(JdbcClient jdbc) {
    return new JdbcProfilePhotoRepository(jdbc);
  }

  @Bean
  ImageIoPhotoProcessor imageIoPhotoProcessor(CvFileProperties properties) {
    return new ImageIoPhotoProcessor(properties.photoMaxSide(), properties.photoMaxPixels());
  }

  // TD-044: como el CV, solo el cambio de foto va en una transacción corta.
  @Bean
  ProfilePhotoSources profilePhotoSources(
      JdbcProfilePhotoRepository photos,
      ObjectStoragePort storage,
      MalwareScanPort scanner,
      ImageIoPhotoProcessor processor,
      PlatformTransactionManager transactions) {
    return new ProfilePhotoSources(
        photos, storage, scanner, processor, new TransactionTemplate(transactions));
  }

  @Bean
  UploadProfilePhotoUseCase uploadProfilePhotoUseCase(
      ProfilePhotoSources sources,
      CvFileProperties properties,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new UploadProfilePhotoService(
        sources,
        new ProfilePhotoPolicy(properties.photoMaxSize().toBytes()),
        events,
        metrics,
        Stamp.system());
  }

  @Bean
  RemoveProfilePhotoUseCase removeProfilePhotoUseCase(
      JdbcProfilePhotoRepository photos,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics) {
    return new RemoveProfilePhotoService(photos, events, metrics, Stamp.system());
  }

  @Bean
  GetMyProfilePhotoUseCase getMyProfilePhotoUseCase(
      JdbcProfilePhotoRepository photos, ObjectStoragePort storage, UseCaseMetricsPort metrics) {
    return new GetMyProfilePhotoService(photos, storage, metrics);
  }

  @Bean
  JdbcCvPersonalData cvPersonalData(JdbcClient jdbc, ObjectStoragePort storage) {
    return new JdbcCvPersonalData(jdbc, storage);
  }
}
