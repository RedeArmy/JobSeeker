package com.usac.jobseeker.job.application.usecase.getcompanypostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/** Una vacante de la empresa del reclutador y quién la lleva. */
public record CompanyPosting(UUID id, String title, AccountId owner) {}
