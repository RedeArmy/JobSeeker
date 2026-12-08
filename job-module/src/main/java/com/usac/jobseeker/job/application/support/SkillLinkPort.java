package com.usac.jobseeker.job.application.support;

import java.util.Collection;
import java.util.Map;

/**
 * Pide a `cv`, dueño de la taxonomía, el enlace de unos nombres de habilidad. Un nombre ambiguo,
 * bloqueado o desconocido no figura en el resultado y queda como texto libre (control D4).
 */
public interface SkillLinkPort {

  /** Por nombre tal como se escribió, su enlace; en una sola consulta. */
  Map<String, RequirementSkillLink> link(Collection<String> names);
}
