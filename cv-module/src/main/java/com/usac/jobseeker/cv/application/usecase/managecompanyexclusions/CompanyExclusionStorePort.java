package com.usac.jobseeker.cv.application.usecase.managecompanyexclusions;

import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import java.util.List;
import java.util.UUID;

public interface CompanyExclusionStorePort {

  List<CompanyExclusion> list(CandidateProfileId profile);

  /** `false` si ese nombre ya estaba, sin distinguir mayúsculas. */
  boolean insert(CandidateProfileId profile, CompanyExclusion exclusion, String nameKey);

  boolean delete(CandidateProfileId profile, UUID id);
}
