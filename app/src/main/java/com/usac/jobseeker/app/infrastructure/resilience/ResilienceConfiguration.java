package com.usac.jobseeker.app.infrastructure.resilience;

import com.usac.jobseeker.common.application.resilience.DependencyGuard;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Protectores de las dependencias que retienen hilos de petición (TD-074). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ResilienceProperties.class)
public class ResilienceConfiguration {

  public static final String MALWARE_SCAN_GUARD = "malwareScanGuard";
  public static final String IDENTITY_REFRESH_GUARD = "identityRefreshGuard";
  public static final String STORAGE_GUARD = "storageGuard";
  public static final String MAIL_GUARD = "mailGuard";

  @Bean(MALWARE_SCAN_GUARD)
  DependencyGuard malwareScanGuard(ResilienceProperties properties, MeterRegistry meters) {
    return GuardMeters.register(meters, "malware_scan", properties.malwareScan().settings());
  }

  @Bean(IDENTITY_REFRESH_GUARD)
  DependencyGuard identityRefreshGuard(ResilienceProperties properties, MeterRegistry meters) {
    return GuardMeters.register(
        meters, "identity_refresh", properties.identityRefresh().settings());
  }

  @Bean(STORAGE_GUARD)
  DependencyGuard storageGuard(ResilienceProperties properties, MeterRegistry meters) {
    return GuardMeters.register(meters, "storage", properties.storage().settings());
  }

  @Bean(MAIL_GUARD)
  DependencyGuard mailGuard(ResilienceProperties properties, MeterRegistry meters) {
    return GuardMeters.register(meters, "mail", properties.mail().settings());
  }
}
