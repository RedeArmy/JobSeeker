package com.usac.jobseeker.cv.application.usecase.relinkcandidateskills;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.CandidateSkillLinksPort.Relink;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.CandidateSkillLinksPort.SkillRow;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsQuery;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsUseCase;
import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillLink;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-enlaza una tanda con las mismas reglas que al guardar (`resolveskills`, control D4). No emite
 * `profile.updated`: el puntaje compara por texto (TD-038), así que re-enlazar no cambia ningún
 * puntaje y no debe disparar recálculos.
 */
public class RelinkCandidateSkillsService implements RelinkCandidateSkillsUseCase {

  private static final String USE_CASE = "relink_candidate_skills";

  private final CandidateSkillLinksPort skills;
  private final ResolveSkillsUseCase taxonomy;
  private final UseCaseMetricsPort metrics;

  public RelinkCandidateSkillsService(
      CandidateSkillLinksPort skills, ResolveSkillsUseCase taxonomy, UseCaseMetricsPort metrics) {
    this.skills = Objects.requireNonNull(skills, "skills");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public RelinkedBatch execute(RelinkCandidateSkillsCommand command) {
    List<SkillRow> rows = skills.page(command.after(), command.limit());
    if (rows.isEmpty()) {
      return new RelinkedBatch(null, 0, 0);
    }
    Map<String, SkillLink> links =
        taxonomy.execute(new ResolveSkillsQuery(rows.stream().map(SkillRow::rawName).toList()));
    int changed =
        skills.relink(
            rows.stream()
                .map(r -> new Relink(r.id(), r.rawName(), links.get(r.rawName())))
                .toList());
    metrics.count(USE_CASE, changed > 0 ? "changed" : "unchanged");
    return new RelinkedBatch(rows.getLast().id(), rows.size(), changed);
  }
}
