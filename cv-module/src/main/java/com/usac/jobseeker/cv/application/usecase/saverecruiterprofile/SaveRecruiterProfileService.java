package com.usac.jobseeker.cv.application.usecase.saverecruiterprofile;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.domain.model.RecruiterDetails;
import com.usac.jobseeker.cv.domain.model.RecruiterProfile;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). No publica evento: la
 * empresa y la especialización no entran al score de nadie (BR-ACCT-07), y lo que se ve afuera se
 * lee al momento. Ni el log ni la métrica llevan los datos (BR-DATA-01).
 */
public class SaveRecruiterProfileService implements SaveRecruiterProfileUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(SaveRecruiterProfileService.class);
  private static final String USE_CASE = "save_recruiter_profile";

  private final RecruiterProfileStorePort profiles;
  private final RecruiterCapabilityPort capabilities;
  private final UseCaseMetricsPort metrics;
  private final Stamp stamp;

  public SaveRecruiterProfileService(
      RecruiterProfileStorePort profiles,
      RecruiterCapabilityPort capabilities,
      UseCaseMetricsPort metrics,
      Stamp stamp) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.stamp = Objects.requireNonNull(stamp, "stamp");
  }

  @Override
  @Transactional
  public RecruiterProfileView execute(SaveRecruiterProfileCommand command) {
    if (!capabilities.isRecruiter(command.accountId())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    RecruiterDetails details = validated(command);
    Optional<RecruiterProfile> current = profiles.findByAccount(command.accountId());
    if (current.isEmpty()) {
      return create(command, details);
    }
    RecruiterProfile existing = current.get();
    if (existing.version() != command.expectedVersion()) {
      throw stale();
    }
    // Guardar lo mismo con la versión vigente no cambia nada: un doble clic no sube la versión.
    if (existing.details().equals(details)) {
      metrics.count(USE_CASE, "unchanged");
      return RecruiterProfileView.of(details, existing.version());
    }
    RecruiterProfile edited = existing.edit(details, stamp.clock().instant());
    if (!profiles.updateIfVersion(edited, command.expectedVersion())) {
      throw stale();
    }
    return saved(edited, "updated");
  }

  private RecruiterDetails validated(SaveRecruiterProfileCommand command) {
    try {
      return RecruiterDetails.of(command.company(), command.specializations());
    } catch (ValidationFailedException invalid) {
      metrics.count(USE_CASE, "invalid");
      throw invalid;
    }
  }

  // La versión 0 es la de «aún no existe»: si otra petición la creó a la vez, esta pierde.
  private RecruiterProfileView create(
      SaveRecruiterProfileCommand command, RecruiterDetails details) {
    if (command.expectedVersion() != 0) {
      throw stale();
    }
    RecruiterProfile created =
        RecruiterProfile.create(
            stamp.ids().get(), command.accountId(), details, stamp.clock().instant());
    if (!profiles.insert(created)) {
      throw stale();
    }
    return saved(created, "created");
  }

  private RecruiterProfileView saved(RecruiterProfile profile, String outcome) {
    metrics.count(USE_CASE, outcome);
    LOG.info("event=recruiter_profile_saved outcome={} Perfil de reclutador guardado", outcome);
    return RecruiterProfileView.of(profile.details(), profile.version());
  }

  private StaleStateException stale() {
    metrics.count(USE_CASE, "stale");
    return new StaleStateException();
  }
}
