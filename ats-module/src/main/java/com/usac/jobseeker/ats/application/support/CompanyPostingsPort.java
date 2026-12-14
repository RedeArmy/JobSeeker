package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/** Las vacantes de la empresa del reclutador (las conoce `job`). */
public interface CompanyPostingsPort {

  record Posting(UUID id, String title, AccountId owner) {}

  List<Posting> of(AccountId recruiter);
}
