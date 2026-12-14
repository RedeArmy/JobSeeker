package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.calculatecompatibilityscore.ExperienceAffinityPort;
import com.usac.jobseeker.matching.application.usecase.calculatecompatibilityscore.PairSimilarityPort;
import com.usac.jobseeker.matching.application.usecase.calculatecompatibilityscore.ProfileDirectoryPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingStorePort;
import com.usac.jobseeker.matching.application.usecase.embedentity.JobEmbeddingState;
import com.usac.jobseeker.matching.application.usecase.embedentity.ProfileEmbeddingState;
import com.usac.jobseeker.matching.application.usecase.rankjobsbyquery.NearestJobsPort;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.CandidateRetrievalPort;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.NearestProfile;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.EmbeddingMeta;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.domain.model.EntityEmbedding;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Adaptador JDBC de `profile_embeddings` y `job_embeddings` (`data-model.md` §4.7.1). Los vectores
 * viajan como texto `[a,b,c]` y se convierten con `cast(... as vector)`: es el formato que pgvector
 * admite sin necesidad de un tipo propio del driver.
 */
public class JdbcEmbeddingRepository
    implements NearestJobsPort,
        EmbeddingStorePort,
        CandidateRetrievalPort,
        PairSimilarityPort,
        ExperienceAffinityPort,
        ProfileDirectoryPort {

  /**
   * El parámetro de la copia (`discoverable` o `published`), el mismo nombre en todas las
   * consultas.
   */
  private static final String ACCOUNT = "account";

  private static final String REVIEWING = "REVIEWING";
  private static final String FLAG = "flag";
  private static final String MODEL_PARAM = "model";
  private static final String VECTOR = "vector";
  private static final String PROFILE = "profile";
  private static final String PROFILES = "profiles";
  // Tope de `hnsw.ef_search` en pgvector.
  private static final int MAX_EF_SEARCH = 1000;

  /**
   * `ef_search` por defecto: el recall@20 medido con 10.000 perfiles ya es ≈ 1 con 100 (TD-012).
   */
  public static final int DEFAULT_EF_SEARCH = 100;

  /** Vecinos de una vacante entre los perfiles descubribles (etapa 1 de los sugeridos). */
  static final String NEAREST_PROFILES_SQL =
      "select n.candidate_profile_id, a.account_id, n.similarity from ("
          + " select candidate_profile_id, embedding <=> cast(:query as vector) as distance,"
          + " 1 - (embedding <=> cast(:query as vector)) as similarity"
          + " from profile_embeddings where discoverable and embedding is not null"
          + " and embedding_model = :model"
          // Un arreglo calculado una vez y no un `not exists`: un anti-join podría sacar al plan
          // del recorrido por el índice HNSW (TD-062).
          + " and candidate_profile_id <> all(array(select x.candidate_profile_id"
          + " from profile_embedding_accounts x where x.account_id = any(cast(:excluded as uuid[]))))"
          + " order by embedding <=> cast(:query as vector) limit :limit) n"
          + " join profile_embedding_accounts a on a.candidate_profile_id = n.candidate_profile_id"
          + " where a.anonymized_at is null order by n.distance";

  /** Vacantes publicadas más cercanas a la consulta de una búsqueda (ADR-0023). */
  static final String NEAREST_JOBS_SQL =
      "select n.job_posting_id from ("
          + " select job_posting_id, embedding <=> cast(:query as vector) as distance"
          + " from job_embeddings where published and embedding is not null"
          + " and embedding_model = :model"
          + " order by embedding <=> cast(:query as vector) limit :limit) n"
          + " where 1 - n.distance >= :floor order by n.distance, n.job_posting_id";

  private final JdbcClient jdbc;
  private final TransactionOperations transactions;
  private final int efSearch;

  public JdbcEmbeddingRepository(JdbcClient jdbc, TransactionOperations transactions) {
    this(jdbc, transactions, DEFAULT_EF_SEARCH);
  }

  public JdbcEmbeddingRepository(
      JdbcClient jdbc, TransactionOperations transactions, int efSearch) {
    if (efSearch < 1 || efSearch > MAX_EF_SEARCH) {
      throw new IllegalArgumentException("ef_search debe estar entre 1 y " + MAX_EF_SEARCH);
    }
    this.jdbc = jdbc;
    this.transactions = Objects.requireNonNull(transactions, "transactions");
    this.efSearch = efSearch;
  }

  // ---- perfiles ----

  @Override
  public Optional<ProfileEmbeddingState> findProfileState(CandidateProfileId id) {
    return jdbc.sql(
            "select discoverable, embedding_model, embedding_content_hash, embedding_truncated,"
                + " embedding_computed_at from profile_embeddings where candidate_profile_id = :id")
        .param("id", id.value())
        .query(
            (rows, n) -> new ProfileEmbeddingState(rows.getBoolean("discoverable"), metaOf(rows)))
        .optional();
  }

  @Override
  public Optional<EntityEmbedding> findProfileEmbedding(CandidateProfileId id) {
    return jdbc.sql(
            "select embedding::text as vector, embedding_model, embedding_content_hash,"
                + " embedding_truncated, embedding_computed_at from profile_embeddings"
                + " where candidate_profile_id = :id and embedding is not null")
        .param("id", id.value())
        .query((rows, n) -> embeddingOf(rows))
        .optional();
  }

  // Una cuenta anonimizada tiene una lápida en `profile_embedding_accounts`: ninguna de estas dos
  // escrituras puede dejar nada de ella, ni siquiera la de un cálculo que ya estaba en curso cuando
  // llegó la anonimización (BR-DATA-05). La condición va en la propia sentencia, no en una lectura
  // previa, para que no haya una ventana entre comprobar y escribir.
  //
  // TD-043: la fila de la cuenta se lee `FOR SHARE`. Una lectura normal usaría la foto del inicio
  // de
  // la sentencia y no vería una anonimización que confirma mientras tanto; con el candado, si la
  // anonimización está en curso se espera a que confirme y se lee su versión nueva, ya con la
  // lápida. Ambas operaciones toman primero esa fila, así que no se bloquean mutuamente. Un perfil
  // sin cuenta registrada se puede escribir, como hasta ahora.
  private static final String NOT_ANONYMIZED =
      " where coalesce((select a.anonymized_at is null from profile_embedding_accounts a"
          + " where a.candidate_profile_id = :id for share), true)";

  // En un conflicto solo se reemplaza el bloque del vector: la copia de `discoverable` se deja como
  // está, porque el evento de descubribilidad es posterior al snapshot que leyó quien calculó el
  // vector y revertirlo reabriría un perfil que su dueño ya ocultó.
  @Override
  public boolean saveProfileEmbedding(
      CandidateProfileId id, boolean discoverableIfNew, EntityEmbedding embedding) {
    return jdbc.sql(
                "insert into profile_embeddings (candidate_profile_id, discoverable, embedding,"
                    + " embedding_model, embedding_dim, embedding_content_hash, embedding_truncated,"
                    + " embedding_computed_at) select :id, :flag, cast(:vector as vector), :model,"
                    + " :dim, :hash, :truncated, :computedAt"
                    + NOT_ANONYMIZED
                    + " on conflict (candidate_profile_id) do update set"
                    + " embedding = excluded.embedding, embedding_model = excluded.embedding_model,"
                    + " embedding_dim = excluded.embedding_dim,"
                    + " embedding_content_hash = excluded.embedding_content_hash,"
                    + " embedding_truncated = excluded.embedding_truncated,"
                    + " embedding_computed_at = excluded.embedding_computed_at, updated_at = now()")
            .param("id", id.value())
            .param(FLAG, discoverableIfNew)
            .params(embeddingParams(embedding))
            .update()
        == 1;
  }

  @Override
  public boolean setProfileDiscoverable(CandidateProfileId id, boolean discoverable) {
    return jdbc.sql(
                "insert into profile_embeddings (candidate_profile_id, discoverable)"
                    + " select :id, :flag"
                    + NOT_ANONYMIZED
                    + " on conflict (candidate_profile_id)"
                    + " do update set discoverable = excluded.discoverable, updated_at = now()")
            .param("id", id.value())
            .param(FLAG, discoverable)
            .update()
        == 1;
  }

  // Si la cuenta ya tiene lápida solo se completa el perfil que faltaba, y se devuelve `false`.
  @Override
  public boolean registerProfile(AccountId accountId, CandidateProfileId id) {
    jdbc.sql(
            "insert into profile_embedding_accounts (account_id, candidate_profile_id)"
                + " values (:account, :id) on conflict (account_id) do update set"
                + " candidate_profile_id = coalesce(profile_embedding_accounts.candidate_profile_id,"
                + " excluded.candidate_profile_id)")
        .param(ACCOUNT, accountId.value())
        .param("id", id.value())
        .update();
    return jdbc.sql(
            "select anonymized_at is null from profile_embedding_accounts"
                + " where account_id = :account")
        .param(ACCOUNT, accountId.value())
        .query(Boolean.class)
        .single();
  }

  @Override
  public Optional<CandidateProfileId> findProfileIdByAccount(AccountId accountId) {
    return jdbc.sql(
            "select candidate_profile_id from profile_embedding_accounts"
                + " where account_id = :account and anonymized_at is null"
                + " and candidate_profile_id is not null")
        .param(ACCOUNT, accountId.value())
        .query((rows, n) -> new CandidateProfileId(rows.getObject(1, UUID.class)))
        .optional();
  }

  // La lápida se pone aunque `matching` no conociera el perfil: un cálculo en curso que lo registre
  // después se encuentra la cuenta ya anonimizada y no escribe nada.
  @Override
  public boolean anonymizeProfile(AccountId accountId) {
    boolean newlyBuried =
        jdbc.sql(
                    "insert into profile_embedding_accounts (account_id, anonymized_at)"
                        + " values (:account, now()) on conflict (account_id) do update set"
                        + " anonymized_at = now()"
                        + " where profile_embedding_accounts.anonymized_at is null")
                .param(ACCOUNT, accountId.value())
                .update()
            == 1;
    boolean cleared =
        jdbc.sql(
                    "update profile_embeddings set discoverable = false, embedding = null,"
                        + " embedding_model = null, embedding_dim = null,"
                        + " embedding_content_hash = null, embedding_truncated = false,"
                        + " embedding_computed_at = null, updated_at = now()"
                        + " where candidate_profile_id = (select candidate_profile_id"
                        + " from profile_embedding_accounts where account_id = :account)"
                        + " and (embedding is not null or discoverable)")
                .param(ACCOUNT, accountId.value())
                .update()
            == 1;
    // Los vectores de las experiencias también son derivados de su texto (BR-DATA-05, TD-038).
    boolean experiences =
        jdbc.sql(
                    "delete from experience_embeddings where candidate_profile_id = (select"
                        + " candidate_profile_id from profile_embedding_accounts"
                        + " where account_id = :account)")
                .param(ACCOUNT, accountId.value())
                .update()
            > 0;
    return newlyBuried || cleared || experiences;
  }

  @Override
  public boolean clearProfileEmbedding(CandidateProfileId id) {
    jdbc.sql("delete from experience_embeddings where candidate_profile_id = :id")
        .param("id", id.value())
        .update();
    return jdbc.sql(
                "update profile_embeddings set discoverable = false, embedding = null,"
                    + " embedding_model = null, embedding_dim = null,"
                    + " embedding_content_hash = null, embedding_truncated = false,"
                    + " embedding_computed_at = null, updated_at = now()"
                    + " where candidate_profile_id = :id")
            .param("id", id.value())
            .update()
        == 1;
  }

  // ---- experiencias (TD-038, tdd/matching-module.md §15) ----

  @Override
  public Map<String, String> findExperienceModels(CandidateProfileId id) {
    Map<String, String> models = new HashMap<>();
    jdbc.sql(
            "select content_hash, embedding_model from experience_embeddings"
                + " where candidate_profile_id = :id")
        .param("id", id.value())
        .query((rows, n) -> models.put(rows.getString(1), rows.getString(2)))
        .list();
    return models;
  }

  @Override
  public boolean saveExperienceEmbedding(
      CandidateProfileId id, String contentHash, EmbeddingVector vector, String model, Instant at) {
    return jdbc.sql(
                "insert into experience_embeddings (candidate_profile_id, content_hash, embedding,"
                    + " embedding_model, computed_at) select :id, :hash, cast(:vector as vector),"
                    + " :model, :at"
                    + NOT_ANONYMIZED
                    + " on conflict (candidate_profile_id, content_hash) do update set"
                    + " embedding = excluded.embedding, embedding_model = excluded.embedding_model,"
                    + " computed_at = excluded.computed_at")
            .param("id", id.value())
            .param("hash", contentHash)
            .param(VECTOR, toLiteral(vector))
            .param(MODEL_PARAM, model)
            .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
            .update()
        == 1;
  }

  @Override
  public int retainExperiences(CandidateProfileId id, Set<String> contentHashes) {
    return jdbc.sql(
            "delete from experience_embeddings where candidate_profile_id = :id"
                + " and not (content_hash = any(:hashes))")
        .param("id", id.value())
        .param("hashes", contentHashes.toArray(String[]::new))
        .update();
  }

  // Mismo modelo que la vacante y ambos vectores presentes, como el coseno del par (ADR-0018).
  private static final String AFFINITIES =
      "select e.candidate_profile_id, j.job_posting_id, e.content_hash,"
          + " 1 - (e.embedding <=> j.embedding) from experience_embeddings e"
          + " join job_embeddings j on j.embedding_model = e.embedding_model"
          + " and j.embedding is not null";

  // Entre las experiencias de un mismo perfil, para saber cuáles son el mismo rol (ADR-0035 D53).
  private static final String BETWEEN =
      "select a.candidate_profile_id, a.content_hash, b.content_hash,"
          + " 1 - (a.embedding <=> b.embedding) from experience_embeddings a"
          + " join experience_embeddings b on b.candidate_profile_id = a.candidate_profile_id"
          + " and b.embedding_model = a.embedding_model and a.content_hash < b.content_hash"
          + " where a.candidate_profile_id = any(:profiles)";

  private Map<CandidateProfileId, Map<String, Double>> betweenOf(
      Collection<CandidateProfileId> profiles) {
    Map<CandidateProfileId, Map<String, Double>> found = new HashMap<>();
    jdbc.sql(BETWEEN)
        .param(PROFILES, profiles.stream().map(CandidateProfileId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found
                    .computeIfAbsent(
                        new CandidateProfileId(rows.getObject(1, UUID.class)), k -> new HashMap<>())
                    .put(
                        ExperienceAffinities.pair(rows.getString(2), rows.getString(3)),
                        rows.getDouble(4)))
        .list();
    return found;
  }

  @Override
  public ExperienceAffinities forPair(CandidateProfileId profile, JobPostingId job) {
    return forJob(job, List.of(profile)).getOrDefault(profile, ExperienceAffinities.NONE);
  }

  @Override
  public Map<CandidateProfileId, ExperienceAffinities> forJob(
      JobPostingId job, Collection<CandidateProfileId> profiles) {
    if (profiles.isEmpty()) {
      return Map.of();
    }
    Map<CandidateProfileId, Map<String, Double>> found = new HashMap<>();
    jdbc.sql(
            AFFINITIES
                + " where j.job_posting_id = :job and e.candidate_profile_id = any(:profiles)")
        .param("job", job.value())
        .param(PROFILES, profiles.stream().map(CandidateProfileId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found
                    .computeIfAbsent(
                        new CandidateProfileId(rows.getObject(1, UUID.class)), k -> new HashMap<>())
                    .put(rows.getString(3), rows.getDouble(4)))
        .list();
    Map<CandidateProfileId, ExperienceAffinities> result = new HashMap<>();
    Map<CandidateProfileId, Map<String, Double>> between = betweenOf(found.keySet());
    found.forEach(
        (k, v) -> result.put(k, new ExperienceAffinities(v, between.getOrDefault(k, Map.of()))));
    return result;
  }

  @Override
  public Map<JobPostingId, ExperienceAffinities> forProfile(
      CandidateProfileId profile, Collection<JobPostingId> jobs) {
    if (jobs.isEmpty()) {
      return Map.of();
    }
    Map<JobPostingId, Map<String, Double>> found = new HashMap<>();
    jdbc.sql(
            AFFINITIES
                + " where e.candidate_profile_id = :profile and j.job_posting_id = any(:jobs)")
        .param(PROFILE, profile.value())
        .param("jobs", jobs.stream().map(JobPostingId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found
                    .computeIfAbsent(
                        new JobPostingId(rows.getObject(2, UUID.class)), k -> new HashMap<>())
                    .put(rows.getString(3), rows.getDouble(4)))
        .list();
    Map<JobPostingId, ExperienceAffinities> result = new HashMap<>();
    Map<String, Double> between = betweenOf(List.of(profile)).getOrDefault(profile, Map.of());
    found.forEach((k, v) -> result.put(k, new ExperienceAffinities(v, between)));
    return result;
  }

  // ---- vacantes ----

  @Override
  public Optional<JobEmbeddingState> findJobState(JobPostingId id) {
    return jdbc.sql(
            "select published, recruiting_stage, embedding_model, embedding_content_hash,"
                + " embedding_truncated, embedding_computed_at from job_embeddings"
                + " where job_posting_id = :id")
        .param("id", id.value())
        .query(
            (rows, n) ->
                new JobEmbeddingState(
                    rows.getBoolean("published"),
                    REVIEWING.equals(rows.getString("recruiting_stage")),
                    metaOf(rows)))
        .optional();
  }

  @Override
  public Optional<EntityEmbedding> findJobEmbedding(JobPostingId id) {
    return jdbc.sql(
            "select embedding::text as vector, embedding_model, embedding_content_hash,"
                + " embedding_truncated, embedding_computed_at from job_embeddings"
                + " where job_posting_id = :id and embedding is not null")
        .param("id", id.value())
        .query((rows, n) -> embeddingOf(rows))
        .optional();
  }

  @Override
  public void saveJobEmbedding(JobPostingId id, boolean publishedIfNew, EntityEmbedding embedding) {
    jdbc.sql(
            "insert into job_embeddings (job_posting_id, published, embedding, embedding_model,"
                + " embedding_dim, embedding_content_hash, embedding_truncated,"
                + " embedding_computed_at) values (:id, :flag, cast(:vector as vector), :model,"
                + " :dim, :hash, :truncated, :computedAt)"
                + " on conflict (job_posting_id) do update set"
                + " embedding = excluded.embedding, embedding_model = excluded.embedding_model,"
                + " embedding_dim = excluded.embedding_dim,"
                + " embedding_content_hash = excluded.embedding_content_hash,"
                + " embedding_truncated = excluded.embedding_truncated,"
                + " embedding_computed_at = excluded.embedding_computed_at, updated_at = now()")
        .param("id", id.value())
        .param(FLAG, publishedIfNew)
        .params(embeddingParams(embedding))
        .update();
  }

  @Override
  public void setJobCopies(JobPostingId id, boolean published, boolean reviewing) {
    jdbc.sql(
            "insert into job_embeddings (job_posting_id, published, recruiting_stage)"
                + " values (:id, :flag, :stage) on conflict (job_posting_id)"
                + " do update set published = excluded.published,"
                + " recruiting_stage = excluded.recruiting_stage, updated_at = now()")
        .param("id", id.value())
        .param(FLAG, published)
        .param("stage", reviewing ? REVIEWING : "HIRING")
        .update();
  }

  // ---- recuperación (etapa 1 de los sugeridos) ----

  // ADR-0023: la similitud mínima se aplica FUERA de la consulta ordenada por distancia, para que
  // el planificador siga usando el índice.
  @Override
  public List<UUID> nearestPublished(
      EmbeddingVector query, String model, int limit, double minSimilarity) {
    if (limit <= 0) {
      return List.of();
    }
    return inIndexOrder(
        limit,
        () ->
            jdbc.sql(NEAREST_JOBS_SQL)
                .param("query", toLiteral(query))
                .param(MODEL_PARAM, model)
                .param("limit", limit)
                .param("floor", minSimilarity)
                .query((rows, n) -> rows.getObject("job_posting_id", UUID.class))
                .list());
  }

  // `<=>` es la distancia coseno de pgvector; la similitud es `1 - distancia`. La condición
  // coincide con la del índice parcial para que pueda usarse; el filtro por modelo NO está en el
  // índice y es un filtro adicional (data-model.md §5.1). La unión con la cuenta va FUERA de la
  // consulta ordenada por distancia; una cuenta con lápida (anonimizada) no se devuelve nunca.
  @Override
  public List<NearestProfile> nearestDiscoverable(
      EmbeddingVector query, String model, int limit, Set<AccountId> excluded) {
    if (limit <= 0) {
      return List.of();
    }
    return inIndexOrder(
        limit,
        () ->
            jdbc.sql(NEAREST_PROFILES_SQL)
                .param("query", toLiteral(query))
                .param("excluded", excluded.stream().map(AccountId::value).toArray(UUID[]::new))
                .param(MODEL_PARAM, model)
                .param("limit", limit)
                .query(
                    (rows, n) ->
                        new NearestProfile(
                            new CandidateProfileId(
                                rows.getObject("candidate_profile_id", UUID.class)),
                            new AccountId(rows.getObject("account_id", UUID.class)),
                            rows.getDouble("similarity")))
                .list());
  }

  /**
   * Ejecuta una consulta de vecinos por el índice HNSW, dentro de la transacción del llamador o de
   * una propia: los ajustes con `set_config(.., true)` solo valen dentro de una transacción, y sin
   * ella se perderían antes de la consulta (la búsqueda no tiene una, porque espera al modelo).
   */
  private <T> List<T> inIndexOrder(int limit, Supplier<List<T>> query) {
    List<T> rows =
        transactions.execute(
            status -> {
              prepareIndexOrder(limit);
              List<T> found = query.get();
              restoreSort();
              return found;
            });
    return Objects.requireNonNullElse(rows, List.of());
  }

  // TD-012: el filtro por modelo se aplica después de recorrer el índice y sin escaneo iterativo
  // la página sale incompleta (recall@20 de 0,38, `anexos/embeddings-esquema/recall`); de ahí
  // `hnsw.iterative_scan = relaxed_order` y `ef_search` nunca por debajo de lo pedido.
  // `relaxed_order` puede entregar las filas algo desordenadas: las consultas reordenan fuera.
  //
  // TD-062: el plan no puede depender de la estimación de costo de pgvector, que no es monótona en
  // `ef_search` (con 10.000 perfiles, 200 recorría la tabla entera y 100 o 400 usaban el índice).
  // Con `enable_sort = off` ningún plan que ordene compite con el HNSW, que ya entrega el orden;
  // sin
  // el índice la consulta sigue siendo correcta, solo más lenta. Visible para las pruebas, que
  // comprueban el plan con `EXPLAIN` bajo estos mismos ajustes.
  void prepareIndexOrder(int limit) {
    jdbc.sql(
            "select set_config('hnsw.iterative_scan', 'relaxed_order', true),"
                + " set_config('hnsw.ef_search', :ef, true), set_config('enable_sort', 'off', true)")
        .param(
            "ef",
            String.valueOf(
                Math.clamp(efSearch, limit > MAX_EF_SEARCH ? MAX_EF_SEARCH : limit, MAX_EF_SEARCH)))
        .query()
        .singleRow();
  }

  // `enable_sort` vuelve a su valor de sesión en cuanto termina la consulta: el resto de la
  // transacción del caso de uso (puntuar, la cuota de vistas) necesita poder ordenar. `SET LOCAL ..
  // TO DEFAULT` y no leer `pg_settings`, que costaba ~6 ms por llamada bajo carga.
  private void restoreSort() {
    jdbc.sql("set local enable_sort to default").update();
  }

  // ---- similitud de pares y directorio de perfiles (TD-036) ----

  // Solo se compara con el MISMO modelo (ADR-0018) y con ambos vectores presentes: sin uno de los
  // dos no hay similitud y el par queda pendiente, nunca puntuado a medias.
  @Override
  public Optional<Double> cosine(CandidateProfileId profile, JobPostingId job) {
    return jdbc.sql(
            "select 1 - (p.embedding <=> j.embedding) from profile_embeddings p"
                + " join job_embeddings j on j.embedding_model = p.embedding_model"
                + " where p.candidate_profile_id = :profile and j.job_posting_id = :job"
                + " and p.embedding is not null and j.embedding is not null")
        .param(PROFILE, profile.value())
        .param("job", job.value())
        .query(Double.class)
        .optional();
  }

  @Override
  public Map<CandidateProfileId, Double> cosinesForJob(
      JobPostingId job, Collection<CandidateProfileId> profiles) {
    Map<CandidateProfileId, Double> found = new HashMap<>();
    if (profiles.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select p.candidate_profile_id, 1 - (p.embedding <=> j.embedding) from profile_embeddings p"
                + " join job_embeddings j on j.job_posting_id = :job"
                + " and j.embedding_model = p.embedding_model"
                + " where p.candidate_profile_id = any(:profiles) and p.embedding is not null"
                + " and j.embedding is not null")
        .param("job", job.value())
        .param(PROFILES, profiles.stream().map(CandidateProfileId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found.put(new CandidateProfileId(rows.getObject(1, UUID.class)), rows.getDouble(2)))
        .list();
    return found;
  }

  @Override
  public Map<JobPostingId, Double> cosinesForProfile(
      CandidateProfileId profile, Collection<JobPostingId> jobs) {
    Map<JobPostingId, Double> found = new HashMap<>();
    if (jobs.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select j.job_posting_id, 1 - (p.embedding <=> j.embedding) from profile_embeddings p"
                + " join job_embeddings j on j.embedding_model = p.embedding_model"
                + " where p.candidate_profile_id = :profile and j.job_posting_id = any(:jobs)"
                + " and p.embedding is not null and j.embedding is not null")
        .param(PROFILE, profile.value())
        .param("jobs", jobs.stream().map(JobPostingId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found.put(new JobPostingId(rows.getObject(1, UUID.class)), rows.getDouble(2)))
        .list();
    return found;
  }

  // Una cuenta con lápida no tiene perfil legible: no aparece (BR-DATA-05).
  @Override
  public Optional<AccountId> accountOf(CandidateProfileId profile) {
    return Optional.ofNullable(accountsOf(List.of(profile)).get(profile));
  }

  @Override
  public Map<CandidateProfileId, AccountId> accountsOf(Collection<CandidateProfileId> profiles) {
    Map<CandidateProfileId, AccountId> found = new HashMap<>();
    if (profiles.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select candidate_profile_id, account_id from profile_embedding_accounts"
                + " where candidate_profile_id = any(:profiles) and anonymized_at is null")
        .param(PROFILES, profiles.stream().map(CandidateProfileId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found.put(
                    new CandidateProfileId(rows.getObject(1, UUID.class)),
                    new AccountId(rows.getObject(2, UUID.class))))
        .list();
    return found;
  }

  @Override
  public Optional<CandidateProfileId> profileOf(AccountId account) {
    return findProfileIdByAccount(account);
  }

  // ---- conversiones ----

  private static java.util.Map<String, Object> embeddingParams(EntityEmbedding embedding) {
    return java.util.Map.of(
        VECTOR,
        toLiteral(embedding.vector()),
        MODEL_PARAM,
        embedding.model(),
        "dim",
        embedding.vector().dimensions(),
        "hash",
        embedding.contentHash(),
        "truncated",
        embedding.truncated(),
        "computedAt",
        OffsetDateTime.ofInstant(embedding.computedAt(), ZoneOffset.UTC));
  }

  private static Optional<EmbeddingMeta> metaOf(ResultSet rows) throws SQLException {
    String model = rows.getString("embedding_model");
    if (model == null) {
      return Optional.empty();
    }
    return Optional.of(
        new EmbeddingMeta(
            model,
            rows.getString("embedding_content_hash"),
            rows.getBoolean("embedding_truncated"),
            rows.getObject("embedding_computed_at", OffsetDateTime.class).toInstant()));
  }

  private static EntityEmbedding embeddingOf(ResultSet rows) throws SQLException {
    return new EntityEmbedding(
        fromLiteral(rows.getString(VECTOR)),
        rows.getString("embedding_model"),
        rows.getString("embedding_content_hash"),
        rows.getBoolean("embedding_truncated"),
        rows.getObject("embedding_computed_at", OffsetDateTime.class).toInstant());
  }

  static String toLiteral(EmbeddingVector vector) {
    StringBuilder text = new StringBuilder("[");
    float[] values = vector.values();
    for (int i = 0; i < values.length; i++) {
      if (i > 0) {
        text.append(',');
      }
      text.append(values[i]);
    }
    return text.append(']').toString();
  }

  static EmbeddingVector fromLiteral(String literal) {
    String body = literal.substring(1, literal.length() - 1);
    String[] parts = body.split(",");
    float[] values = new float[parts.length];
    for (int i = 0; i < parts.length; i++) {
      values[i] = Float.parseFloat(parts[i]);
    }
    return EmbeddingVector.of(values);
  }
}
