package com.usac.jobseeker.cv.application.usecase.resolveskills;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.rules.SkillNames;
import com.usac.jobseeker.cv.domain.model.SkillLinker;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * El escalón 1 del ADR-0019 sobre un lote de textos, con dos lecturas en total. Sin una importación
 * no hay versión que registrar, así que no se enlaza nada: el texto sigue puntuando igual (decisión
 * 7).
 */
public class ResolveSkillsService implements ResolveSkillsUseCase {

  private static final String USE_CASE = "resolve_skills";

  private final SkillTaxonomyLookupPort taxonomy;
  private final UseCaseMetricsPort metrics;

  public ResolveSkillsService(SkillTaxonomyLookupPort taxonomy, UseCaseMetricsPort metrics) {
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  public Map<String, SkillLink> execute(ResolveSkillsQuery query) {
    Map<String, String> keyOf = new LinkedHashMap<>();
    for (String name : query.names()) {
      String key = SkillNames.key(name);
      if (!key.isEmpty()) {
        keyOf.put(name, key);
      }
    }
    Optional<String> version = keyOf.isEmpty() ? Optional.empty() : taxonomy.currentVersion();
    if (version.isEmpty()) {
      metrics.count(USE_CASE, "skipped");
      return Map.of();
    }
    List<String> keys = keyOf.values().stream().distinct().toList();
    Map<String, Set<UUID>> concepts = taxonomy.linkableConcepts(keys);
    Set<String> blocked = taxonomy.blocked(keys);
    Map<String, SkillLink> links = new HashMap<>();
    keyOf.forEach(
        (name, key) ->
            SkillLinker.link(concepts.getOrDefault(key, Set.of()), blocked.contains(key))
                .ifPresent(
                    id ->
                        links.put(name, new SkillLink(id, SkillLink.EXACT_LABEL, version.get()))));
    metrics.count(USE_CASE, "resolved");
    return links;
  }
}
