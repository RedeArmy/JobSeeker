package com.usac.jobseeker.ats.application.usecase.listpastcandidates;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/** Puerto de entrada: a quiénes puede volver a invitar un reclutador. */
public interface ListPastCandidatesUseCase {

  List<PastCandidate> execute(AccountId recruiter);
}
