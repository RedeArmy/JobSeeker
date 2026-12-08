package com.usac.jobseeker.cv.application.usecase.replacecandidateskills;

import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.CandidateProfileView;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsQuery;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsUseCase;
import com.usac.jobseeker.cv.domain.event.ProfileUpdated;
import com.usac.jobseeker.cv.domain.model.CandidateSkill;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La capacidad, la versión,
 * el evento, la métrica y el log los pone {@link CandidateChange}, igual para los tres conjuntos;
 * aquí solo queda lo propio de habilidades: validar el conjunto y escribirlo.
 */
public class ReplaceCandidateSkillsService implements ReplaceCandidateSkillsUseCase {

  private static final String USE_CASE = "replace_candidate_skills";

  private final CandidateSkillsStorePort items;
  private final CandidateChange change;
  private final ResolveSkillsUseCase taxonomy;

  public ReplaceCandidateSkillsService(
      CandidateSkillsStorePort items, CandidateChange change, ResolveSkillsUseCase taxonomy) {
    this.items = Objects.requireNonNull(items, "items");
    this.change = Objects.requireNonNull(change, "change");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
  }

  @Override
  @Transactional
  public CandidateProfileView execute(ReplaceCandidateSkillsCommand c) {
    // La capacidad se comprueba antes que los datos: quien no puede actuar no debe saber qué
    // reglas incumpliría (BR-ACCT-04).
    change.requireCandidate(USE_CASE, c.accountId());
    List<CandidateSkill> clean = change.validated(USE_CASE, () -> CandidateSkill.setOf(c.skills()));
    return change.apply(
        USE_CASE,
        c.accountId(),
        c.expectedVersion(),
        ProfileUpdated.CHANGE_SKILLS,
        stored -> new HashSet<>(stored.skills()).equals(new HashSet<>(clean)),
        // ADR-0019: el enlace se guarda junto al texto en la misma transacción; el texto no cambia.
        profile ->
            items.replaceSkills(
                profile,
                clean,
                taxonomy.execute(
                    new ResolveSkillsQuery(clean.stream().map(CandidateSkill::name).toList()))));
  }
}
