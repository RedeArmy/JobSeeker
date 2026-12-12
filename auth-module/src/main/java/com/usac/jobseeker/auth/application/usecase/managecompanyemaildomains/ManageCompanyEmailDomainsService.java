package com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains;

import com.usac.jobseeker.auth.application.support.CompanyEmailDomainStorePort;
import com.usac.jobseeker.auth.domain.model.EmailDomain;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Para quien no es operador,
 * o con la bandera apagada, el canal **no existe** (`404`). Un dominio genérico no se acepta nunca.
 * Cada cambio queda en la auditoría en la misma transacción, con el dominio y la empresa pero sin
 * datos de una persona (REQ-P-04).
 */
public class ManageCompanyEmailDomainsService implements ManageCompanyEmailDomainsUseCase {

  private static final String USE_CASE = "manage_company_email_domains";

  private final OperatorPolicyPort operators;
  private final CompanyEmailDomainStorePort domains;
  private final FeatureFlagsPort flags;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Set<String> generic;
  private final Clock clock;

  public ManageCompanyEmailDomainsService(
      OperatorPolicyPort operators,
      CompanyEmailDomainStorePort domains,
      FeatureFlagsPort flags,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Set<String> generic,
      Clock clock) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.domains = Objects.requireNonNull(domains, "domains");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.generic = Set.copyOf(generic);
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public List<String> execute(ManageCompanyEmailDomainsCommand command) {
    if (!operators.isOperator(command.operator())
        || !flags.isEnabledFor(FeatureFlags.RECRUITER_EMAIL_VERIFICATION, command.operator())) {
      metrics.count(USE_CASE, "hidden");
      throw new NotFoundException();
    }
    EmailDomain domain = EmailDomain.of(command.domain(), generic);
    if (command.add()) {
      switch (domains.add(command.companyId(), domain.value(), clock.instant())) {
        case ADDED -> {
          // Se audita abajo.
        }
        case ALREADY_THERE -> {
          // Repetir lo mismo no cambia nada ni deja rastro falso.
          metrics.count(USE_CASE, "unchanged");
          return domains.domainsOf(command.companyId());
        }
        case TAKEN_BY_ANOTHER -> {
          metrics.count(USE_CASE, "conflict");
          throw new AlreadyExistsException();
        }
        case NO_SUCH_COMPANY -> {
          metrics.count(USE_CASE, "not_found");
          throw new NotFoundException();
        }
      }
    } else if (!domains.remove(command.companyId(), domain.value())) {
      metrics.count(USE_CASE, "not_found");
      throw new NotFoundException();
    }
    audit.append(
        new AuditEntry(
            command.operator(),
            command.add() ? "COMPANY_EMAIL_DOMAIN_ADDED" : "COMPANY_EMAIL_DOMAIN_REMOVED",
            "COMPANY",
            command.companyId(),
            Map.of("domain", domain.value())));
    metrics.count(USE_CASE, command.add() ? "added" : "removed");
    return domains.domainsOf(command.companyId());
  }
}
