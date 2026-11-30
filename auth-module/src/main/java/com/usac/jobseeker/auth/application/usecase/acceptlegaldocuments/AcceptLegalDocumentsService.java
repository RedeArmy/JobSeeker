package com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments;

import com.usac.jobseeker.auth.application.support.LegalAcceptanceStorePort;
import com.usac.jobseeker.auth.application.support.LegalPolicy;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo registra si lo que se
 * mostró es exactamente lo vigente: si se publicó otra versión entre medias, responde `STALE_STATE`
 * y la pantalla vuelve a mostrar los documentos nuevos (nadie acepta lo que no vio).
 */
public class AcceptLegalDocumentsService implements AcceptLegalDocumentsUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(AcceptLegalDocumentsService.class);
  private static final String USE_CASE = "accept_legal_documents";

  private final LegalAcceptanceStorePort acceptances;
  private final LegalPolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public AcceptLegalDocumentsService(
      LegalAcceptanceStorePort acceptances,
      LegalPolicy policy,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.acceptances = Objects.requireNonNull(acceptances, "acceptances");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(AcceptLegalDocumentsCommand command) {
    List<AcceptLegalDocumentsCommand.Shown> current =
        policy.required().stream()
            .map(d -> new AcceptLegalDocumentsCommand.Shown(d.kind(), d.version()))
            .toList();
    if (!policy.enabled()
        || current.size() != command.shown().size()
        || !current.containsAll(command.shown())) {
      metrics.count(USE_CASE, "stale");
      throw new StaleStateException();
    }
    List<LegalDocument> accepted = policy.required();
    acceptances.record(command.account(), accepted, clock.instant());
    metrics.count(USE_CASE, "accepted");
    LOG.info("event=legal_documents_accepted documents={} Documentos legales aceptados", current);
  }
}
