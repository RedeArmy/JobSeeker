package com.usac.jobseeker.job.application.usecase.getpostingemployer;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/** El título de una vacante y para quién se publicó; `companyId` es nulo si es personal. */
public record PostingEmployer(String title, AccountId recruiter, UUID companyId) {}
