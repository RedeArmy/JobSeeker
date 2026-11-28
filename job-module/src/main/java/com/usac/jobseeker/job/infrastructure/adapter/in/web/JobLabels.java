package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.SalaryRange;
import com.usac.jobseeker.job.domain.model.WorkModality;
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

  static String day(Instant instant) {
    return instant == null ? null : UTC_DAY.format(instant);
  }

  private static String plain(BigDecimal value) {
    return value.stripTrailingZeros().toPlainString();
  }
}
