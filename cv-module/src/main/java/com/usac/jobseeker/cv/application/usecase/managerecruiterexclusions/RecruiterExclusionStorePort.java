package com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecruiterExclusionStorePort {

  List<RecruiterExclusion> list(AccountId recruiter);

  int count(AccountId recruiter);

  /** La cuenta dueña de ese perfil de candidato; vacío si no existe o ya se anonimizó. */
  Optional<AccountId> ownerOf(UUID candidateProfileId);

  /** Idempotente. */
  void insert(AccountId recruiter, RecruiterExclusion exclusion);

  boolean delete(AccountId recruiter, UUID candidateProfileId);
}
