package com.usac.jobseeker.job.application.usecase.managesavedquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;

/** Guardar una pregunta en la bolsa que hoy ve el reclutador (BR-APPQ-12); su origen se ignora. */
public record SaveQuestionCommand(AccountId recruiter, ApplicationQuestionDraft question) {}
