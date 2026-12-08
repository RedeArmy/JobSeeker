package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.SkillTaxonomyStorePort;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.TaxonomyFile;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.TaxonomyImport;
import com.usac.jobseeker.cv.domain.model.EscoConcept;
import com.usac.jobseeker.cv.domain.model.LocalSeed;
import com.usac.jobseeker.cv.domain.model.SkillLabelKind;
import com.usac.jobseeker.cv.domain.model.SkillTaxonomy;
import com.usac.jobseeker.cv.domain.model.TaxonomyLabel;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La escritura de una importación contra Postgres 17. Cada prueba corre en una transacción que se
 * deshace: el reemplazo es global y no debe dejar rastro para las otras pruebas de la base
 * compartida.
 */
class JdbcSkillTaxonomyStoreTest {

  private static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");
  private static final String A = EscoConcept.URI_PREFIX + "a-" + UUID.randomUUID();
  private static final String B = EscoConcept.URI_PREFIX + "b-" + UUID.randomUUID();

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcSkillTaxonomyRepository store = new JdbcSkillTaxonomyRepository(jdbc);
  private final TransactionTemplate tx =
      new TransactionTemplate(new DataSourceTransactionManager(CvPostgres.dataSource()));

  private void rolledBack(Consumer<JdbcClient> body) {
    tx.executeWithoutResult(
        status -> {
          body.accept(jdbc);
          status.setRollbackOnly();
        });
  }

  private static TaxonomyLabel es(String label, SkillLabelKind kind) {
    return new TaxonomyLabel("es", label, kind);
  }

  private static TaxonomyImport importOf(String version, String hash, String seed, Instant at) {
    return new TaxonomyImport(
        UUID.randomUUID(),
        version,
        List.of(new TaxonomyFile("skills.zip", hash, Map.of("es", 2), List.of())),
        seed,
        2,
        3,
        at);
  }

  private static SkillTaxonomy taxonomy(List<EscoConcept> concepts, String blocked) {
    return SkillTaxonomy.of(
        concepts,
        new LocalSeed(
            "s".repeat(64),
            List.of(new LocalSeed.Concept("docker", List.of(es("Docker", SkillLabelKind.LOCAL)))),
            List.of(new LocalSeed.Label(A, es("Alfa local", SkillLabelKind.LOCAL))),
            List.of(new LocalSeed.Blocked(blocked, "prueba"))));
  }

  private String status(String uri) {
    return jdbc.sql("select status from skills where esco_uri = :u")
        .param("u", uri)
        .query(String.class)
        .single();
  }

  private List<String> labels(String uri) {
    return jdbc.sql(
            "select l.kind || ':' || l.label from skill_labels l join skills s on s.id = l.skill_id"
                + " where s.esco_uri = :u order by 1")
        .param("u", uri)
        .query(String.class)
        .list();
  }

  @Test
  void writesConceptsLabelsBlocklistAndTheImportRecord() {
    rolledBack(
        db -> {
          store.replace(
              taxonomy(
                  List.of(
                      new EscoConcept(
                          A,
                          List.of(
                              es("Alfa", SkillLabelKind.PREFERRED),
                              es("Oculta", SkillLabelKind.HIDDEN))),
                      new EscoConcept(B, List.of(es("Beta", SkillLabelKind.PREFERRED)))),
                  "Beta"),
              importOf("v1.2.1", "h1", "s".repeat(64), T0));

          assertThat(labels(A))
              .containsExactly("HIDDEN:Oculta", "LOCAL:Alfa local", "PREFERRED:Alfa");
          assertThat(store.linkableConcepts(List.of("docker"))).containsOnlyKeys("docker");
          assertThat(store.blocked(List.of("beta"))).containsExactly("beta");
          assertThat(store.currentVersion()).contains("v1.2.1");
          assertThat(store.lastImport())
              .contains(
                  new SkillTaxonomyStorePort.Fingerprint("v1.2.1", Set.of("h1"), "s".repeat(64)));
          assertThat(
                  db.sql("select files ->> 0 from skill_taxonomy_imports where version = 'v1.2.1'")
                      .query(String.class)
                      .list())
              .anySatisfy(f -> assertThat(f).contains("\"sha256\": \"h1\"").contains("\"es\": 2"));
        });
  }

  // Decisión 3: un concepto que ya no viene se retira sin borrarse (los enlaces guardados siguen
  // siendo válidos para la llave foránea) y se reactiva si vuelve; las etiquetas se reemplazan.
  @Test
  void aConceptThatNoLongerComesIsRetiredAndComesBackActive() {
    rolledBack(
        db -> {
          var both =
              List.of(
                  new EscoConcept(A, List.of(es("Alfa", SkillLabelKind.PREFERRED))),
                  new EscoConcept(B, List.of(es("Beta", SkillLabelKind.PREFERRED))));
          store.replace(taxonomy(both, "x"), importOf("v1.2.0", "h1", "s".repeat(64), T0));
          UUID b =
              db.sql("select id from skills where esco_uri = :u")
                  .param("u", B)
                  .query(UUID.class)
                  .single();

          store.replace(
              taxonomy(
                  List.of(new EscoConcept(A, List.of(es("Alfa nueva", SkillLabelKind.PREFERRED)))),
                  "x"),
              importOf("v1.2.1", "h2", "s".repeat(64), T0.plusSeconds(60)));

          assertThat(status(B)).isEqualTo("OBSOLETE");
          assertThat(labels(B)).isEmpty();
          assertThat(labels(A)).containsExactly("LOCAL:Alfa local", "PREFERRED:Alfa nueva");
          assertThat(store.currentVersion()).contains("v1.2.1");

          store.replace(
              taxonomy(both, "x"), importOf("v1.2.2", "h3", "s".repeat(64), T0.plusSeconds(120)));

          assertThat(status(B)).isEqualTo("ACTIVE");
          assertThat(
                  db.sql("select id from skills where esco_uri = :u")
                      .param("u", B)
                      .query(UUID.class)
                      .single())
              .isEqualTo(b);
        });
  }
}
