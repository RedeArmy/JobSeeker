package com.usac.jobseeker.job.application.usecase.relinkjobrequirements;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.RequirementSkillLink;
import com.usac.jobseeker.job.application.support.SkillLinkPort;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RequirementSkillLinksPort.Relink;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RequirementSkillLinksPort.SkillRequirement;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-enlaza una tanda con las reglas de `cv`. No emite eventos de vacante ni avanza su versión: el
 * puntaje compara por texto (TD-038), así que re-enlazar no debe recalcular nada.
 */
public class RelinkJobRequirementsService implements RelinkJobRequirementsUseCase {

  private static final String USE_CASE = "relink_job_requirements";

  private final RequirementSkillLinksPort requirements;
  private final SkillLinkPort skills;
  private final UseCaseMetricsPort metrics;

  public RelinkJobRequirementsService(
      RequirementSkillLinksPort requirements, SkillLinkPort skills, UseCaseMetricsPort metrics) {
    this.requirements = Objects.requireNonNull(requirements, "requirements");
    this.skills = Objects.requireNonNull(skills, "skills");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public RelinkedRequirements execute(RelinkJobRequirementsCommand command) {
    List<SkillRequirement> rows = requirements.page(command.after(), command.limit());
    if (rows.isEmpty()) {
      return new RelinkedRequirements(null, 0, 0);
    }
    Map<String, RequirementSkillLink> links =
        skills.link(rows.stream().map(SkillRequirement::skillName).toList());
    int changed =
        requirements.relink(
            rows.stream()
                .map(r -> new Relink(r.id(), r.skillName(), links.get(r.skillName())))
                .toList());
    metrics.count(USE_CASE, changed > 0 ? "changed" : "unchanged");
    return new RelinkedRequirements(rows.getLast().id(), rows.size(), changed);
  }
}
