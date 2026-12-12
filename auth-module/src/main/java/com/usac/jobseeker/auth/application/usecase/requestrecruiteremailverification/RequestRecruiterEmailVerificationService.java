package com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification;

import static com.usac.jobseeker.common.application.outbox.OutboxEvent.FIRST_EVENT_VERSION;

import com.usac.jobseeker.auth.application.support.CompanyEmailDomainStorePort;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEmailChallengeStorePort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.event.RecruiterEmailChallengeRequested;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.EmailDomain;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo se acepta una
 * dirección de un dominio que un operador aprobó para **la empresa activa de la cuenta**: un correo
 * cualquiera no prueba nada. Pedir otro invalida el anterior (uno vigente por cuenta) y se limita
 * por día. El log y la métrica no llevan la dirección (BR-DATA-01).
 */
public class RequestRecruiterEmailVerificationService
    implements RequestRecruiterEmailVerificationUseCase {

  private static final String USE_CASE = "request_recruiter_email_verification";
  private static final String EMAIL = "email";
  private static final int MAX_ADDRESS_LENGTH = 254;

  private final FeatureFlagsPort flags;
  private final RecruiterVerificationReadPort verifications;
  private final CompanyStorePort companies;
  private final CompanyEmailDomainStorePort domains;
  private final RecruiterEmailChallengeStorePort challenges;
  private final DomainEventPublisherPort events;
  private final EmailSenderPort sender;
  private final UseCaseMetricsPort metrics;
  private final Settings settings;
  private final Supplier<UUID> ids;

  /** Lo configurable de este caso de uso. */
  public record Settings(Clock clock, Duration validity, int maxPerDay) {

    public Settings {
      Objects.requireNonNull(clock, "clock");
      Objects.requireNonNull(validity, "validity");
      if (validity.isZero() || validity.isNegative() || maxPerDay <= 0) {
        throw new IllegalArgumentException("la vigencia y el tope diario deben ser positivos");
      }
    }
  }

  @SuppressWarnings({"PMD.ExcessiveParameterList", "java:S107"}) // un puerto por colaborador
  public RequestRecruiterEmailVerificationService(
      FeatureFlagsPort flags,
      RecruiterVerificationReadPort verifications,
      CompanyStorePort companies,
      CompanyEmailDomainStorePort domains,
      RecruiterEmailChallengeStorePort challenges,
      DomainEventPublisherPort events,
      EmailSenderPort sender,
      UseCaseMetricsPort metrics,
      Settings settings,
      Supplier<UUID> ids) {
    this.flags = Objects.requireNonNull(flags, "flags");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
    this.companies = Objects.requireNonNull(companies, "companies");
    this.domains = Objects.requireNonNull(domains, "domains");
    this.challenges = Objects.requireNonNull(challenges, "challenges");
    this.events = Objects.requireNonNull(events, "events");
    this.sender = Objects.requireNonNull(sender, "sender");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public Result execute(RequestRecruiterEmailVerificationCommand command) {
    if (!flags.isEnabledFor(FeatureFlags.RECRUITER_EMAIL_VERIFICATION, command.account())) {
      metrics.count(USE_CASE, "disabled");
      throw new NotFoundException();
    }
    RecruiterVerification current =
        verifications
            .findOfActiveRecruiter(command.account())
            .filter(v -> v != RecruiterVerification.SUSPENDED)
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "forbidden");
                  return new ForbiddenCapabilityException();
                });
    if (current == RecruiterVerification.VERIFIED) {
      throw refused("ALREADY_VERIFIED");
    }
    CompanyMembership membership =
        companies
            .liveMembership(command.account())
            .filter(CompanyMembership::isActive)
            .orElseThrow(() -> refused("NO_COMPANY"));
    List<String> allowed = domains.domainsOf(membership.companyId());
    if (allowed.isEmpty()) {
      throw refused("NO_DOMAINS");
    }
    String address = clean(command.address());
    String domain = EmailDomain.domainOf(address).orElseThrow(() -> refused("INVALID"));
    if (!allowed.contains(domain)) {
      throw refused("WRONG_DOMAIN");
    }
    if (!sender.isAvailable()) {
      metrics.count(USE_CASE, "no_provider");
      throw new UpstreamUnavailableException("mail", null);
    }
    Instant now = settings.clock().instant();
    if (challenges.countCreatedSince(command.account(), now.minus(Duration.ofDays(1)))
        >= settings.maxPerDay()) {
      throw refused("TOO_MANY");
    }
    RecruiterEmailChallenge challenge =
        RecruiterEmailChallenge.open(
            ids.get(),
            command.account(),
            membership.companyId(),
            address,
            now,
            now.plus(settings.validity()));
    challenges.replacePending(challenge, now);
    events.publish(
        new OutboxEvent(
            ids.get(),
            RecruiterEmailChallengeRequested.AGGREGATE_TYPE,
            challenge.id(),
            now.toEpochMilli(),
            RecruiterEmailChallengeRequested.EVENT_TYPE,
            FIRST_EVENT_VERSION,
            RecruiterEmailChallengeRequested.payload(challenge.id()),
            MDC.get("traceId")));
    metrics.count(USE_CASE, "requested");
    return new Result(challenge.id(), challenge.expiresAt());
  }

  // Sin espacios ni saltos de línea dentro: la dirección acaba en la cabecera `To` del correo.
  private String clean(String raw) {
    String address = raw == null ? "" : raw.strip();
    if (address.isEmpty()
        || address.length() > MAX_ADDRESS_LENGTH
        || address.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
      throw refused("INVALID");
    }
    return address;
  }

  private ValidationFailedException refused(String code) {
    metrics.count(USE_CASE, code.toLowerCase(java.util.Locale.ROOT));
    return new ValidationFailedException(List.of(new FieldViolation(EMAIL, code)));
  }
}
