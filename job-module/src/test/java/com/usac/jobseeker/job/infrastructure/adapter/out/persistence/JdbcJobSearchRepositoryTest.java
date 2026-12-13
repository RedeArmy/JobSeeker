package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSearchStorePort;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * La búsqueda contra PostgreSQL 17 (ADR-0023, ADR-0032). La base es compartida, así que cada prueba
 * busca por una palabra propia que ninguna otra usa.
 */
class JdbcJobSearchRepositoryTest {

  private static final Instant CREATED = Instant.parse("2026-11-30T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcJobPostingRepository postings = new JdbcJobPostingRepository(jdbc);
  private final JdbcJobSearchRepository search = new JdbcJobSearchRepository(jdbc, 0.45);
  private AccountId owner;
  private AccountId viewer;

  @BeforeEach
  void accounts() {
    owner = account();
    viewer = account();
  }

  private AccountId account() {
    AccountId id = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", id.value())
        .update();
    return id;
  }

  private static JobDetails details(
      String title, String description, WorkModality modality, String country, Integer salary) {
    return JobDetails.of(
        title,
        description,
        modality,
        country,
        salary == null ? null : BigDecimal.valueOf(salary),
        null,
        salary == null ? null : "USD",
        salary == null ? null : SalaryPeriod.MONTH);
  }

  private JobPosting draft(AccountId of, JobDetails details) {
    JobPosting posting =
        JobPosting.create(new JobPostingId(UUID.randomUUID()), of, details, CREATED);
    postings.insert(posting);
    return posting;
  }

  private JobPosting moved(JobPosting from, JobStatus to, Instant at) {
    JobPosting next = from.transition(to, Initiator.OWNER, true, at);
    assertThat(postings.updateIfVersion(next, from.version())).isTrue();
    return next;
  }

  private JobPosting published(String title, String description) {
    return moved(
        draft(owner, details(title, description, null, null, null)),
        JobStatus.PUBLISHED,
        CREATED.plusSeconds(1));
  }

  private void skill(JobPosting posting, String name) {
    jdbc.sql(
            "insert into job_requirements (id, job_posting_id, requirement_type, skill_name,"
                + " is_mandatory, position) values (gen_random_uuid(), :job, 'SKILL', :name, true, 0)")
        .param("job", posting.id().value())
        .param("name", name)
        .update();
  }

  private SearchJobPostingsQuery query(String text) {
    return new SearchJobPostingsQuery(viewer, text, null, null, null, null, null, false, 0, 20);
  }

  private List<JobPostingId> ids(String text, JobPosting... semantic) {
    return search
        .search(
            query(text),
            java.util.Arrays.stream(semantic).map(p -> p.id().value()).toList(),
            CandidateFacts.NONE,
            HiddenPostings.NONE)
        .ids();
  }

  @Test
  void itFindsByTitleDescriptionAndSkillWithoutCaringAboutAccentsOrPlurals() {
    JobPosting byTitle = published("Ingeniería zorbital", "nada");
    JobPosting byDescription = published("Otra cosa", "Buscamos perfiles zorbitales");
    JobPosting bySkill = published("Tercera", "nada");
    skill(bySkill, "Zorbital");

    assertThat(ids("zorbital"))
        .containsExactlyInAnyOrder(byTitle.id(), byDescription.id(), bySkill.id());
    // El título pesa más que la descripción.
    assertThat(ids("zorbital").get(0)).isEqualTo(byTitle.id());
    assertThat(ids("ingenieria zorbital")).containsExactly(byTitle.id());
    assertThat(ids("INGENIERÍA")).contains(byTitle.id());
  }

  @Test
  void aTypoInTheTitleIsToleratedAndNonsenseFindsNothing() {
    JobPosting posting = published("Desarrollador quimbaya", "nada");

    assertThat(ids("quimbaia")).containsExactly(posting.id());
    assertThat(ids("xyzzyplugh")).isEmpty();
    // Sintaxis rara no da error.
    assertThat(ids("\"quimbaya -nada (")).doesNotContain((JobPostingId) null);
  }

  // BR-JOB-11 y BR-ACCT-05: solo lo visible y nunca lo propio, con o sin vector.
  @Test
  void onlyVisiblePostingsOfOthersAreFoundAndClosedOnesGoLast() {
    JobPosting closed =
        moved(published("plutonio uno", "d"), JobStatus.CLOSED, CREATED.plusSeconds(2));
    JobPosting open = published("plutonio dos", "d");
    JobPosting hidden = draft(owner, details("plutonio borrador", "d", null, null, null));
    JobPosting own =
        moved(
            draft(viewer, details("plutonio propia", "d", null, null, null)),
            JobStatus.PUBLISHED,
            CREATED.plusSeconds(3));

    assertThat(ids("plutonio", hidden, own)).containsExactly(open.id(), closed.id());
    assertThat(
            search
                .search(
                    new SearchJobPostingsQuery(
                        viewer, "plutonio", null, null, null, null, null, true, 0, 20),
                    List.of(),
                    CandidateFacts.NONE,
                    HiddenPostings.NONE)
                .ids())
        .containsExactly(open.id());
  }

  @Test
  void theNeighboursByMeaningAreAddedAndWhoIsInBothListsGoesFirst() {
    JobPosting words = published("kriptonita alfa", "d");
    JobPosting both = published("kriptonita beta", "d");
    JobPosting meaning = published("sin relacion", "d");

    List<JobPostingId> found = ids("kriptonita", both, meaning);

    assertThat(found).containsExactlyInAnyOrder(words.id(), both.id(), meaning.id());
    assertThat(found.get(0)).isEqualTo(both.id());
  }

  @Test
  void theFiltersCombineAndSalaryOnlyComparesTheSameCurrencyAndPeriod() {
    JobPosting match =
        moved(
            draft(owner, details("vibranio", "d", WorkModality.REMOTE, "GT", 3000)),
            JobStatus.PUBLISHED,
            CREATED.plusSeconds(1));
    moved(
        draft(owner, details("vibranio", "d", WorkModality.ONSITE, "MX", 900)),
        JobStatus.PUBLISHED,
        CREATED.plusSeconds(1));

    var filtered =
        new SearchJobPostingsQuery(
            viewer,
            "vibranio",
            WorkModality.REMOTE,
            "GT",
            BigDecimal.valueOf(2000),
            "USD",
            SalaryPeriod.MONTH,
            false,
            0,
            20);
    assertThat(search.search(filtered, List.of(), CandidateFacts.NONE, HiddenPostings.NONE).ids())
        .containsExactly(match.id());
    var otherCurrency =
        new SearchJobPostingsQuery(
            viewer,
            "vibranio",
            null,
            null,
            BigDecimal.ONE,
            "GTQ",
            SalaryPeriod.MONTH,
            false,
            0,
            20);
    assertThat(
            search.search(otherCurrency, List.of(), CandidateFacts.NONE, HiddenPostings.NONE).ids())
        .isEmpty();
  }

  @Test
  void pagesDoNotRepeatAndTheTotalSurvivesAPageBeyondTheEnd() {
    for (int i = 0; i < 3; i++) {
      published("adamantio " + i, "d");
    }
    var first =
        new SearchJobPostingsQuery(viewer, "adamantio", null, null, null, null, null, false, 0, 2);
    var second =
        new SearchJobPostingsQuery(viewer, "adamantio", null, null, null, null, null, false, 1, 2);
    var beyond =
        new SearchJobPostingsQuery(viewer, "adamantio", null, null, null, null, null, false, 9, 2);

    JobSearchStorePort.Hits one =
        search.search(first, List.of(), CandidateFacts.NONE, HiddenPostings.NONE);
    JobSearchStorePort.Hits two =
        search.search(second, List.of(), CandidateFacts.NONE, HiddenPostings.NONE);

    assertThat(one.total()).isEqualTo(3);
    assertThat(one.ids()).hasSize(2).doesNotContainAnyElementsOf(two.ids());
    assertThat(two.ids()).hasSize(1);
    assertThat(search.search(beyond, List.of(), CandidateFacts.NONE, HiddenPostings.NONE))
        .isEqualTo(new JobSearchStorePort.Hits(List.of(), 3));
  }
}
