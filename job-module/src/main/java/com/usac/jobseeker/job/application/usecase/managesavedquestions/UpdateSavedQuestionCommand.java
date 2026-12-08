package com.usac.jobseeker.job.application.usecase.managesavedquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import java.util.UUID;

/** Corregir una guardada; las copias ya hechas no cambian (BR-APPQ-11). */
public record UpdateSavedQuestionCommand(
    AccountId recruiter, UUID id, long expectedVersion, ApplicationQuestionDraft question) {}
