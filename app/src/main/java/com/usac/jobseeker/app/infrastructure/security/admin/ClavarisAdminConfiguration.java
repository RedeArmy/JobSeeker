package com.usac.jobseeker.app.infrastructure.security.admin;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** El cliente de la API de administración de Clavaris; la credencial la custodia `app`. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ClavarisAdminProperties.class)
class ClavarisAdminConfiguration {

  private static final Logger LOG = LoggerFactory.getLogger(ClavarisAdminConfiguration.class);

  @Bean
  IdentityErasurePort identityErasurePort(ClavarisAdminProperties properties) {
    check(properties);
    return new ClavarisIdentityEraser(properties);
  }

  // Mejor no arrancar que descubrir a los treinta días que ninguna identidad se podía borrar. El
  // mensaje nombra las variables y nunca sus valores.
  static void check(ClavarisAdminProperties properties) {
    if (properties.configured()) {
      return;
    }
    if (properties.required()) {
      throw new IllegalStateException(
          "Falta la Secret Key de borrado de Clavaris: define CLAVARIS_ADMIN_BASE_URL,"
              + " CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID y"
              + " CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET"
              + " (docs/03-architecture/tdd/account-lifecycle.md §10)");
    }
    LOG.warn(
        "event=identity_erasure_not_configured Sin la Secret Key de borrado, las cuentas se"
            + " anonimizan aquí pero su identidad en Clavaris queda pendiente (BR-DATA-06)");
  }
}
