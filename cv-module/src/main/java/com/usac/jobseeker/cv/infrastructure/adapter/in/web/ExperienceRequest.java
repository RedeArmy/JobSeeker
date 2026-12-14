package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import com.usac.jobseeker.cv.domain.model.PositionRelationship;
import com.usac.jobseeker.cv.domain.model.PositionSchedule;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** Cuerpo para añadir o reemplazar una experiencia. La cuenta sale del token, nunca del cuerpo. */
@Schema(description = "Una experiencia laboral del perfil profesional.")
public record ExperienceRequest(
    @Schema(description = "Obligatorio, hasta 200 caracteres.", example = "Acme S.A.")
        String company,
    @Schema(description = "Obligatorio, hasta 200 caracteres.", example = "Backend Engineer")
        String title,
    @Schema(description = "Obligatoria, entre 1900 y 2100.", example = "2022-03-01")
        LocalDate startDate,
    @Schema(description = "Opcional; sin ella es la experiencia actual.", example = "2024-06-30")
        LocalDate endDate,
    @Schema(description = "Opcional, hasta 4000 caracteres.") String description,
    @Schema(description = "La versión del perfil que el cliente leyó. Obligatoria.", example = "3")
        Long version,
    @Schema(
            description =
                "Opcional. Con una fecha de fin futura y sin indicarlo, se guarda TEMPORARY.",
            example = "TEMPORARY_CONTRACT")
        EmploymentTerm term,
    @Schema(
            description =
                "Opcional, hasta 200 caracteres. La empresa para la que se trabaja cuando el empleador es"
                    + " otro (una consultora). Cuenta como empleador igual que la propia.",
            example = "Banco Industrial")
        String clientCompany,
    @Schema(description = "Opcional: la jornada.") PositionSchedule schedule,
    @Schema(description = "Opcional: tu relación con el puesto.")
        PositionRelationship relationship) {

  PositionDetails details() {
    return new PositionDetails(schedule, relationship);
  }

  public ExperienceRequest(
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      Long version,
      EmploymentTerm term) {
    this(company, title, startDate, endDate, description, version, term, null, null, null);
  }
}
