package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsResult;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.RequirementType;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.SalaryRange;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Las pantallas de vacantes solo traducen: etiquetas, paginación y cuándo se ofrece postular. */
class JobScreenControllerTest {

  private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
  private static final UUID KEY = UUID.randomUUID();

  private static final JobScreenController.SearchForm NOTHING =
      new JobScreenController.SearchForm("", null, "", null, "", null, null);

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<ListJobPostingsQuery> queries = new ArrayList<>();
  private final List<SearchJobPostingsQuery> searches = new ArrayList<>();
  private JobStatus status = JobStatus.PUBLISHED;
  private boolean accepting = true;
  private boolean owner;
  private long total = 1;

  private JobPosting posting() {
    JobPosting draft =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            new AccountId(UUID.randomUUID()),
            JobDetails.of(
                "Backend",
                "Línea 1\nLínea 2",
                WorkModality.REMOTE,
                "GT",
                new BigDecimal("3000.00"),
                null,
                "USD",
                SalaryPeriod.MONTH),
            NOW);
    if (status == JobStatus.DRAFT) {
      return draft;
    }
    JobPosting published = draft.transition(JobStatus.PUBLISHED, Initiator.OWNER, true, NOW);
    // El dominio solo deja pausar una publicada (BR-JOB-10); la pausa se conserva al cerrar.
    JobPosting shaped = published.withAcceptingApplications(accepting, NOW);
    return status == JobStatus.CLOSED
        ? shaped.transition(JobStatus.CLOSED, Initiator.OWNER, true, NOW)
        : shaped;
  }

  private final JobScreenController controller =
      new JobScreenController(
          query -> {
            queries.add(query);
            return new JobPostingPage(
                List.of(posting()),
                query.page(),
                query.size(),
                total,
                query.scope() == ListJobPostingsQuery.Scope.MINE);
          },
          query ->
              new JobPostingView(
                  posting(),
                  List.of(
                      new JobRequirement(
                          RequirementType.SKILL, true, "Java", 3, null, null, null, null),
                      new JobRequirement(
                          RequirementType.EDUCATION,
                          false,
                          null,
                          null,
                          EducationLevel.BACHELOR,
                          null,
                          null,
                          null),
                      new JobRequirement(
                          RequirementType.EXPERIENCE_YEARS, false, null, null, null, 2, null, null),
                      new JobRequirement(
                          RequirementType.LANGUAGE,
                          false,
                          null,
                          null,
                          null,
                          null,
                          "inglés",
                          LanguageProficiency.B2)),
                  owner),
          query -> {
            searches.add(query);
            return new SearchJobPostingsResult(
                new JobPostingPage(List.of(posting()), query.page(), query.size(), total, false),
                false);
          },
          () -> KEY);

  @SuppressWarnings("unchecked")
  private static List<JobScreenController.Row> rows(ExtendedModelMap model) {
    return (List<JobScreenController.Row>) model.get("jobs");
  }

  @Test
  void theOpenListingShowsSpanishLabelsAndPagesForward() {
    total = 45;
    var model = new ExtendedModelMap();

    assertThat(controller.open(principal, "1", NOTHING, model)).isEqualTo("job/postings");

    assertThat(queries.get(0).scope()).isEqualTo(ListJobPostingsQuery.Scope.OPEN);
    assertThat(queries.get(0).page()).isEqualTo(1);
    assertThat(rows(model))
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.modality()).isEqualTo("Remoto");
              assertThat(r.salary()).isEqualTo("desde 3000 USD al mes");
              assertThat(r.status()).isEqualTo("Publicada");
              assertThat(r.publishedOn()).isEqualTo("2026-11-28");
              assertThat(r.paused()).isFalse();
            });
    assertThat(model)
        .containsEntry("previousLink", "/app/jobs?page=0")
        .containsEntry("nextLink", "/app/jobs?page=2");
  }

  @Test
  void theLastPageHasNoNextAndAnUnreadablePageIsTheFirst() {
    total = 20;
    var model = new ExtendedModelMap();

    controller.open(principal, "x", NOTHING, model);

    assertThat(queries.get(0).page()).isZero();
    assertThat(model.get("previous")).isNull();
    assertThat(model.get("next")).isNull();
    controller.open(principal, "-4", NOTHING, new ExtendedModelMap());
    controller.open(principal, null, NOTHING, new ExtendedModelMap());
    assertThat(queries).extracting(ListJobPostingsQuery::page).containsExactly(0, 0, 0);
  }

  @Test
  void theOwnListingMarksDraftsAndPauses() {
    status = JobStatus.DRAFT;
    var drafts = new ExtendedModelMap();
    assertThat(controller.mine(principal, null, drafts)).isEqualTo("job/mine");
    status = JobStatus.PUBLISHED;
    accepting = false;
    var paused = new ExtendedModelMap();
    controller.mine(principal, null, paused);

    assertThat(queries.get(0).scope()).isEqualTo(ListJobPostingsQuery.Scope.MINE);
    assertThat(rows(drafts))
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.draft()).isTrue();
              assertThat(r.status()).isEqualTo("Borrador");
              assertThat(r.paused()).isFalse();
            });
    assertThat(rows(paused)).singleElement().satisfies(r -> assertThat(r.paused()).isTrue());
  }

  // BR-JOB-10: una cerrada que se había pausado se muestra cerrada, no en pausa.
  @Test
  void aClosedPostingThatWasPausedReadsClosedNotPaused() {
    status = JobStatus.CLOSED;
    accepting = false;
    var model = new ExtendedModelMap();

    controller.open(principal, null, NOTHING, model);

    assertThat(rows(model))
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.closed()).isTrue();
              assertThat(r.paused()).isFalse();
            });
  }

  @Test
  void aCandidateIsOfferedToApplyOnlyToAPublishedPostingThatAccepts() {
    var model = new ExtendedModelMap();

    assertThat(controller.posting(principal, UUID.randomUUID().toString(), model))
        .isEqualTo("job/posting");

    assertThat(model).containsEntry("applyKey", KEY.toString());
    @SuppressWarnings("unchecked")
    var requirements = (List<String>) model.get("requirements");
    assertThat(requirements)
        .containsExactly(
            "Java (nivel 3 de 4 como mínimo) · obligatorio",
            "Formación: Licenciatura o grado",
            "2 años de experiencia como mínimo",
            "Idioma: inglés (B2 o más)");
    var detail = (JobScreenController.Detail) model.get("job");
    assertThat(detail.description()).isEqualTo("Línea 1\nLínea 2");
    assertThat(detail.owner()).isFalse();
  }

  @Test
  void noApplyFormOnAPausedOrClosedPostingNorForItsOwner() {
    String id = UUID.randomUUID().toString();
    accepting = false;
    var paused = new ExtendedModelMap();
    controller.posting(principal, id, paused);
    accepting = true;
    status = JobStatus.CLOSED;
    var closed = new ExtendedModelMap();
    controller.posting(principal, id, closed);
    status = JobStatus.PUBLISHED;
    owner = true;
    var own = new ExtendedModelMap();
    controller.posting(principal, id, own);

    assertThat(paused.get("applyKey")).isNull();
    assertThat(((JobScreenController.Detail) paused.get("job")).paused()).isTrue();
    assertThat(closed.get("applyKey")).isNull();
    assertThat(((JobScreenController.Detail) closed.get("job")).closed()).isTrue();
    assertThat(own.get("applyKey")).isNull();
    assertThat(((JobScreenController.Detail) own.get("job")).owner()).isTrue();
  }

  @Test
  void anIdThatIsNotAUuidDoesNotExistAndErrorsHaveTheirViews() {
    var model = new ExtendedModelMap();

    assertThatThrownBy(() -> controller.posting(principal, "x", model))
        .isInstanceOf(NotFoundException.class);
    assertThat(controller.notFound()).isEqualTo("job/not-found");
    assertThat(controller.forbidden()).isEqualTo("job/forbidden");
  }

  @Test
  void everySalaryShapeAndRequirementWithoutDetailReads() {
    assertThat(JobLabels.salary(null)).isNull();
    assertThat(
            JobLabels.salary(
                new SalaryRange(
                    new BigDecimal("3000"), new BigDecimal("4500.50"), "USD", SalaryPeriod.YEAR)))
        .isEqualTo("3000 – 4500.5 USD al año");
    assertThat(
            JobLabels.salary(
                new SalaryRange(null, new BigDecimal("900"), "GTQ", SalaryPeriod.MONTH)))
        .isEqualTo("hasta 900 GTQ al mes");
    assertThat(
            JobLabels.requirement(
                new JobRequirement(
                    RequirementType.SKILL, false, "SQL", null, null, null, null, null)))
        .isEqualTo("SQL");
    assertThat(JobLabels.modality(null)).isNull();
    assertThat(JobLabels.day(null)).isNull();
    for (EducationLevel level : EducationLevel.values()) {
      assertThat(JobLabels.education(level)).isNotBlank();
    }
    for (JobStatus s : JobStatus.values()) {
      assertThat(JobLabels.status(s)).isNotBlank();
    }
  }

  @Test
  void theCreationFormNeedsTheRecruiterCapabilityAndOffersTheOptions() {
    var model = new ExtendedModelMap();

    assertThat(controller.createForm(principal, model)).isEqualTo("job/new");

    assertThat(queries.get(0).scope()).isEqualTo(ListJobPostingsQuery.Scope.MINE);
    assertThat(model).containsKeys("modalities", "periods", "educationLevels", "proficiencies");
  }

  @Test
  void aSearchPassesWhatWasWrittenAndItsLinksRepeatIt() {
    total = 45;
    var form =
        new JobScreenController.SearchForm(
            "java & sql", WorkModality.REMOTE, "GT", null, "USD", null, true);
    var model = new ExtendedModelMap();

    assertThat(controller.open(principal, "1", form, model)).isEqualTo("job/postings");

    assertThat(queries).isEmpty();
    assertThat(searches)
        .singleElement()
        .satisfies(
            q -> {
              assertThat(q.text()).isEqualTo("java & sql");
              assertThat(q.onlyOpen()).isTrue();
              assertThat(q.page()).isEqualTo(1);
            });
    assertThat(model).containsEntry("searching", true);
    assertThat((String) model.get("nextLink"))
        .startsWith("/app/jobs?q=java%20%26%20sql&modality=REMOTE&country=GT")
        .endsWith("onlyOpen=true&page=2");
  }

  @Test
  void aCurrencyOrPeriodWithoutAnAmountIsNotASearchAndABadFilterIsExplained() {
    controller.open(
        principal,
        null,
        new JobScreenController.SearchForm(null, null, null, null, "USD", null, null),
        new ExtendedModelMap());
    assertThat(searches).isEmpty();

    var model = new ExtendedModelMap();
    assertThat(
            controller.invalidSearch(
                new ValidationFailedException(List.of(new FieldViolation("q", "TOO_LONG"))), model))
        .isEqualTo("job/postings");
    assertThat(model)
        .containsEntry(
            "errors",
            List.of("La búsqueda es demasiado larga o tiene caracteres que no se permiten."));
    assertThat(controller.unreadableSearch(model)).isEqualTo("job/postings");
  }
}
