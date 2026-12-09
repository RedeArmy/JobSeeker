package com.usac.jobseeker.app.infrastructure.scheduling;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Sustituye al planificador de Spring Boot por uno que arrienda cada trabajo (TD-072). El
 * constructor de Boot aplica el tamaño del pool (`spring.task.scheduling.pool.size`, TD-002), así
 * que esa configuración sigue valiendo. No existe en el perfil `taxonomy-import`, que no planifica.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!taxonomy-import")
@EnableConfigurationProperties(SchedulingProperties.class)
class SchedulingLeaseConfiguration {

  @Bean
  JdbcScheduledJobLeases scheduledJobLeases(JdbcClient jdbc) {
    return new JdbcScheduledJobLeases(jdbc);
  }

  // El nombre «taskScheduler» es el que Spring busca para las tareas `@Scheduled`.
  @Bean(name = "taskScheduler")
  ThreadPoolTaskScheduler taskScheduler(
      ThreadPoolTaskSchedulerBuilder builder,
      JdbcScheduledJobLeases leases,
      SchedulingProperties properties,
      MeterRegistry meters) {
    return builder.configure(new LeasedTaskScheduler(leases, properties, meters));
  }
}
