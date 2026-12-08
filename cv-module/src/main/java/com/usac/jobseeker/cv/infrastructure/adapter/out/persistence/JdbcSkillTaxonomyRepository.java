package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion.SkillTaxonomyVersion;
import com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion.SkillTaxonomyVersionPort;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.SkillTaxonomyStorePort;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.TaxonomyFile;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.TaxonomyImport;
import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillTaxonomyLookupPort;
import com.usac.jobseeker.cv.domain.model.SkillLabelKind;
import com.usac.jobseeker.cv.domain.model.SkillTaxonomy;
import com.usac.jobseeker.cv.domain.model.TaxonomyLabel;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * La taxonomía de habilidades en Postgres (ADR-0019, ADR-0032). Las lecturas del enlace son una
 * consulta por lote: un perfil con 100 habilidades no hace 100 viajes (coding-standards §8.1).
 */
public class JdbcSkillTaxonomyRepository
    implements SkillTaxonomyLookupPort, SkillTaxonomyStorePort, SkillTaxonomyVersionPort {

  private static final String KEYS = "keys";
  private static final String AT = "at";
  private static final String VERSION = "version";
  // Las etiquetas se insertan por tandas: 138 000 filas en un solo arreglo serían un parámetro de
  // decenas de MB para el controlador.
  private static final int LABEL_BATCH = 5_000;
  private static final ObjectMapper JSON = JsonMapper.builder().build();

  // Una sentencia fija por origen (ADR-0032: SQL constante, valores solo como parámetros). Un
  // concepto que vuelve se reactiva; uno que ya no viene se retira sin borrarse (decisión 3).
  private static final String UPSERT_ESCO =
      "insert into skills (id, esco_uri, source, status, updated_at)"
          + " select gen_random_uuid(), t.k, 'ESCO', 'ACTIVE', :at from unnest(cast(:keys as text[])) as t(k)"
          + " on conflict (esco_uri) do update set status = 'ACTIVE', updated_at = excluded.updated_at"
          + " where skills.status <> 'ACTIVE'";
  private static final String UPSERT_LOCAL =
      "insert into skills (id, local_key, source, status, updated_at)"
          + " select gen_random_uuid(), t.k, 'LOCAL', 'ACTIVE', :at from unnest(cast(:keys as text[])) as t(k)"
          + " on conflict (local_key) do update set status = 'ACTIVE', updated_at = excluded.updated_at"
          + " where skills.status <> 'ACTIVE'";
  private static final String RETIRE_ESCO =
      "update skills set status = 'OBSOLETE', updated_at = :at where source = 'ESCO'"
          + " and status = 'ACTIVE' and not (esco_uri = any(cast(:keys as text[])))";
  private static final String RETIRE_LOCAL =
      "update skills set status = 'OBSOLETE', updated_at = :at where source = 'LOCAL'"
          + " and status = 'ACTIVE' and not (local_key = any(cast(:keys as text[])))";
  private static final String LABELS_FROM =
      "insert into skill_labels (skill_id, language, label, label_norm, kind)"
          + " select s.id, t.language, t.label, t.norm, t.kind"
          + " from unnest(cast(:owners as text[]), cast(:languages as text[]),"
          + " cast(:labels as text[]), cast(:norms as text[]), cast(:kinds as text[]))"
          + " as t(owner, language, label, norm, kind)";
  private static final String LABELS_ESCO = LABELS_FROM + " join skills s on s.esco_uri = t.owner";
  private static final String LABELS_LOCAL =
      LABELS_FROM + " join skills s on s.local_key = t.owner";

  private final JdbcClient jdbc;

  public JdbcSkillTaxonomyRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<String> currentVersion() {
    return jdbc.sql(
            "select version from skill_taxonomy_imports order by imported_at desc, id limit 1")
        .query(String.class)
        .optional();
  }

  // Solo etiquetas que enlazan (no HIDDEN) de conceptos vigentes: la regla de §10.9 vive en la
  // consulta para no traer las 1 664 ocultas ni los conceptos retirados.
  @Override
  public Map<String, Set<UUID>> linkableConcepts(Collection<String> keys) {
    Map<String, Set<UUID>> found = new HashMap<>();
    if (keys.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select distinct l.label_norm, l.skill_id from skill_labels l"
                + " join skills s on s.id = l.skill_id"
                + " where l.label_norm = any(cast(:keys as text[]))"
                + " and l.kind in ('PREFERRED', 'ALTERNATIVE', 'LOCAL') and s.status = 'ACTIVE'")
        .param(KEYS, keys.toArray(String[]::new))
        .query(
            (rows, n) -> {
              found
                  .computeIfAbsent(rows.getString(1), k -> new HashSet<>())
                  .add(rows.getObject(2, UUID.class));
              return null;
            })
        .list();
    return found;
  }

  @Override
  public Set<String> blocked(Collection<String> keys) {
    if (keys.isEmpty()) {
      return Set.of();
    }
    return new HashSet<>(
        jdbc.sql(
                "select label_norm from skill_link_blocklist"
                    + " where label_norm = any(cast(:keys as text[]))")
            .param(KEYS, keys.toArray(String[]::new))
            .query(String.class)
            .list());
  }

  @Override
  public Optional<SkillTaxonomyVersion> lastImported() {
    return jdbc.sql(
            "select version, imported_at from skill_taxonomy_imports"
                + " order by imported_at desc, id limit 1")
        .query(
            (rows, n) ->
                new SkillTaxonomyVersion(
                    rows.getString(VERSION),
                    rows.getObject("imported_at", OffsetDateTime.class).toInstant()))
        .optional();
  }

  // ---- importación (control D2) ----

  @Override
  public Optional<Fingerprint> lastImport() {
    return jdbc.sql(
            "select version, local_seed_sha256,"
                + " array(select f ->> 'sha256' from jsonb_array_elements(files) f) as hashes"
                + " from skill_taxonomy_imports order by imported_at desc, id limit 1")
        .query(
            (rows, n) ->
                new Fingerprint(
                    rows.getString(VERSION),
                    Set.of((String[]) rows.getArray("hashes").getArray()),
                    rows.getString("local_seed_sha256")))
        .optional();
  }

  @Override
  public void replace(SkillTaxonomy taxonomy, TaxonomyImport imported) {
    OffsetDateTime at = imported.importedAt().atOffset(ZoneOffset.UTC);
    upsertConcepts(UPSERT_ESCO, RETIRE_ESCO, taxonomy.esco().keySet(), at);
    upsertConcepts(UPSERT_LOCAL, RETIRE_LOCAL, taxonomy.local().keySet(), at);
    // Todas las etiquetas se reescriben: dentro de la transacción nadie ve la tabla vacía.
    jdbc.sql("delete from skill_labels").update();
    List<String[]> esco = new ArrayList<>();
    taxonomy.esco().forEach((uri, labels) -> labels.forEach(l -> esco.add(row(uri, l, l.kind()))));
    taxonomy
        .localLabels()
        .forEach(l -> esco.add(row(l.escoUri(), l.label(), SkillLabelKind.LOCAL)));
    insertLabels(LABELS_ESCO, esco);
    List<String[]> local = new ArrayList<>();
    taxonomy
        .local()
        .forEach(
            (key, labels) -> labels.forEach(l -> local.add(row(key, l, SkillLabelKind.LOCAL))));
    insertLabels(LABELS_LOCAL, local);
    jdbc.sql("delete from skill_link_blocklist").update();
    if (!taxonomy.blocked().isEmpty()) {
      jdbc.sql(
              "insert into skill_link_blocklist (label_norm, reason)"
                  + " select * from unnest(cast(:keys as text[]), cast(:reasons as text[]))")
          .param(KEYS, taxonomy.blocked().keySet().toArray(String[]::new))
          .param("reasons", taxonomy.blocked().values().toArray(String[]::new))
          .update();
    }
    jdbc.sql(
            "insert into skill_taxonomy_imports (id, version, files, local_seed_sha256, concepts,"
                + " labels, imported_at) values (:id, :version, cast(:files as jsonb), :seed,"
                + " :concepts, :labels, :at)")
        .param("id", imported.id())
        .param(VERSION, imported.version())
        .param("files", filesJson(imported.files()))
        .param("seed", imported.localSeedSha256())
        .param("concepts", imported.concepts())
        .param("labels", imported.labels())
        .param(AT, at)
        .update();
  }

  private void upsertConcepts(
      String upsert, String retire, Collection<String> ids, OffsetDateTime at) {
    String[] keys = ids.toArray(String[]::new);
    jdbc.sql(upsert).param(KEYS, keys).param(AT, at).update();
    jdbc.sql(retire).param(KEYS, keys).param(AT, at).update();
  }

  private static String[] row(String owner, TaxonomyLabel label, SkillLabelKind kind) {
    return new String[] {owner, label.language(), label.label(), label.key(), kind.name()};
  }

  private void insertLabels(String sql, List<String[]> rows) {
    for (int from = 0; from < rows.size(); from += LABEL_BATCH) {
      List<String[]> batch = rows.subList(from, Math.min(rows.size(), from + LABEL_BATCH));
      jdbc.sql(sql)
          .param("owners", column(batch, 0))
          .param("languages", column(batch, 1))
          .param("labels", column(batch, 2))
          .param("norms", column(batch, 3))
          .param("kinds", column(batch, 4))
          .update();
    }
  }

  private static String[] column(List<String[]> rows, int index) {
    return rows.stream().map(r -> r[index]).toArray(String[]::new);
  }

  private static String filesJson(List<TaxonomyFile> files) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (TaxonomyFile file : files) {
      Map<String, Object> entry = new LinkedHashMap<>();
      entry.put("name", file.name());
      entry.put("sha256", file.sha256());
      entry.put("rows", file.rowsByLanguage());
      out.add(entry);
    }
    return JSON.writeValueAsString(out);
  }
}
