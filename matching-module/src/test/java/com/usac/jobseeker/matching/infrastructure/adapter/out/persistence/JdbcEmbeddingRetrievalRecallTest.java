package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.NearestProfile;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.infrastructure.MatchingPostgres;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TD-012: la consulta de recuperación con su filtro adicional por modelo, forzando el índice HNSW
 * (a pocos miles de filas el planificador prefiere el escaneo exacto y no se vería el problema) y
 * comparándola con el resultado exacto. Prueba que las reglas de consulta —escaneo iterativo y
 * `ef_search` no menor que lo pedido— devuelven la página completa y casi igual a la exacta, y que
 * sin ellas la página sale incompleta.
 */
class JdbcEmbeddingRetrievalRecallTest {

  private static final int PROFILES = 4000;
  private static final int PAGE = 50;
  private static final int RESTRICTIVE_PAGE = 20;
  private static final double RESTRICTIVE_OTHER_SHARE = 0.97;
  private static final int QUERIES = 12;
  private static final int JOBS = 600;
  // El tope de recuperación de los sugeridos (`retrieval-cap`) y la página de la búsqueda.
  private static final int RETRIEVAL_CAP = 200;
  private static final int SEARCH_NEIGHBOURS = 100;
  private static final String HNSW_PROFILES = "idx_pe_embedding_hnsw";

  private static final DataSource DATA_SOURCE = MatchingPostgres.dataSource();
  private static final JdbcClient JDBC = JdbcClient.create(DATA_SOURCE);
  private static final TransactionTemplate TX =
      new TransactionTemplate(new DataSourceTransactionManager(DATA_SOURCE));
  private static RetrievalCorpus corpus;

  @BeforeAll
  static void load() {
    corpus = new RetrievalCorpus(42);
    // Un 30 % de otro modelo y un 20 % oculto: el filtro por modelo no está en el índice.
    corpus.load(DATA_SOURCE, PROFILES, 0.3, 0.2);
    corpus.loadJobs(DATA_SOURCE, JOBS);
  }

  @AfterAll
  static void clean() {
    JDBC.sql("delete from profile_embeddings").update();
    JDBC.sql("delete from profile_embedding_accounts").update();
    JDBC.sql("delete from job_embeddings").update();
  }

  /**
   * Fuerza el índice HNSW: a pocos miles de filas el planificador prefiere el btree de
   * `embedding_model` más una ordenación (exacta), así que se quita ese índice dentro de la
   * transacción, que se revierte al terminar, y se comprueba por `EXPLAIN` que de verdad se usa el
   * HNSW. Sin esa comprobación la prueba pasaría sin ejercitar el índice. El adaptador ya lo fuerza
   * por sí mismo (TD-062); aquí sigue haciendo falta para la consulta sin reglas del control
   * negativo.
   */
  private static <T> T withIndexForced(java.util.function.Supplier<T> action) {
    return TX.execute(
        status -> {
          JDBC.sql("drop index idx_pe_embedding_model").update();
          JDBC.sql("set local enable_seqscan = off").update();
          JDBC.sql("set local enable_bitmapscan = off").update();
          assertThat(plan()).contains(HNSW_PROFILES);
          T result = action.get();
          status.setRollbackOnly();
          return result;
        });
  }

  private static String plan() {
    return String.join(
        "\n",
        JDBC.sql(
                "explain select n.candidate_profile_id, a.account_id from ("
                    + " select candidate_profile_id, embedding <=> cast(:q as vector) as distance"
                    + " from profile_embeddings where discoverable and embedding is not null"
                    + " and embedding_model = :model"
                    + " order by embedding <=> cast(:q as vector) limit 50) n"
                    + " join profile_embedding_accounts a on a.candidate_profile_id = n.candidate_profile_id"
                    + " where a.anonymized_at is null order by n.distance")
            .param("model", RetrievalCorpus.MODEL)
            .param("q", RetrievalCorpus.literal(corpus.query().values()))
            .query(String.class)
            .list());
  }

