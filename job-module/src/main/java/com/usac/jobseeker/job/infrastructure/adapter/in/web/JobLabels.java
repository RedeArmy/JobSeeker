package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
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

  /** El tipo de pregunta en palabras del reclutador. */
  static String questionType(QuestionType type) {
    return switch (type) {
      case TEXT -> "Texto libre";
      case YES_NO -> "Sí o no";
      case NUMBER -> "Número";
      case SINGLE_CHOICE -> "Una opción";
      case MULTIPLE_CHOICE -> "Varias opciones";
      case FILE_UPLOAD -> "Archivo";
    };
  }

  /** El grupo de la bolsa estándar en la pantalla (BR-APPQ-10). */
  static String questionCategory(QuestionCategory category) {
    return switch (category) {
      case EXPERIENCE -> "Experiencia";
      case EDUCATION -> "Formación";
      case LANGUAGES -> "Idiomas";
      case LOCATION -> "Ubicación y modalidad";
      case AVAILABILITY -> "Disponibilidad";
      case COMPENSATION -> "Salario";
      case MOTIVATION -> "Motivación";
      case OTHER -> "Otras";
    };
  }

  /** El nombre del dato del perfil, para elegirlo al vincular una pregunta (BR-APPQ-03). */
  static String fieldName(ProfileField field) {
    return switch (field) {
      case YEARS_OF_EXPERIENCE -> "Años de experiencia";
      case SKILL -> "Una habilidad (escribe cuál)";
      case LANGUAGE_PROFICIENCY -> "Nivel de un idioma (código, p. ej. en)";
      case ACADEMIC_LEVEL -> "Nivel académico";
      case DESIRED_MODALITY -> "Modalidad que busca";
      case PREFERRED_WORK_SCHEDULE -> "Jornada que prefiere";
      case RELOCATION_WILLINGNESS -> "Disposición a reubicarse";
      case SALARY_EXPECTATION -> "Expectativa salarial";
      case COUNTRY_OF_RESIDENCE -> "País de residencia";
      case WORK_AUTHORIZATION -> "Autorización de trabajo (país, p. ej. GT)";
    };
  }

  /** El dato del perfil que prellena una pregunta (BR-APPQ-03), con lo que lo completa. */
  static String profileField(ProfileField field, String parameter) {
    return switch (field) {
      case YEARS_OF_EXPERIENCE -> "años de experiencia";
      case SKILL -> "la habilidad " + parameter;
      case LANGUAGE_PROFICIENCY -> "el nivel de idioma (" + parameter + ")";
      case ACADEMIC_LEVEL -> "el nivel académico";
      case DESIRED_MODALITY -> "la modalidad que busca";
      case PREFERRED_WORK_SCHEDULE -> "la jornada que prefiere";
      case RELOCATION_WILLINGNESS -> "la disposición a reubicarse";
      case SALARY_EXPECTATION -> "la expectativa salarial";
      case COUNTRY_OF_RESIDENCE -> "el país de residencia";
      case WORK_AUTHORIZATION -> "la autorización de trabajo en " + parameter;
    };
  }

  static String day(Instant instant) {
    return instant == null ? null : UTC_DAY.format(instant);
  }

  private static String plain(BigDecimal value) {
    return value.stripTrailingZeros().toPlainString();
  }
}
