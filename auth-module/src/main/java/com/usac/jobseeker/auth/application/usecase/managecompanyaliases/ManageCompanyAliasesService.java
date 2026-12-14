package com.usac.jobseeker.auth.application.usecase.managecompanyaliases;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort;
import com.usac.jobseeker.auth.domain.event.CompanyAliasesChanged;
import com.usac.jobseeker.auth.domain.model.CompanyNameKey;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Para quien no es operador,
 * o con la bandera apagada, el canal **no existe** (`404`). Cada cambio queda en la auditoría (la
 * empresa como objetivo; el texto libre del alias no entra en ella, vive en su tabla) y publica
 * `company.aliases_changed` en la misma transacción, para que `cv` vuelva a enlazar los empleos
 * afectados (ADR-0016, ADR-0035 D4). Repetir lo mismo no cambia nada ni deja rastro falso.
 */
public class ManageCompanyAliasesService implements ManageCompanyAliasesUseCase {

  private static final String USE_CASE = "manage_company_aliases";

  private final OperatorPolicyPort operators;
  private final CompanyAliasStorePort aliases;
  private final FeatureFlagsPort flags;
  private final AuditPort audit;
  private final DomainEventPublisherPort events;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  /** Lo que un cambio deja escrito; agrupado para no pasar de siete parámetros. */
  public record Trail(AuditPort audit, DomainEventPublisherPort events) {}

  public ManageCompanyAliasesService(
      OperatorPolicyPort operators,
      CompanyAliasStorePort aliases,
      FeatureFlagsPort flags,
      Trail trail,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.aliases = Objects.requireNonNull(aliases, "aliases");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.audit = Objects.requireNonNull(trail.audit(), "audit");
    this.events = Objects.requireNonNull(trail.events(), "events");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public List<CompanyAliasStorePort.Alias> execute(ManageCompanyAliasesCommand command) {
    if (!operators.isOperator(command.operator())
        || !flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, command.operator())) {
      metrics.count(USE_CASE, "hidden");
      throw new NotFoundException();
    }
    String key = CompanyNameKey.of(command.alias());
    Instant now = clock.instant();
    if (command.add()) {
      switch (aliases.add(command.companyId(), key, command.alias().strip(), now)) {
        case ADDED -> {
          // Se audita y se publica abajo.
        }
        case ALREADY_THERE -> {
          metrics.count(USE_CASE, "unchanged");
          return aliases.aliasesOf(command.companyId());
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
    } else if (!aliases.remove(command.companyId(), key)) {
      metrics.count(USE_CASE, "not_found");
      throw new NotFoundException();
    }
    audit.append(
        new AuditEntry(
            command.operator(),
            command.add() ? "COMPANY_ALIAS_ADDED" : "COMPANY_ALIAS_REMOVED",
            "COMPANY",
            command.companyId(),
            Map.of()));
    events.publish(
        new OutboxEvent(
            ids.get(),
            CompanyAliasesChanged.AGGREGATE_TYPE,
            command.companyId(),
            now.toEpochMilli(),
            CompanyAliasesChanged.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            CompanyAliasesChanged.payload(command.companyId()),
            MDC.get("traceId")));
    metrics.count(USE_CASE, command.add() ? "added" : "removed");
    return aliases.aliasesOf(command.companyId());
  }
}
