package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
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

    assertThat(postings.countOwned(owner)).isEqualTo(3);
    assertThat(postings.findOwned(owner, 0, 2))
        .extracting(JobPosting::id)
        .containsExactly(newest.id(), middle.id());
    assertThat(postings.findOwned(owner, 2, 2))
        .extracting(JobPosting::id)
        .containsExactly(oldest.id());
    assertThat(postings.findOwned(owner, 4, 2)).isEmpty();
  }

  // BR-JOB-11: borrador, archivada y eliminada nunca aparecen; las cerradas van detrás.
  @Test
  void theOpenListingHasOnlyPublishedThenClosedAndNeverTheViewersOwn() {
    long before = postings.countVisibleToCandidates(viewer);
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

    assertThat(postings.countVisibleToCandidates(viewer)).isEqualTo(before + 3);
    assertThat(postings.findVisibleToCandidates(viewer, 0, 2))
        .extracting(JobPosting::id)
        .containsExactly(newer.id(), older.id());
    // Las cerradas van al final del listado, detrás de toda publicada de cualquier prueba.
    assertThat(postings.findVisibleToCandidates(viewer, 0, (int) before + 3))
        .extracting(JobPosting::id)
        .contains(closed.id())
        .doesNotContain(own.id(), archived.id());
    // Para otra cuenta, la propia de `viewer` sí aparece.
    assertThat(postings.findVisibleToCandidates(owner, 0, 1))
        .extracting(JobPosting::id)
        .containsExactly(own.id());
  }
}
