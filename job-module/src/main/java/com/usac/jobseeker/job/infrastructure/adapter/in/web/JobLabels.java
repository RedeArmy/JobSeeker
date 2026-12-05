package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.SalaryRange;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Las etiquetas en español de las pantallas de vacantes; los códigos siguen en la API. */
final class JobLabels {

  private static final Map<JobStatus, String> STATUSES =
      Map.of(
          JobStatus.DRAFT, "Borrador",
          JobStatus.PUBLISHED, "Publicada",
          JobStatus.CLOSED, "Cerrada",
          JobStatus.ARCHIVED, "Archivada",
          JobStatus.DELETED, "Eliminada");

  private static final Map<WorkModality, String> MODALITIES =
      Map.of(
          WorkModality.REMOTE, "Remoto",
          WorkModality.HYBRID, "Híbrido",
          WorkModality.ONSITE, "Presencial");

  private static final DateTimeFormatter UTC_DAY =
      DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

  private JobLabels() {}

  static String status(JobStatus status) {
    return STATUSES.get(status);
  }

  static String modality(WorkModality modality) {
    return modality == null ? null : MODALITIES.get(modality);
  }

  /** «3000 – 4500 USD al mes»; con un solo extremo, «desde» o «hasta» (BR-JOB-21). */
  static String salary(SalaryRange range) {
    if (range == null) {
      return null;
    }
    String period = range.period() == SalaryPeriod.MONTH ? "al mes" : "al año";
    String amount;
    if (range.min() != null && range.max() != null) {
      amount = plain(range.min()) + " – " + plain(range.max());
    } else if (range.min() != null) {
      amount = "desde " + plain(range.min());
    } else {
      amount = "hasta " + plain(range.max());
    }
    return amount + " " + range.currency() + " " + period;
  }

  /** Un requisito en una línea; «obligatorio» solo cuando lo es. */
  static String requirement(JobRequirement r) {
    String text =
        switch (r.type()) {
          case SKILL ->
              r.minLevel() == null
                  ? r.skillName()
                  : r.skillName()
                      + " (nivel "
                      + r.minLevel()
                      + " de "
                      + JobRequirement.LEVEL_MAX
                      + " como mínimo)";
          case EDUCATION -> "Formación: " + education(r.educationLevel());
          case EXPERIENCE_YEARS -> r.minYears() + " años de experiencia como mínimo";
          // El nivel es obligatorio en un idioma (JobRequirement): siempre hay uno que mostrar.
          case LANGUAGE -> "Idioma: " + r.language() + " (" + r.minProficiency().name() + " o más)";
        };
    return r.mandatory() ? text + " · obligatorio" : text;
  }

  // Las mismas etiquetas que el perfil del candidato (ProfileLabels de `cv`), para que el candidato
  // compare lo que pide la vacante con lo que declaró usando las mismas palabras.
  static String education(EducationLevel level) {
    return switch (level) {
      case SECONDARY -> "Educación media";
      case TECHNICAL -> "Técnico";
      case BACHELOR -> "Licenciatura o grado";
      case POSTGRAD_SPECIALIZATION -> "Especialización o postgrado";
      case MASTERS -> "Maestría";
      case DOCTORATE -> "Doctorado";
    };
  }

  static String schedule(WorkSchedule schedule) {
    return switch (schedule) {
      case FULL_TIME -> "Tiempo completo";
      case PART_TIME -> "Medio tiempo";
      case WEEKENDS -> "Fines de semana";
    };
  }

  /** Una regla de elegibilidad en una línea, como la leería el reclutador (BR-ELIG-01). */
  static String rule(EligibilityRule r) {
    return switch (r.type()) {
      case COUNTRY_OF_RESIDENCE -> "Residir en " + String.join(", ", r.countries());
      case WORK_AUTHORIZATION -> "Autorización para trabajar en " + r.country();
      case ACADEMIC_LEVEL -> "Formación terminada: " + education(r.minLevel()) + " o más";
      case YEARS_OF_EXPERIENCE -> r.minYears() + " años de experiencia o más";
      case MODALITY ->
          "Buscar modalidad "
              + String.join(
                  " o ",
                  r.modalities().stream()
                      .map(m -> modality(m).toLowerCase(java.util.Locale.ROOT))
                      .toList());
      case AVAILABILITY_SCHEDULE -> "Jornada: " + schedule(r.schedule());
      case LANGUAGE_PROFICIENCY ->
          "Idioma " + r.language() + " en nivel " + r.minProficiency().name() + " o más";
      case RELOCATION_WILLINGNESS -> "Dispuesto a reubicarse";
      case SALARY_EXPECTATION ->
          "Expectativa salarial de hasta "
              + plain(r.maxAmount())
              + " "
              + r.currency()
              + (r.period() == SalaryPeriod.MONTH ? " al mes" : " al año");
    };
  }

  static String day(Instant instant) {
    return instant == null ? null : UTC_DAY.format(instant);
  }

  private static String plain(BigDecimal value) {
    return value.stripTrailingZeros().toPlainString();
  }
}
