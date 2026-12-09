package com.usac.jobseeker.app.infrastructure.scheduling;

import java.time.Duration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Arrendamientos de trabajos en `scheduled_job_leases` (TD-072). Tomar uno es una sola sentencia
 * condicional (ADR-0032): solo gana quien inserta la fila o quien la encuentra vencida. El reloj es
 * el de la base y no el de cada instancia, para que un desfase entre máquinas no robe un
 * arrendamiento vigente.
 */
public class JdbcScheduledJobLeases {

  private final JdbcClient jdbc;

  public JdbcScheduledJobLeases(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Verdadero si este `owner` quedó como dueño del trabajo durante `lease`. */
  public boolean tryAcquire(String jobName, String owner, Duration lease) {
    return jdbc.sql(
                """
                insert into scheduled_job_leases (job_name, owner, leased_until)
                values (:job, :owner, now() + make_interval(secs => :seconds))
                on conflict (job_name) do update
                set owner = excluded.owner, leased_until = excluded.leased_until
                where scheduled_job_leases.leased_until <= now()
                """)
            .param("job", jobName)
            .param("owner", owner)
            .param("seconds", (double) lease.toSeconds())
            .update()
        == 1;
  }

  /**
   * Libera el trabajo solo si sigue siendo de `owner`: un arrendamiento vencido y retomado no se
   * pisa.
   */
  public void release(String jobName, String owner) {
    jdbc.sql(
            """
            update scheduled_job_leases set leased_until = now()
            where job_name = :job and owner = :owner
            """)
        .param("job", jobName)
        .param("owner", owner)
        .update();
  }
}