  private static Set<UUID> ids(List<NearestProfile> found) {
    Set<UUID> ids = new HashSet<>();
    found.forEach(n -> ids.add(n.candidate().value()));
    return ids;
  }

  /** Lo mismo que la consulta real, exacto: sin índice y sin ningún recorte. */
  private static Set<UUID> exact(EmbeddingVector query, int limit) {
    return TX.execute(
        status -> {
          JDBC.sql("set local enable_indexscan = off").update();
          JDBC.sql("set local enable_bitmapscan = off").update();
          return new HashSet<>(
              JDBC.sql(
                      "select candidate_profile_id from profile_embeddings where discoverable"
                          + " and embedding is not null and embedding_model = :model"
                          + " order by embedding <=> cast(:q as vector) limit :limit")
                  .param("model", RetrievalCorpus.MODEL)
                  .param("q", RetrievalCorpus.literal(query.values()))
                  .param("limit", limit)
                  .query(UUID.class)
                  .list());
        });
  }

  private static double recall(Set<UUID> found, Set<UUID> exact) {
    Set<UUID> hit = new HashSet<>(found);
    hit.retainAll(exact);
    return exact.isEmpty() ? 1 : (double) hit.size() / exact.size();
  }

  @Test
  void aFullPageComesBackAlmostEqualToTheExactOneEvenWithTheModelFilterOutsideTheIndex() {
    var repository = new JdbcEmbeddingRepository(JDBC, TX);
    double total = 0;
    for (int q = 0; q < QUERIES; q++) {
      EmbeddingVector query = corpus.query();

      List<NearestProfile> found =
          withIndexForced(
              () -> repository.nearestDiscoverable(query, RetrievalCorpus.MODEL, PAGE, Set.of()));

      assertThat(found).as("la página completa, no menos filas que `limit`").hasSize(PAGE);
      total += recall(ids(found), exact(query, PAGE));
    }

    assertThat(total / QUERIES).as("recall@50 medio frente al exacto").isGreaterThanOrEqualTo(0.95);
  }

  // TD-082 / ADR-0035: un filtro muy restrictivo (aquí 97 % de otro modelo, que queda fuera del
  // índice igual que lo estarán las exclusiones por empresa o por reclutador) no debe acortar la
  // página: una lista corta delataría el filtro. Mide 0,89 a 0,98 con 30.000 perfiles
  // (`11-medicion-recuperacion-vectorial...` §2.5).
  @Test
  void aVeryRestrictiveFilterStillReturnsAFullPageWithGoodRecall() {
    corpus.load(DATA_SOURCE, PROFILES, RESTRICTIVE_OTHER_SHARE, 0.2);
    try {
      var repository = new JdbcEmbeddingRepository(JDBC, TX);
      double total = 0;
      for (int q = 0; q < QUERIES; q++) {
        EmbeddingVector query = corpus.query();

        List<NearestProfile> found =
            withIndexForced(
                () ->
                    repository.nearestDiscoverable(
                        query, RetrievalCorpus.MODEL, RESTRICTIVE_PAGE, Set.of()));

        assertThat(found)
            .as("página completa aunque casi todo quede filtrado")
            .hasSize(RESTRICTIVE_PAGE);
        total += recall(ids(found), exact(query, RESTRICTIVE_PAGE));
      }

      assertThat(total / QUERIES)
          .as("recall medio con el 97 % filtrado")
          .isGreaterThanOrEqualTo(0.85);
    } finally {
      corpus.load(DATA_SOURCE, PROFILES, 0.3, 0.2);
    }
  }

