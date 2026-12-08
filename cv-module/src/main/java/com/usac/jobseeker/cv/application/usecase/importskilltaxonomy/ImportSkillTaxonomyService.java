package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import com.usac.jobseeker.cv.domain.model.EscoConcept;
import com.usac.jobseeker.cv.domain.model.LocalSeed;
import com.usac.jobseeker.cv.domain.model.SkillTaxonomy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa una versión de ESCO con la semilla local, en una transacción: o queda todo o nada
 * (`tdd/cv-module.md` §10.9). Registra versión y hashes (control D2) y avisa por la bandeja para
 * que `cv` y `job` re-enlacen lo ya guardado. Repetir la misma importación no hace nada.
 */
public class ImportSkillTaxonomyService implements ImportSkillTaxonomyUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ImportSkillTaxonomyService.class);
  private static final String USE_CASE = "import_skill_taxonomy";
  private static final Pattern VERSION = Pattern.compile("v\\d+\\.\\d+(\\.\\d+)?");

  private final TaxonomySourcePort source;
  private final SkillTaxonomyStorePort store;
  private final DomainEventPublisherPort events;
  private final UseCaseMetricsPort metrics;
  private final Stamp stamp;

  public ImportSkillTaxonomyService(
      TaxonomySourcePort source,
      SkillTaxonomyStorePort store,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      Stamp stamp) {
    this.source = Objects.requireNonNull(source, "source");
    this.store = Objects.requireNonNull(store, "store");
    this.events = Objects.requireNonNull(events, "events");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.stamp = Objects.requireNonNull(stamp, "stamp");
  }

  @Override
  @Transactional
  public ImportedTaxonomy execute(ImportSkillTaxonomyCommand command) {
    validate(command);
    List<TaxonomyFile> files = command.files().stream().map(source::read).toList();
    LocalSeed seed = source.localSeed();
    Set<String> hashes = files.stream().map(TaxonomyFile::sha256).collect(Collectors.toSet());
    var fingerprint =
        new SkillTaxonomyStorePort.Fingerprint(command.version(), hashes, seed.sha256());
    if (store.lastImport().filter(fingerprint::equals).isPresent()) {
      metrics.count(USE_CASE, "unchanged");
      LOG.info(
          "event=skill_taxonomy_unchanged version={} La taxonomía ya estaba importada",
          command.version());
      return new ImportedTaxonomy(command.version(), false, 0, 0);
    }
    List<EscoConcept> concepts = new ArrayList<>();
    files.forEach(f -> concepts.addAll(f.concepts()));
    SkillTaxonomy taxonomy = SkillTaxonomy.of(concepts, seed);
    var imported =
        new TaxonomyImport(
            stamp.ids().get(),
            command.version(),
            files,
            seed.sha256(),
            taxonomy.concepts(),
            taxonomy.labels(),
            stamp.clock().instant());
    store.replace(taxonomy, imported);
    events.publish(
        new OutboxEvent(
            stamp.ids().get(),
            SkillTaxonomyImported.AGGREGATE_TYPE,
            imported.id(),
            1,
            SkillTaxonomyImported.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            SkillTaxonomyImported.payload(imported.id(), command.version()),
            null));
    metrics.count(USE_CASE, "imported");
    LOG.info(
        "event=skill_taxonomy_imported version={} files={} concepts={} labels={} seedSha256={}"
            + " Taxonomía de habilidades importada",
        command.version(),
        files.stream().map(f -> f.name() + ":" + f.sha256()).toList(),
        taxonomy.concepts(),
        taxonomy.labels(),
        seed.sha256());
    return new ImportedTaxonomy(command.version(), true, taxonomy.concepts(), taxonomy.labels());
  }

  // La versión se registra tal cual, así que se exige su forma; un zip cuyo nombre declara otra
  // versión es casi seguro un archivo equivocado.
  private void validate(ImportSkillTaxonomyCommand command) {
    List<FieldViolation> violations = new ArrayList<>();
    if (!VERSION.matcher(command.version()).matches()) {
      violations.add(new FieldViolation("version", "INVALID_VALUE"));
    }
    if (command.files().isEmpty()) {
      violations.add(new FieldViolation("files", "REQUIRED"));
    }
    for (String file : command.files()) {
      String name = file.substring(file.lastIndexOf('/') + 1);
      Matcher declared = VERSION.matcher(name);
      if (declared.find() && !declared.group().equals(command.version())) {
        violations.add(new FieldViolation("files", "VERSION_MISMATCH"));
      }
    }
    if (!violations.isEmpty()) {
      metrics.count(USE_CASE, "invalid");
      throw new ValidationFailedException(violations);
    }
  }
}
