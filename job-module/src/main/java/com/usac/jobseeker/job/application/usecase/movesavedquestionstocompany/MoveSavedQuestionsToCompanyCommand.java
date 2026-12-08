package com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/** La cuenta que entró en la empresa (`company.member_joined`, ADR-0024). */
public record MoveSavedQuestionsToCompanyCommand(AccountId account, UUID companyId) {}
