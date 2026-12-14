package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.cv.domain.model.EducationLevel;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionRelationship;
import com.usac.jobseeker.cv.domain.model.PositionSchedule;

/**
 * Los textos en español de los valores de catálogo que la pantalla muestra. El código interno
 * (`POSTGRAD_SPECIALIZATION`) es para las reglas de elegibilidad y la API, no para una persona. La
 * plantilla las llama como métodos estáticos; es público porque Thymeleaf lo exige.
 */
public final class ProfileLabels {

  private ProfileLabels() {}

  public static String level(EducationLevel level) {
    return switch (level) {
      case SECONDARY -> "Educación media";
      case TECHNICAL -> "Técnico";
      case BACHELOR -> "Licenciatura o grado";
      case POSTGRAD_SPECIALIZATION -> "Especialización o postgrado";
      case MASTERS -> "Maestría";
      case DOCTORATE -> "Doctorado";
    };
  }

  public static String term(EmploymentTerm type) {
    return switch (type) {
      case TEMPORARY -> "Temporal";
      case TEMPORARY_CONTRACT -> "Contrato temporal";
      case SEASONAL -> "Vacacionista";
    };
  }

  public static String schedule(PositionSchedule schedule) {
    return switch (schedule) {
      case FULL_TIME -> "Jornada completa";
      case PART_TIME -> "Media jornada";
      case NIGHT -> "Nocturna";
    };
  }

  public static String relationship(PositionRelationship relationship) {
    return switch (relationship) {
      case EMPLOYEE -> "Empleado";
      case FOUNDER -> "Fundador o cofundador";
      case SELF_EMPLOYED -> "Independiente";
    };
  }

  public static String schedule(String code) {
    return schedule(PositionSchedule.valueOf(code));
  }

  public static String relationship(String code) {
    return relationship(PositionRelationship.valueOf(code));
  }

  /** La pantalla recibe el código tal como lo da la API. */
  public static String term(String code) {
    return term(EmploymentTerm.valueOf(code));
  }
}
