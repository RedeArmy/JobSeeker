package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.SkillNames;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * La taxonomía completa que deja una importación: los conceptos de ESCO unidos por URI entre
 * idiomas, más la semilla local (ADR-0019, `tdd/cv-module.md` §10.9). Se arma entera antes de
 * escribir nada, para que un archivo o una semilla inconsistentes no dejen la taxonomía a medias.
 */
public final class SkillTaxonomy {

  private static final String SEED = "seed";
  private static final Pattern LOCAL_KEY = Pattern.compile("[a-z0-9+#-]{1,60}");

  private final Map<String, Set<TaxonomyLabel>> escoById;
  private final Map<String, Set<TaxonomyLabel>> localById;
  private final List<LocalSeed.Label> localLabelsList;
  private final Map<String, String> blockedKeys;

  private SkillTaxonomy(
      Map<String, Set<TaxonomyLabel>> esco,
      Map<String, Set<TaxonomyLabel>> local,
      List<LocalSeed.Label> localLabels,
      Map<String, String> blocked) {
    this.escoById = esco;
    this.localById = local;
    this.localLabelsList = localLabels;
    this.blockedKeys = blocked;
  }

  /**
   * Une los conceptos de todos los archivos y valida la semilla contra ellos. Las etiquetas vacías,
   * demasiado largas o repetidas se descartan; una semilla que apunta a un concepto que no vino es
   * un error de curación y detiene la importación.
   */
  public static SkillTaxonomy of(List<EscoConcept> concepts, LocalSeed seed) {
    Map<String, Set<TaxonomyLabel>> esco = escoOf(concepts);
    List<FieldViolation> violations = new ArrayList<>();
    if (esco.isEmpty()) {
      violations.add(new FieldViolation("files", "EMPTY"));
    }
    Map<String, Set<TaxonomyLabel>> local = localOf(seed, violations);
    List<LocalSeed.Label> localLabels = localLabelsOf(seed, esco, violations);
    Map<String, String> blocked = blockedOf(seed, violations);
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new SkillTaxonomy(esco, local, localLabels, blocked);
  }

  private static Map<String, Set<TaxonomyLabel>> escoOf(List<EscoConcept> concepts) {
    Map<String, Set<TaxonomyLabel>> esco = new LinkedHashMap<>();
    for (EscoConcept concept : concepts) {
      Set<TaxonomyLabel> labels = esco.computeIfAbsent(concept.uri(), u -> new LinkedHashSet<>());
      concept.labels().stream().filter(TaxonomyLabel::usable).forEach(labels::add);
    }
    return esco;
  }

  private static Map<String, Set<TaxonomyLabel>> localOf(
      LocalSeed seed, List<FieldViolation> violations) {
    Map<String, Set<TaxonomyLabel>> local = new LinkedHashMap<>();
    for (LocalSeed.Concept concept : seed.concepts()) {
      if (!LOCAL_KEY.matcher(concept.key()).matches() || local.containsKey(concept.key())) {
        violations.add(new FieldViolation(SEED, "INVALID_LOCAL_KEY"));
        continue;
      }
      Set<TaxonomyLabel> labels = new LinkedHashSet<>();
      concept.labels().stream().filter(TaxonomyLabel::usable).forEach(labels::add);
      if (labels.isEmpty()) {
        violations.add(new FieldViolation(SEED, "LOCAL_CONCEPT_WITHOUT_LABELS"));
      }
      local.put(concept.key(), labels);
    }
    return local;
  }

  // Sin repetir: la tabla no admite la misma etiqueta dos veces en un concepto.
  private static List<LocalSeed.Label> localLabelsOf(
      LocalSeed seed, Map<String, Set<TaxonomyLabel>> esco, List<FieldViolation> violations) {
    Set<LocalSeed.Label> localLabels = new LinkedHashSet<>();
    for (LocalSeed.Label label : seed.labels()) {
      if (!esco.containsKey(label.escoUri())) {
        violations.add(new FieldViolation(SEED, "UNKNOWN_CONCEPT"));
      } else if (label.label().usable()) {
        localLabels.add(label);
      }
    }
    return List.copyOf(localLabels);
  }

  private static Map<String, String> blockedOf(LocalSeed seed, List<FieldViolation> violations) {
    Map<String, String> blocked = new LinkedHashMap<>();
    for (LocalSeed.Blocked entry : seed.blocked()) {
      String key = SkillNames.key(entry.key());
      if (key.isEmpty() || entry.reason().isBlank()) {
        violations.add(new FieldViolation(SEED, "INVALID_BLOCK"));
      } else {
        blocked.put(key, entry.reason().strip());
      }
    }
    return blocked;
  }

  /** Por URI de ESCO, sus etiquetas sin repetir. */
  public Map<String, Set<TaxonomyLabel>> esco() {
    return escoById;
  }

  /** Por clave local, sus etiquetas (todas de tipo `LOCAL` al guardarse). */
  public Map<String, Set<TaxonomyLabel>> local() {
    return localById;
  }

  public List<LocalSeed.Label> localLabels() {
    return localLabelsList;
  }

  /** Clave normalizada → motivo. */
  public Map<String, String> blocked() {
    return blockedKeys;
  }

  public int concepts() {
    return escoById.size() + localById.size();
  }

  public int labels() {
    return escoById.values().stream().mapToInt(Set::size).sum()
        + localById.values().stream().mapToInt(Set::size).sum()
        + localLabelsList.size();
  }
}
