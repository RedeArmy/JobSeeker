package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres.Parties;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Los estados internos contra Postgres real: unicidad, orden, borrado y etiquetas (REQ-R-01). */
class JdbcSubstageRepositoryTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcSubstageRepository store = new JdbcSubstageRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final Parties parties = AtsPostgres.parties(jdbc);

  private PipelineSubstage substage(UUID job, PipelineStage stage, String name, int position) {
    return new PipelineSubstage(UUID.randomUUID(), job, stage, name, position, NOW);
  }

  private UUID applied(UUID job) {
    Application.Transition t =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            new AccountId(parties.account()),
            job,
            parties.cvFile(),
            UUID.randomUUID(),
            NOW);
    applications.insertIfNoneOpen(t.application(), t.change());
    return t.application().id().value();
  }

  @Test
  void aStateIsReadBackByColumnOrderThenPosition() {
    UUID job = parties.job();
    PipelineSubstage offer = substage(job, PipelineStage.OFFER, "Oferta enviada", 0);
    PipelineSubstage second = substage(job, PipelineStage.REVIEW, "B", 1);
    PipelineSubstage first = substage(job, PipelineStage.REVIEW, "A", 0);
    store.insert(offer);
    store.insert(second);
    store.insert(first);

    assertThat(store.findByJob(job)).containsExactly(first, second, offer);
    assertThat(store.findById(first.id())).contains(first);
    assertThat(store.findById(UUID.randomUUID())).isEmpty();
  }

  // El índice único decide: dos nombres iguales sin distinguir mayúsculas no conviven en la
  // columna.
  @Test
  void theSameNameInAColumnIsRefusedEvenWithAnotherCaseButAnotherColumnMayRepeatIt() {
    UUID job = parties.job();
    assertThat(store.insert(substage(job, PipelineStage.NEW, "Revisar", 0))).isTrue();

    assertThat(store.insert(substage(job, PipelineStage.NEW, "REVISAR", 1))).isFalse();
    assertThat(store.insert(substage(job, PipelineStage.REVIEW, "Revisar", 0))).isTrue();
    assertThat(store.findByJob(job)).hasSize(2);
  }

  @Test
  void renamingRefusesATakenNameAndAMissingStateButAcceptsAFreeOne() {
    UUID job = parties.job();
    PipelineSubstage a = substage(job, PipelineStage.NEW, "A", 0);
    PipelineSubstage b = substage(job, PipelineStage.NEW, "B", 1);
    store.insert(a);
    store.insert(b);

    assertThat(store.rename(b.id(), "a")).isFalse();
    assertThat(store.rename(UUID.randomUUID(), "x")).isFalse();
    assertThat(store.rename(b.id(), "C")).isTrue();
    assertThat(store.findById(b.id())).get().extracting(PipelineSubstage::name).isEqualTo("C");
  }

  @Test
  void positionsAreWrittenInOneStatement() {
    UUID job = parties.job();
    PipelineSubstage a = substage(job, PipelineStage.NEW, "A", 0);
    PipelineSubstage b = substage(job, PipelineStage.NEW, "B", 1);
    store.insert(a);
    store.insert(b);

    store.setPositions(Map.of(a.id(), 1, b.id(), 0));

    assertThat(store.findByJob(job)).extracting(PipelineSubstage::name).containsExactly("B", "A");
  }

  @Test
  void assigningReplacesTheLabelAndNullRemovesIt() {
    UUID job = parties.job();
    PipelineSubstage a = substage(job, PipelineStage.NEW, "A", 0);
    PipelineSubstage b = substage(job, PipelineStage.NEW, "B", 1);
    store.insert(a);
    store.insert(b);
    UUID application = applied(job);

    store.assign(application, a.id(), NOW);
    store.assign(application, b.id(), NOW);
    assertThat(store.substageOf(application)).contains(b.id());

    store.assign(application, null, NOW);
    assertThat(store.substageOf(application)).isEmpty();
  }

  // Quitar un estado no borra la postulación: solo queda sin etiqueta.
  @Test
  void deletingAStateLeavesItsApplicationsUnlabelledAndAlive() {
    UUID job = parties.job();
    PipelineSubstage a = substage(job, PipelineStage.NEW, "A", 0);
    store.insert(a);
    UUID application = applied(job);
    store.assign(application, a.id(), NOW);

    store.delete(a.id());

    assertThat(store.findById(a.id())).isEmpty();
    assertThat(store.substageOf(application)).isEmpty();
    assertThat(applications.findById(new ApplicationId(application))).isPresent();
  }

  @Test
  void theBatchReadReturnsOnlyTheLabelledApplicationsAndHandlesAnEmptyList() {
    UUID job = parties.job();
    PipelineSubstage a = substage(job, PipelineStage.NEW, "A", 0);
    store.insert(a);
    UUID labelled = applied(job);
    store.assign(labelled, a.id(), NOW);

    assertThat(store.substagesOf(List.of(labelled, UUID.randomUUID())))
        .containsExactly(Map.entry(labelled, a.id()));
    assertThat(store.substagesOf(List.of())).isEmpty();
  }
}
