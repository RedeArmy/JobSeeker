package com.usac.jobseeker.auth.application.usecase.reviewcompanymembership;

import static com.usac.jobseeker.common.application.outbox.OutboxEvent.FIRST_EVENT_VERSION;

import com.usac.jobseeker.auth.application.support.CompanyDeparture;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.domain.event.CompanyMemberJoined;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Como en la verificación de
 * reclutadores (ADR-0029): solo un operador (para los demás, `404`), nunca sobre sí mismo, y cada
 * decisión queda en la auditoría. Sin solicitud o pertenencia que decidir, `404`.
 */
public class ReviewCompanyMembershipService implements ReviewCompanyMembershipUseCase {

  private static final String USE_CASE = "review_company_membership";
  private static final String AUDIT_TARGET = "ACCOUNT";

  private final OperatorPolicyPort operators;
  private final Stores stores;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  public ReviewCompanyMembershipService(
      OperatorPolicyPort operators,
      Stores stores,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.stores = Objects.requireNonNull(stores, "stores");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public void execute(ReviewCompanyMembershipCommand command) {
    if (!operators.isOperator(command.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    if (command.operator().equals(command.target())) {
      metrics.count(USE_CASE, "self_review");
      throw new ValidationFailedException(
          List.of(new FieldViolation("accountId", "SELF_REVIEW_FORBIDDEN")));
    }
    Instant now = clock.instant();
    boolean done =
        switch (command.decision()) {
          case APPROVE -> approved(command.target(), now);
          case REJECT -> stores.companies().reject(command.target(), now);
          case REMOVE -> stores.departure().leave(command.target(), now);
        };
    if (!done) {
      metrics.count(USE_CASE, "nothing");
      throw new NotFoundException();
    }
    stores.notices().add(command.target(), noticeFor(command.decision()), now);
    audit.append(
        new AuditEntry(
            command.operator(),
            "COMPANY_MEMBERSHIP_REVIEWED",
            AUDIT_TARGET,
            command.target().value(),
            Map.of("decision", command.decision().name())));
    metrics.count(USE_CASE, command.decision().name().toLowerCase(Locale.ROOT));
  }

  // BR-APPQ-12: al entrar en la empresa, sus preguntas guardadas personales pasan a ella; `job` lo
  // hace al recibir el evento, en la misma transacción que aprueba.
  private boolean approved(AccountId account, Instant now) {
    Optional<CompanyMembership> membership = stores.companies().approve(account, now);
    membership.ifPresent(
        m ->
            stores
                .events()
                .publish(
                    new OutboxEvent(
                        ids.get(),
                        CompanyMemberJoined.AGGREGATE_TYPE,
                        account.value(),
                        now.toEpochMilli(),
                        CompanyMemberJoined.EVENT_TYPE,
                        FIRST_EVENT_VERSION,
                        CompanyMemberJoined.payload(account, m.companyId()),
                        MDC.get("traceId"))));
    return membership.isPresent();
  }

  private static NoticeType noticeFor(ReviewCompanyMembershipCommand.Decision decision) {
    return switch (decision) {
      case APPROVE -> NoticeType.MEMBERSHIP_APPROVED;
      case REJECT -> NoticeType.MEMBERSHIP_REJECTED;
      case REMOVE -> NoticeType.REMOVED_FROM_COMPANY;
    };
  }

  /** Dónde escribe la decisión; agrupados para no pasar de siete parámetros. */
  public record Stores(
      CompanyStorePort companies,
      NoticeStorePort notices,
      CompanyDeparture departure,
      DomainEventPublisherPort events) {}
}