  // ADR-0035 §2 (condición de TD-082): con la mayoría de las cuentas excluidas, la página sigue
  // completa y casi igual a la exacta de quienes quedan.
  @Test
  void excludingMostAccountsStillReturnsAFullPageWithGoodRecall() {
    var repository = new JdbcEmbeddingRepository(JDBC, TX);
    Set<AccountId> excluded =
        JDBC
            .sql("select account_id from profile_embedding_accounts order by account_id limit :n")
            .param("n", (int) (PROFILES * RESTRICTIVE_OTHER_SHARE))
            .query(UUID.class)
            .list()
            .stream()
            .map(AccountId::new)
            .collect(Collectors.toSet());
    double total = 0;
    for (int q = 0; q < QUERIES; q++) {
      EmbeddingVector query = corpus.query();

      List<NearestProfile> found =
          withIndexForced(
              () ->
                  repository.nearestDiscoverable(
                      query, RetrievalCorpus.MODEL, RESTRICTIVE_PAGE / 2, excluded));

      assertThat(found).hasSize(RESTRICTIVE_PAGE / 2);
      assertThat(found).extracting(NearestProfile::account).doesNotContainAnyElementsOf(excluded);
      total += recall(ids(found), exactExcluding(query, RESTRICTIVE_PAGE / 2, excluded));
    }

    assertThat(total / QUERIES)
        .as("recall medio con el 97 % de las cuentas excluidas")
        .isGreaterThanOrEqualTo(0.85);
  }

  private static Set<UUID> exactExcluding(
      EmbeddingVector query, int limit, Set<AccountId> excluded) {
    return TX.execute(
        status -> {
          JDBC.sql("set local enable_indexscan = off").update();
          JDBC.sql("set local enable_bitmapscan = off").update();
          return new HashSet<>(
              JDBC.sql(
                      "select e.candidate_profile_id from profile_embeddings e"
                          + " join profile_embedding_accounts a"
                          + " on a.candidate_profile_id = e.candidate_profile_id"
                          + " where e.discoverable and e.embedding is not null"
                          + " and e.embedding_model = :model"
                          + " and a.account_id <> all(cast(:excluded as uuid[]))"
                          + " order by e.embedding <=> cast(:q as vector) limit :limit")
                  .param("model", RetrievalCorpus.MODEL)
                  .param("excluded", excluded.stream().map(AccountId::value).toArray(UUID[]::new))
                  .param("q", RetrievalCorpus.literal(query.values()))
                  .param("limit", limit)
                  .query(UUID.class)
                  .list());
        });
  }

  @Test
  void theResultsAreOrderedByDescendingSimilarity() {
    var repository = new JdbcEmbeddingRepository(JDBC, TX);

    List<NearestProfile> found =
        withIndexForced(
            () ->
                repository.nearestDiscoverable(
                    corpus.query(), RetrievalCorpus.MODEL, PAGE, Set.of()));

    assertThat(found)
        .extracting(NearestProfile::cosineSimilarity)
        .isSortedAccordingTo(java.util.Comparator.reverseOrder());
  }

  // Control negativo: el mismo índice con el ajuste por defecto de pgvector y sin escaneo iterativo
  // devuelve la página incompleta, que es lo que la regla evita.
  @Test
  void withoutTheRulesTheSamePageComesBackIncomplete() {
    EmbeddingVector query = corpus.query();

    int rows =
        withIndexForced(
            () ->
                JDBC.sql(
                        "select candidate_profile_id from profile_embeddings where discoverable"
                            + " and embedding is not null and embedding_model = :model"
                            + " order by embedding <=> cast(:q as vector) limit :limit")
                    .param("model", RetrievalCorpus.MODEL)
                    .param("q", RetrievalCorpus.literal(query.values()))
                    .param("limit", PAGE)
                    .query(UUID.class)
                    .list()
                    .size());

    assertThat(rows).isLessThan(PAGE);
  }

