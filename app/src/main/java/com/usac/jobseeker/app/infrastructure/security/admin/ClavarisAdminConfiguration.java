package com.usac.jobseeker.app.infrastructure.security.admin;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** El cliente de la API de administración de Clavaris; la credencial la custodia `app`. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ClavarisAdminProperties.class)
class ClavarisAdminConfiguration {

  @Bean
  IdentityErasurePort identityErasurePort(ClavarisAdminProperties properties) {
    return new ClavarisIdentityEraser(properties);
  }
}
