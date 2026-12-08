package com.usac.jobseeker.job.application.usecase.managestandardquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/** Retirar o devolver una pregunta a la bolsa, con la versión que vio el operador. */
public record StandardQuestionStatusCommand(AccountId operator, UUID id, long expectedVersion) {}