  @Test
  void theSettingsStayInsideTheTransactionAndDoNotLeakToThePool() throws Exception {
    // Una sola conexión: con una nueva por consulta no se podría ver si el ajuste se «pega».
    try (var single =
        new org.springframework.jdbc.datasource.SingleConnectionDataSource(
            ((org.springframework.jdbc.datasource.DriverManagerDataSource) DATA_SOURCE).getUrl(),
            "test",
            "test",
            true)) {
      var jdbc = JdbcClient.create(single);
      var tx = new TransactionTemplate(new DataSourceTransactionManager(single));
      var repository = new JdbcEmbeddingRepository(jdbc, tx, 200);

      tx.executeWithoutResult(
          status -> {
            repository.nearestDiscoverable(corpus.query(), RetrievalCorpus.MODEL, 10, Set.of());
            assertThat(setting(jdbc, "hnsw.ef_search")).isEqualTo("200");
            assertThat(setting(jdbc, "hnsw.iterative_scan")).isEqualTo("relaxed_order");
          });

      // Fuera de la transacción vuelve el valor por defecto de pgvector.
      assertThat(setting(jdbc, "hnsw.ef_search")).isEqualTo("40");
      assertThat(setting(jdbc, "hnsw.iterative_scan")).isEqualTo("off");
      assertThat(setting(jdbc, "enable_sort")).isEqualTo("on");
    }
  }

  @Test
  void efSearchIsNeverBelowThePageSize() {
    var repository = new JdbcEmbeddingRepository(JDBC, TX, 20);

    TX.executeWithoutResult(
        status -> {
          repository.nearestDiscoverable(corpus.query(), RetrievalCorpus.MODEL, 50, Set.of());
          assertThat(setting(JDBC, "hnsw.ef_search")).isEqualTo("50");
        });
  }

  @Test
  void theConstructorRefusesAnEfSearchOutsideWhatPgvectorAccepts() {
    assertThatThrownBy(() -> new JdbcEmbeddingRepository(JDBC, TX, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JdbcEmbeddingRepository(JDBC, TX, 1001))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new JdbcEmbeddingRepository(JDBC, TX, 1)).isNotNull();
    assertThat(new JdbcEmbeddingRepository(JDBC, TX, 1000)).isNotNull();
  }

  // Una página mayor que el máximo de pgvector no debe romper la consulta: se acota a 1000.
  @Test
  void aPageLargerThanThePgvectorMaximumClampsEfSearch() {
    var repository = new JdbcEmbeddingRepository(JDBC, TX, 100);

    TX.executeWithoutResult(
        status -> {
          repository.nearestDiscoverable(corpus.query(), RetrievalCorpus.MODEL, 2000, Set.of());
          assertThat(setting(JDBC, "hnsw.ef_search")).isEqualTo("1000");
        });
  }

  /**
   * El plan de la consulta real, con los ajustes reales del adaptador y sin ninguna ayuda externa
   * (TD-062). Se revierte al terminar.
   */
  private static String planOf(
      int ef, String sql, int limit, java.util.Map<String, Object> params) {
    return TX.execute(
        status -> {
          new JdbcEmbeddingRepository(JDBC, TX, ef).prepareIndexOrder(limit);
          String plan =
              String.join(
                  "\n",
                  JDBC.sql("explain " + sql)
                      .params(params)
                      .param("limit", limit)
                      .query(String.class)
                      .list());
          status.setRollbackOnly();
          return plan;
        });
  }

  private static java.util.Map<String, Object> profileParams() {
    return java.util.Map.of(
        "query",
        RetrievalCorpus.literal(corpus.query().values()),
        "model",
        RetrievalCorpus.MODEL,
        "excluded",
        new UUID[0]);
  }

  // Las exclusiones de contacto (ADR-0035) no pueden sacar la consulta del índice.
  @Test
  void theSuggestionsRetrievalKeepsTheIndexWithManyExclusions() {
    var params = new java.util.HashMap<>(profileParams());
    params.put(
        "excluded",
        JDBC.sql("select account_id from profile_embedding_accounts limit :n")
            .param("n", PROFILES / 2)
            .query(UUID.class)
            .list()
            .toArray(UUID[]::new));

    assertThat(planOf(200, JdbcEmbeddingRepository.NEAREST_PROFILES_SQL, RETRIEVAL_CAP, params))
        .contains(HNSW_PROFILES);
  }

