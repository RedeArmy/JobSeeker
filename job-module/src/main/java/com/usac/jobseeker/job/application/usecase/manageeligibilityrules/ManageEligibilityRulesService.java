package com.usac.jobseeker.job.application.usecase.manageeligibilityrules;

import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRules;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La versión de la vacante se
 * avanza antes de escribir las reglas, como con los requisitos: si otra edición ya la avanzó, esta
 * falla sin tocar nada. No publica ningún evento: las reglas no tocan el score (BR-ELIG-06), así
 * que `matching` no tiene nada que recalcular, y el listado las evalúa en cada consulta. Cambiar
 * las reglas no es retroactivo: las postulaciones ya enviadas se conservan (BR-ELIG-07).
 */
public class ManageEligibilityRulesService implements ManageEligibilityRulesUseCase {

  private static final String USE_CASE = "manage_eligibility_rules";

  private final EligibilityRulesStorePort rules;
  private final JobChange change;
  private final Clock clock;

  public ManageEligibilityRulesService(
      EligibilityRulesStorePort rules, JobChange change, Clock clock) {
    this.rules = Objects.requireNonNull(rules, "rules");
    this.change = Objects.requireNonNull(change, "change");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public EligibilityRulesView execute(ManageEligibilityRulesCommand command) {
    change.requireRecruiter(USE_CASE, command.owner());
    JobPosting current = change.requireOwned(USE_CASE, command.owner(), command.id());
    change.requireVersion(USE_CASE, current, command.expectedVersion());
    // Una archivada ya no se lista ni recibe postulaciones: sus reglas no filtrarían nada.
    if (!current.status().isEditable()) {
      throw change.failed(USE_CASE, "invalid_state", new InvalidStateException());
    }
    List<EligibilityRule> wanted =
        change.guarded(USE_CASE, () -> EligibilityRules.of(command.rules()));
    List<EligibilityRule> stored = rules.findByPosting(current.id());
    if (wanted.equals(stored)) {
      change.done(USE_CASE, "unchanged");
      return new EligibilityRulesView(current, stored);
    }
    JobPosting touched = change.guarded(USE_CASE, () -> current.touched(clock.instant()));
    change.save(USE_CASE, touched, command.expectedVersion());
    rules.replace(touched.id(), wanted);
    change.done(USE_CASE, "replaced");
    return new EligibilityRulesView(touched, wanted);
  }
}
