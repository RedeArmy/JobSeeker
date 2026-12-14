package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Los dos listados contra PostgreSQL 17 (ADR-0032): el filtro de visibilidad está en el SQL
 * (BR-JOB-11, TDD de job §5 regla 4) y la paginación no repite ni salta filas. La base es
 * compartida con otras pruebas, así que el listado general se comprueba por diferencia y con fechas
 * de publicación que lo ponen al principio.
 */
class JdbcJobListingTest {

  private static final Instant CREATED = Instant.parse("2026-11-24T10:00:00Z");
  // Más reciente que cualquier otra prueba: estas vacantes encabezan el listado general.
  private static final Instant FUTURE = Instant.parse("2100-01-01T00:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcJobPostingRepository postings = new JdbcJobPostingRepository(jdbc);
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

  private JobPosting draft(AccountId of, String title, Instant created) {
    JobPosting posting =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            of,
            JobDetails.of(title, "d", null, null, null, null, null, null),
            created);
    postings.insert(posting);
    return posting;
  }

  // Archivar es del sistema (BR-JOB-06); el resto, del dueño.
  private JobPosting moved(JobPosting from, JobStatus to, Instant at) {
    Initiator by = to == JobStatus.ARCHIVED ? Initiator.SYSTEM : Initiator.OWNER;
    JobPosting next = from.transition(to, by, true, at);
    assertThat(postings.updateIfVersion(next, from.version())).isTrue();
    return next;
  }

  private JobPosting published(AccountId of, String title, Instant at) {
    return moved(draft(of, title, CREATED), JobStatus.PUBLISHED, at);
  }

  @Test
  void theOwnListingHasEveryStateButDeletedFromTheNewestAndPagesWithoutGaps() {
    JobPosting oldest = draft(owner, "a", CREATED);
    JobPosting middle = draft(owner, "b", CREATED.plusSeconds(1));
    JobPosting newest = draft(owner, "c", CREATED.plusSeconds(2));
    moved(middle, JobStatus.PUBLISHED, CREATED.plusSeconds(3));
    moved(
        draft(owner, "borrada", CREATED.plusSeconds(4)), JobStatus.DELETED, CREATED.plusSeconds(5));
    draft(viewer, "ajena", CREATED.plusSeconds(6));

    assertThat(postings.countOwned(owner, java.util.Optional.empty())).isEqualTo(3);
    assertThat(postings.findOwned(owner, java.util.Optional.empty(), 0, 2))
        .extracting(JobPosting::id)
        .containsExactly(newest.id(), middle.id());
    assertThat(postings.findOwned(owner, java.util.Optional.empty(), 2, 2))
        .extracting(JobPosting::id)
        .containsExactly(oldest.id());
    assertThat(postings.findOwned(owner, java.util.Optional.empty(), 4, 2)).isEmpty();
  }

  // BR-JOB-11: borrador, archivada y eliminada nunca aparecen; las cerradas van detrás.
  @Test
  void theOpenListingHasOnlyPublishedThenClosedAndNeverTheViewersOwn() {
    long before =
        postings.countVisibleToCandidates(viewer, CandidateFacts.NONE, HiddenPostings.NONE);
    JobPosting older = published(owner, "vieja", FUTURE);
    JobPosting newer = published(owner, "nueva", FUTURE.plusSeconds(10));
    JobPosting closed =
        moved(
            published(owner, "cerrada", FUTURE.plusSeconds(20)),
            JobStatus.CLOSED,
            FUTURE.plusSeconds(30));
    draft(owner, "borrador", CREATED);
    JobPosting archived =
        moved(
            published(owner, "archivada", FUTURE.plusSeconds(40)),
            JobStatus.CLOSED,
            FUTURE.plusSeconds(41));
    moved(archived, JobStatus.ARCHIVED, FUTURE.plusSeconds(42));
    JobPosting own = published(viewer, "propia", FUTURE.plusSeconds(50));

    assertThat(postings.countVisibleToCandidates(viewer, CandidateFacts.NONE, HiddenPostings.NONE))
        .isEqualTo(before + 3);
    assertThat(
            postings.findVisibleToCandidates(
                viewer, CandidateFacts.NONE, HiddenPostings.NONE, 0, 2))
        .extracting(JobPosting::id)
        .containsExactly(newer.id(), older.id());
    // Las cerradas van al final del listado, detrás de toda publicada de cualquier prueba.
    assertThat(
            postings.findVisibleToCandidates(
                viewer, CandidateFacts.NONE, HiddenPostings.NONE, 0, (int) before + 3))
        .extracting(JobPosting::id)
        .contains(closed.id())
        .doesNotContain(own.id(), archived.id());
    // Para otra cuenta, la propia de `viewer` sí aparece.
    assertThat(
            postings.findVisibleToCandidates(owner, CandidateFacts.NONE, HiddenPostings.NONE, 0, 1))
        .extracting(JobPosting::id)
        .containsExactly(own.id());
  }

  // BR-JOB-23: solo las publicadas de esa cuenta, para cerrarlas al anonimizarla.
  @Test
  void onlyThePublishedPostingsOfTheOwnerAreFoundForClosing() {
    // Fechas viejas: no deben adelantarse a las del listado general de la otra prueba.
    JobPosting published = published(owner, "publicada", CREATED);
    draft(owner, "borrador", CREATED);
    moved(published(owner, "cerrada", CREATED), JobStatus.CLOSED, CREATED.plusSeconds(1));
    published(viewer, "ajena", CREATED);

    assertThat(postings.findPublishedOwnedBy(owner))
        .extracting(JobPosting::id)
        .containsExactly(published.id());
  }

