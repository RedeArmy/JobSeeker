package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Cablea las banderas de funcionalidad (ADR-0033). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FeatureFlagProperties.class)
class FeatureFlagConfiguration {

  @Bean
  JdbcFeatureFlagStore featureFlagStore(JdbcClient jdbc) {
    return new JdbcFeatureFlagStore(jdbc);
  }

  // Es a la vez el puerto que preguntan los módulos y lo que invalida la administración.
  @Bean
  CachedFeatureFlags featureFlags(
      JdbcFeatureFlagStore store, FeatureFlagProperties properties, Clock clock) {
    return new CachedFeatureFlags(store, properties.cacheTtl(), properties.failureBackoff(), clock);
  }

  @Bean
  FeatureFlagAdministration featureFlagAdministration(
      JdbcFeatureFlagStore store,
      CachedFeatureFlags flags,
      OperatorPolicyPort operators,
      AuditPort audit) {
    return new FeatureFlagAdministration(store, flags, operators, audit);
  }

  @Bean
  FeatureFlagMetrics featureFlagMetrics(CachedFeatureFlags flags) {
    return new FeatureFlagMetrics(flags);
  }
}
