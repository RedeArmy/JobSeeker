package com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.util.List;
import java.util.Objects;

/**
 * Lo que el reclutador ve de su propia verificación y de las vías para lograrla. Solo
 * identificadores de otras cuentas: quién es cada una lo sabe `cv`, que es quien la muestra.
 *
 * @param method la vía con que se verificó; nulo si no lo está
 * @param emailDomains los dominios de su empresa cuyo correo lo verifica; vacío sin empresa
 * @param unverifiedColleagues los colegas que podría avalar, solo si él puede avalar
 */
public record RecruiterVerificationStatus(
    RecruiterVerification state,
    RecruiterBadge badge,
    VerificationMethod method,
    boolean needsReview,
    boolean inCompany,
    List<String> emailDomains,
    boolean canEndorse,
    long endorsementsGiven,
    int maxEndorsements,
    List<AccountId> unverifiedColleagues) {

  public RecruiterVerificationStatus {
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(badge, "badge");
    emailDomains = List.copyOf(emailDomains);
    unverifiedColleagues = List.copyOf(unverifiedColleagues);
  }
}
