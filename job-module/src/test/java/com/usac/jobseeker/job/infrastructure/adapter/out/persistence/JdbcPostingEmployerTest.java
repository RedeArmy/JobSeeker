package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Para quién se publicó una vacante, contra PostgreSQL real (ADR-0032). */
class JdbcPostingEmployerTest {

  private final JdbcPostingEmployer employers =
      new JdbcPostingEmployer(JdbcClient.create(JobPostgres.dataSource()));

  @Test
  void anUnknownPostingHasNoEmployer() {
    assertThat(employers.execute(UUID.randomUUID())).isEmpty();
  }
}
