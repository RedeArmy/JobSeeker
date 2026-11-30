package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Map;

/**
 * De unas cuentas, las que este reclutador puede volver a invitar y lo único que ve de ellas
 * (BR-VIS-09 y 11): candidatas activas, descubribles y abiertas a trabajar **para él** (una
 * exclusión las oculta). Solo nombre y titular actuales; nunca contacto ni nada del proceso previo.
 */
public interface ContactableCandidatesPort {

  Map<AccountId, Candidate> contactable(AccountId recruiter, Collection<AccountId> accounts);

  record Candidate(String fullName, String headline) {}
}
