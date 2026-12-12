package com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus;

import com.usac.jobseeker.auth.application.support.CompanyEmailDomainStorePort;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEndorsementStorePort;
import com.usac.jobseeker.auth.application.support.VerificationBasisStorePort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Con la bandera apagada solo
 * muestra el estado y la insignia: ni dominios ni colegas ni avales, porque esas vías no existen.
 */
public class GetRecruiterVerificationStatusService
    implements GetRecruiterVerificationStatusUseCase {

  private final FeatureFlagsPort flags;
  private final RecruiterVerificationReadPort verifications;
  private final VerificationBasisStorePort bases;
  private final CompanyStorePort companies;
  private final CompanyEmailDomainStorePort domains;
  private final RecruiterEndorsementStorePort endorsements;
  private final int maxEndorsements;

  @SuppressWarnings({"PMD.ExcessiveParameterList", "java:S107"}) // un puerto por colaborador
  public GetRecruiterVerificationStatusService(
      FeatureFlagsPort flags,
      RecruiterVerificationReadPort verifications,
      VerificationBasisStorePort bases,
      CompanyStorePort companies,
      CompanyEmailDomainStorePort domains,
      RecruiterEndorsementStorePort endorsements,
      int maxEndorsements) {
    this.flags = Objects.requireNonNull(flags, "flags");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
    this.bases = Objects.requireNonNull(bases, "bases");
    this.companies = Objects.requireNonNull(companies, "companies");
    this.domains = Objects.requireNonNull(domains, "domains");
    this.endorsements = Objects.requireNonNull(endorsements, "endorsements");
    this.maxEndorsements = maxEndorsements;
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterVerificationStatus execute(AccountId account) {
    RecruiterVerification state =
        verifications.findOfActiveRecruiter(account).orElseThrow(ForbiddenCapabilityException::new);
    Optional<VerificationBasis> basis =
        state == RecruiterVerification.VERIFIED ? bases.find(account) : Optional.empty();
    RecruiterBadge badge =
        state == RecruiterVerification.VERIFIED
            ? basis.map(b -> b.kind().badge()).orElse(RecruiterBadge.COMPANY)
            : RecruiterBadge.NONE;
    // Una verificada sin fila es la de un operador (anterior a las vías nuevas).
    VerificationMethod method =
        state == RecruiterVerification.VERIFIED
            ? basis.map(VerificationBasis::method).orElse(VerificationMethod.OPERATOR)
            : null;
    Optional<CompanyMembership> membership =
        companies.liveMembership(account).filter(CompanyMembership::isActive);
    boolean enabled = flags.isEnabledFor(FeatureFlags.RECRUITER_EMAIL_VERIFICATION, account);
    List<String> emailDomains =
        enabled && membership.isPresent()
            ? domains.domainsOf(membership.get().companyId())
            : List.of();
    boolean canEndorse =
        enabled
            && membership.isPresent()
            && state == RecruiterVerification.VERIFIED
            && basis.map(VerificationBasis::canEndorse).orElse(true);
    List<AccountId> colleagues = new ArrayList<>();
    long given = 0;
    if (canEndorse) {
      given = endorsements.countActiveGivenBy(account);
      for (AccountId colleague : companies.activeMembers(membership.get().companyId())) {
        if (!colleague.equals(account)
            && verifications.findOfActiveRecruiter(colleague).orElse(null)
                == RecruiterVerification.UNVERIFIED) {
          colleagues.add(colleague);
        }
      }
    }
    return new RecruiterVerificationStatus(
        state,
        badge,
        method,
        basis.map(VerificationBasis::needsReview).orElse(false),
        membership.isPresent(),
        emailDomains,
        canEndorse,
        given,
        maxEndorsements,
        colleagues);
  }
}
