package com.usac.jobseeker.app.infrastructure.mail;

import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import java.time.Clock;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Cablea el proveedor de correo (ADR-0022). Sin `MAIL_HOST` y `MAIL_FROM` la aplicación arranca y
 * los avisos se omiten (`NOT_CONFIGURED`), igual que sin almacén de archivos; con
 * `jobseeker.mail.required` (perfil `prod`) no arranca.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties.class)
class MailConfiguration {

  private static final Logger LOG = LoggerFactory.getLogger(MailConfiguration.class);

  @Bean
  EmailSenderPort emailSender(
      MailProperties properties,
      Clock clock,
      @org.springframework.beans.factory.annotation.Qualifier(
              com.usac.jobseeker.app.infrastructure.resilience.ResilienceConfiguration.MAIL_GUARD)
          com.usac.jobseeker.common.application.resilience.DependencyGuard guard) {
    if (!properties.configured()) {
      if (properties.required()) {
        throw new IllegalStateException(
            "MAIL_HOST y MAIL_FROM son obligatorias con jobseeker.mail.required");
      }
      LOG.warn(
          "event=mail_not_configured Sin proveedor de correo: los avisos no saldrán por correo");
      return EmailSenderPort.NONE;
    }
    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost(properties.host());
    sender.setPort(properties.port());
    sender.setDefaultEncoding("UTF-8");
    Properties smtp = sender.getJavaMailProperties();
    smtp.put("mail.smtp.connectiontimeout", millis(properties.connectTimeout()));
    smtp.put("mail.smtp.timeout", millis(properties.readTimeout()));
    smtp.put("mail.smtp.writetimeout", millis(properties.writeTimeout()));
    if (properties.authenticated()) {
      // Con credenciales se exige STARTTLS: nunca la clave de API en claro por la red.
      sender.setUsername(properties.username());
      sender.setPassword(properties.password());
      smtp.put("mail.smtp.auth", "true");
      smtp.put("mail.smtp.starttls.enable", "true");
      smtp.put("mail.smtp.starttls.required", "true");
    }
    return new SmtpEmailSender(sender, properties.from(), properties.maxPerMinute(), clock, guard);
  }

  private static String millis(java.time.Duration duration) {
    return String.valueOf(duration.toMillis());
  }
}
