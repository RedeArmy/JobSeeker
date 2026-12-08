package com.usac.jobseeker.job.application.usecase.managestandardquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;

/** Un operador amplía la bolsa estándar (BR-APPQ-10). */
public record CreateStandardQuestionCommand(AccountId operator, StandardQuestionDraft question) {}
