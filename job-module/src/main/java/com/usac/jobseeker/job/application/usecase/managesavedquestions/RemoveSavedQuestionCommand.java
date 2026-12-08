package com.usac.jobseeker.job.application.usecase.managesavedquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/** Quitar una guardada de la bolsa, con la versión que se vio. */
public record RemoveSavedQuestionCommand(AccountId recruiter, UUID id, long expectedVersion) {}
