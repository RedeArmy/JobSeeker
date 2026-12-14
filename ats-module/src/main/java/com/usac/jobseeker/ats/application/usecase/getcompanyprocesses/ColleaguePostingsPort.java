package com.usac.jobseeker.ats.application.usecase.getcompanyprocesses;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/** Las vacantes que llevan otros reclutadores de la empresa (las conoce `job`). */
public interface ColleaguePostingsPort {

  List<UUID> of(AccountId recruiter);
}
