package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de las denuncias (REQ-P-05). */
public interface AbuseReportStorePort {

  /** `false`, sin escribir, si esa persona ya tiene una denuncia abierta sobre ese objetivo. */
  boolean insertIfNoneOpen(AbuseReport report);

  Optional<AbuseReport> findById(UUID id);

  /** Las de un estado, las más antiguas primero. */
  List<AbuseReport> findByStatus(ReportStatus status, long offset, int limit);

  /** Cierra la denuncia solo si sigue abierta; `false` si otro operador se adelantó. */
  boolean resolveIfOpen(
      UUID id, ReportStatus decision, AccountId operator, String note, Instant now);
}