  // TD-062: la estimación de pgvector no es monótona en `ef_search`; el plan tiene que usar el
  // índice con cualquier valor y tanto en una página como en el tope de recuperación.
  @Test
  void theSuggestionsRetrievalUsesTheHnswIndexWhateverTheEfSearch() {
    for (int ef : new int[] {1, 40, 100, 150, 200, 250, 400, 1000}) {
      for (int limit : new int[] {PAGE, RETRIEVAL_CAP}) {
        assertThat(planOf(ef, JdbcEmbeddingRepository.NEAREST_PROFILES_SQL, limit, profileParams()))
            .as("ef_search %d, límite %d", ef, limit)
            .contains(HNSW_PROFILES);
      }
    }
  }

  // Control negativo de TD-062: con los ajustes de antes (sin `enable_sort = off`), el mismo
  // volumen y el tope de recuperación el planificador deja el índice; así la prueba anterior de
  // verdad ejercita el problema.
  @Test
  void withoutTheSortRuleThePlannerLeavesTheIndex() {
    String plan =
        TX.execute(
            status -> {
              JDBC.sql(
                      "select set_config('hnsw.iterative_scan', 'relaxed_order', true),"
                          + " set_config('hnsw.ef_search', '200', true)")
                  .query()
                  .singleRow();
              String explained =
                  String.join(
                      "\n",
                      JDBC.sql("explain " + JdbcEmbeddingRepository.NEAREST_PROFILES_SQL)
                          .params(profileParams())
                          .param("limit", RETRIEVAL_CAP)
                          .query(String.class)
                          .list());
              status.setRollbackOnly();
              return explained;
            });

    assertThat(plan).doesNotContain(HNSW_PROFILES);
  }

  @Test
  void theJobSearchUsesItsHnswIndexAndReturnsTheFullPage() {
    for (int ef : new int[] {1, 40, 100, 200, 1000}) {
      assertThat(
              planOf(
                  ef,
                  JdbcEmbeddingRepository.NEAREST_JOBS_SQL,
                  SEARCH_NEIGHBOURS,
                  java.util.Map.of(
                      "query",
                      RetrievalCorpus.literal(corpus.query().values()),
                      "model",
                      RetrievalCorpus.MODEL,
                      "floor",
                      -1.0)))
          .as("ef_search %d", ef)
          .contains("idx_je_embedding_hnsw");
    }

    // Sin transacción del llamador, como la búsqueda: el adaptador abre la suya. Con el ajuste por
    // defecto de pgvector (40) por el índice saldrían 40 vacantes, no las 100 pedidas.
    List<UUID> found =
        new JdbcEmbeddingRepository(JDBC, TX)
            .nearestPublished(corpus.query(), RetrievalCorpus.MODEL, SEARCH_NEIGHBOURS, -1);

    assertThat(found).hasSize(SEARCH_NEIGHBOURS).doesNotHaveDuplicates();
  }

  // El resto de la transacción del caso de uso (puntuar, la cuota de vistas) vuelve a poder
  // ordenar.
  @Test
  void theSortSettingIsRestoredRightAfterTheQuery() {
    var repository = new JdbcEmbeddingRepository(JDBC, TX);

    TX.executeWithoutResult(
        status -> {
          repository.nearestDiscoverable(corpus.query(), RetrievalCorpus.MODEL, PAGE, Set.of());
          assertThat(setting(JDBC, "enable_sort")).isEqualTo("on");
          assertThat(setting(JDBC, "hnsw.iterative_scan")).isEqualTo("relaxed_order");
        });
  }

  private static String setting(JdbcClient jdbc, String name) {
    return jdbc.sql("select current_setting(:name)")
        .param("name", name)
        .query(String.class)
        .single();
  }
}
