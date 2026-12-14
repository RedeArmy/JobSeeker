package com.usac.jobseeker.cv.application.usecase.decideexperienceproposal;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * La experiencia como la persona la confirma.
 *
 * @param ended de sus puestos activos, los que ya terminó y cuándo (D42); los demás siguen
 */
public record ConfirmExperienceCommand(
    AccountId accountId,
    UUID proposalId,
    String company,
    String title,
    LocalDate startDate,
    LocalDate endDate,
    String description,
    String clientCompany,
    EmploymentTerm term,
    PositionDetails details,
    Map<UUID, LocalDate> ended) {

  public ConfirmExperienceCommand {
    ended = Map.copyOf(ended);
  }
}
