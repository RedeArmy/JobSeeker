package com.usac.jobseeker.job.application.usecase.managestandardquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;
import java.util.UUID;

/** Un operador corrige una pregunta de la bolsa; las copias ya hechas no cambian (BR-APPQ-11). */
public record UpdateStandardQuestionCommand(
    AccountId operator, UUID id, long expectedVersion, StandardQuestionDraft question) {}
