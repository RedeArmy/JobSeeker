package com.usac.jobseeker.job.infrastructure.adapter.out.cv;

import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsQuery;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsUseCase;
import com.usac.jobseeker.job.application.support.RequirementSkillLink;
import com.usac.jobseeker.job.application.support.SkillLinkPort;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * El enlace a la taxonomía lo decide `cv`, su dueño (ADR-0019); `job` solo lo guarda. Se traduce a
 * un tipo propio para que ninguna clase de `cv` cruce a la aplicación de `job`; es un componente,
 * como `CvCandidateFacts`, porque solo un adaptador puede tocar otro módulo (ARCH-04).
 */
@Component
public class CvSkillLinks implements SkillLinkPort {

  private final ResolveSkillsUseCase resolve;

  public CvSkillLinks(ResolveSkillsUseCase resolve) {
    this.resolve = resolve;
  }

  @Override
  public Map<String, RequirementSkillLink> link(Collection<String> names) {
    Map<String, RequirementSkillLink> links = new HashMap<>();
    resolve
        .execute(new ResolveSkillsQuery(List.copyOf(names)))
        .forEach(
            (name, link) ->
                links.put(
                    name,
                    new RequirementSkillLink(
                        link.skillId(), link.method(), link.taxonomyVersion())));
    return links;
  }
}
