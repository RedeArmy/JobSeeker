package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

class JdbcStageMessageRepositoryTest {

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcStageMessageRepository store = new JdbcStageMessageRepository(jdbc);
  private final UUID job = AtsPostgres.parties(jdbc).job();

  @Test
  void aMessageIsWrittenReplacedReadByColumnAndRemoved() {
    store.upsert(job, PipelineStage.REVIEW, "uno", Instant.now());
    store.upsert(job, PipelineStage.REVIEW, "dos\ncon salto", Instant.now());
    store.upsert(job, PipelineStage.OFFER, "oferta", Instant.now());

    assertThat(store.find(job, PipelineStage.REVIEW)).contains("dos\ncon salto");
    assertThat(store.findByJob(job))
        .containsEntry(PipelineStage.REVIEW, "dos\ncon salto")
        .containsEntry(PipelineStage.OFFER, "oferta")
        .hasSize(2);
    assertThat(store.find(job, PipelineStage.NEW)).isEmpty();

    store.delete(job, PipelineStage.REVIEW);
    assertThat(store.findByJob(job)).containsOnlyKeys(PipelineStage.OFFER);
    assertThat(store.findByJob(UUID.randomUUID())).isEmpty();
  }

  @Test
  void theDatabaseRefusesABlankOrOversizedMessage() {
    var now2 = Instant.now();
    assertThatThrownBy(() -> store.upsert(job, PipelineStage.NEW, "   ", now2))
        .isInstanceOf(DataIntegrityViolationException.class);
    var text = "x".repeat(501);
    var now3 = Instant.now();
    assertThatThrownBy(() -> store.upsert(job, PipelineStage.NEW, text, now3))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