  // ADR-0035 D5 y D18: lo oculto no sale en la consulta ni cuenta en el total.
  @Test
  void postingsOfAHiddenRecruiterOrCompanyLeaveTheListingAndTheTotal() {
    UUID company = UUID.randomUUID();
    JobPosting ofCompany = published(owner, "de la empresa oculta", CREATED);
    postings.tagCompany(ofCompany.id(), company);
    JobPosting personal = published(owner, "personal del mismo", CREATED);
    var byCompany = new HiddenPostings(java.util.Set.of(company), java.util.Set.of());
    var byRecruiter = new HiddenPostings(java.util.Set.of(), java.util.Set.of(owner));
    long all = postings.countVisibleToCandidates(viewer, CandidateFacts.NONE, HiddenPostings.NONE);

    assertThat(postings.countVisibleToCandidates(viewer, CandidateFacts.NONE, byCompany))
        .isEqualTo(all - 1);
    assertThat(
            postings.findVisibleToCandidates(viewer, CandidateFacts.NONE, byCompany, 0, (int) all))
        .extracting(JobPosting::id)
        .contains(personal.id())
        .doesNotContain(ofCompany.id());
    assertThat(
            postings.findVisibleToCandidates(
                viewer, CandidateFacts.NONE, byRecruiter, 0, (int) all))
        .extracting(JobPosting::id)
        .doesNotContain(personal.id(), ofCompany.id());
    assertThat(postings.isHidden(ofCompany.id(), byCompany)).isTrue();
    assertThat(postings.isHidden(personal.id(), byCompany)).isFalse();
    assertThat(postings.isHidden(personal.id(), byRecruiter)).isTrue();
  }

  // BR-JOB-24 y 25: pasan las publicadas y cerradas de la empresa, y vuelven al cancelar.
  @Test
  void companyPostingsMoveToTheBackupAndComeBack() {
    UUID company = UUID.randomUUID();
    JobPosting published = published(owner, "de la empresa", CREATED);
    JobPosting closed =
        moved(published(owner, "cerrada", CREATED), JobStatus.CLOSED, CREATED.plusSeconds(1));
    JobPosting personal = published(owner, "personal", CREATED);
    JobPosting draft = draft(owner, "borrador", CREATED);
    postings.tagCompany(published.id(), company);
    postings.tagCompany(closed.id(), company);
    postings.tagCompany(draft.id(), company);

    assertThat(postings.findPublishedOfCompany(owner, company))
        .extracting(JobPosting::id)
        .containsExactly(published.id());
    int moved =
        postings.transfer(
            owner,
            viewer,
            company,
            com.usac.jobseeker.job.application.support.PostingTransferPort.Reason.DELETION,
            CREATED.plusSeconds(10));

    assertThat(moved).isEqualTo(2);
    assertThat(postings.findById(published.id()).orElseThrow().recruiterAccountId())
        .isEqualTo(viewer);
    assertThat(postings.findById(published.id()).orElseThrow().version())
        .isEqualTo(published.version() + 1);
    assertThat(postings.findById(personal.id()).orElseThrow().isOwnedBy(owner)).isTrue();
    assertThat(postings.findById(draft.id()).orElseThrow().isOwnedBy(owner)).isTrue();

    assertThat(postings.revertDeletionTransfers(owner, CREATED.plusSeconds(20))).isEqualTo(2);
    assertThat(postings.revertDeletionTransfers(owner, CREATED.plusSeconds(30))).isZero();
    assertThat(postings.findById(closed.id()).orElseThrow().isOwnedBy(owner)).isTrue();
  }

  // BR-JOB-26: las de una empresa solo se listan mientras sea la empresa activa.
  @Test
  void companyPostingsAreListedOnlyWithThatActiveCompany() {
    UUID company = UUID.randomUUID();
    JobPosting ofCompany = draft(owner, "de la empresa", CREATED);
    JobPosting personal = draft(owner, "personal", CREATED.plusSeconds(1));
    postings.tagCompany(ofCompany.id(), company);

    assertThat(postings.companyOf(ofCompany.id())).contains(company);
    assertThat(postings.companyOf(personal.id())).isEmpty();
    assertThat(postings.countOwned(owner, java.util.Optional.of(company))).isEqualTo(2);
    assertThat(postings.findOwned(owner, java.util.Optional.of(UUID.randomUUID()), 0, 10))
        .extracting(JobPosting::id)
        .containsExactly(personal.id());
    assertThat(postings.countOwned(owner, java.util.Optional.empty())).isOne();
  }

  // BR-JOB-27 y BR-VIS-09: asignar registra el cambio, y quien la tuvo la ve como proceso anterior.
  @Test
  void anAssignedCompanyPostingMovesAndStaysAsAFormerProcessOfItsOldRecruiter() {
    UUID company = UUID.randomUUID();
    JobPosting published = published(owner, "huérfana", CREATED);
    postings.tagCompany(published.id(), company);

    assertThat(postings.findCompanyProcesses(1_000))
        .anySatisfy(p -> assertThat(p.posting().id()).isEqualTo(published.id()));
    assertThat(postings.findFormerProcesses(owner, java.util.Optional.empty()))
        .containsExactly(published.id().value());
    assertThat(postings.findFormerProcesses(owner, java.util.Optional.of(company))).isEmpty();

    assertThat(postings.assign(published.id(), owner, viewer, CREATED.plusSeconds(5))).isTrue();
    assertThat(postings.assign(published.id(), owner, viewer, CREATED.plusSeconds(6))).isFalse();

    assertThat(postings.findById(published.id()).orElseThrow().isOwnedBy(viewer)).isTrue();
    assertThat(postings.findFormerProcesses(owner, java.util.Optional.empty()))
        .containsExactly(published.id().value());
  }
}
