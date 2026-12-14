package com.usac.jobseeker.cv.application.usecase.proposeexperience;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.UUID;

/** Lo que `ats` sabe de una contratación. */
public record ProposeExperienceCommand(
    AccountId candidate, UUID applicationId, String title, String company, LocalDate hiredOn) {}
