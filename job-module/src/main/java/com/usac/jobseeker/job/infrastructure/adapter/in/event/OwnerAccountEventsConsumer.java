package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.auth.domain.event.AccountDeletionStateChanged;
import com.usac.jobseeker.auth.domain.event.CompanyMemberLeft;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsCommand;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsUseCase;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reacciona a los eventos públicos de `auth` sobre la cuenta dueña (BR-JOB-23 a 25). La cuenta es
 * el agregado; solo la salida de una empresa necesita leer la carga.
 */
public class OwnerAccountEventsConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(OwnerAccountEventsConsumer.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Set<String> HANDLED =
      Set.of(
          AccountDeletionStateChanged.REQUESTED,
          AccountDeletionStateChanged.CANCELLED,
          AccountAnonymized.EVENT_TYPE,
          CompanyMemberLeft.EVENT_TYPE);

  private final ReassignOwnerPostingsUseCase reassign;

  public OwnerAccountEventsConsumer(ReassignOwnerPostingsUseCase reassign) {
    this.reassign = reassign;
  }

  @Override
  public String name() {
    return "job-reassign-owner-postings";
  }

  @Override
  public boolean handles(String eventType) {
    return HANDLED.contains(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    AccountId owner = new AccountId(event.aggregateId());
    if (CompanyMemberLeft.EVENT_TYPE.equals(event.eventType())) {
      leftCompany(owner, event.payload()).ifPresent(reassign::execute);
    } else if (AccountAnonymized.EVENT_TYPE.equals(event.eventType())) {
      reassign.execute(new ReassignOwnerPostingsCommand.Anonymized(owner));
    } else {
      reassign.execute(new ReassignOwnerPostingsCommand.DeletionStateChanged(owner));
    }
  }

  private static Optional<ReassignOwnerPostingsCommand> leftCompany(
      AccountId owner, String payload) {
    try {
      JsonNode body = JSON.readTree(payload);
      UUID company = UUID.fromString(body.path("companyId").asString());
      Optional<AccountId> backup =
          body.has("backupId")
              ? Optional.of(AccountId.fromSubject(body.path("backupId").asString()))
              : Optional.empty();
      return Optional.of(new ReassignOwnerPostingsCommand.LeftCompany(owner, company, backup));
    } catch (IllegalArgumentException | JacksonException _) {
      // Una carga ilegible nunca mejorará con reintentos: se deja constancia y se da por hecha.
      LOG.error("event=company_departure_event_invalid Evento de salida de empresa ilegible");
      return Optional.empty();
    }
  }
}
