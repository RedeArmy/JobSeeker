package com.usac.jobseeker.auth.application.usecase.exportmydata;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Una sola transacción para
 * que las secciones sean una foto coherente; cada exportación queda auditada (REQ-P-04).
 */
public class ExportMyDataService implements ExportMyDataUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ExportMyDataService.class);
  private static final String USE_CASE = "export_my_data";

  private final List<PersonalDataPort> sources;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public ExportMyDataService(
      List<PersonalDataPort> sources, AuditPort audit, UseCaseMetricsPort metrics, Clock clock) {
    this.sources = List.copyOf(sources);
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public PersonalDataExport execute(ExportMyDataQuery query) {
    Map<String, String> sections = new TreeMap<>();
    List<ExportedFile> files = new ArrayList<>();
    for (PersonalDataPort source : sources) {
      source
          .sections(query.account())
          .forEach(
              (name, json) -> {
                // Dos módulos con la misma sección sería perder datos en silencio.
                if (sections.put(name, json) != null) {
                  throw new IllegalStateException("sección repetida: " + name);
                }
              });
      files.addAll(source.files(query.account()));
    }
    audit.append(
        new AuditEntry(
            query.account(),
            "ACCOUNT_DATA_EXPORTED",
            "ACCOUNT",
            query.account().value(),
            Map.of()));
    metrics.count(USE_CASE, "exported");
    LOG.info("event=account_data_exported sections={} Datos exportados", sections.size());
    return new PersonalDataExport(clock.instant(), sections, files);
  }
}
