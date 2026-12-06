package com.usac.jobseeker.matching.application.usecase.embedentity;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.domain.model.EntityEmbedding;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Puerto de salida de los vectores, que son de `matching` (`data-model.md` §4.7.1). Guarda además
 * la **copia** de `discoverable` (perfil) y de «publicada» (vacante) que necesitan los índices
 * parciales.
 *
 * <p>Las copias siguen una regla simple: el **evento posterior gana**. Fijar la copia con {@code
 * setProfileDiscoverable} crea la fila si falta, de modo que un evento que llega antes del primer
 * cálculo no se pierde; y guardar un vector solo fija la copia al *crear* la fila, nunca la pisa,
 * para que un cálculo lento no revierta una descubribilidad que el usuario acaba de apagar.
 */
public interface EmbeddingStorePort {

  /** El estado del perfil sin leer el vector, o vacío si `matching` no sabe nada de él. */
  Optional<ProfileEmbeddingState> findProfileState(CandidateProfileId id);

  /** El vector del perfil con todos sus metadatos, o vacío si aún no tiene. */
  Optional<EntityEmbedding> findProfileEmbedding(CandidateProfileId id);

  /**
   * Guarda el vector del perfil. Si la fila no existe se crea con `discoverableIfNew`; si existe,
   * la copia **no** cambia.
   */
  boolean saveProfileEmbedding(
      CandidateProfileId id, boolean discoverableIfNew, EntityEmbedding embedding);

  /**
   * Fija la copia de descubribilidad; crea la fila sin vector si no existía. Devuelve `false`, sin
   * escribir, si la cuenta fue anonimizada (BR-DATA-05).
   */
  boolean setProfileDiscoverable(CandidateProfileId id, boolean discoverable);

  /**
   * Registra que esta cuenta es de este perfil, para poder encontrarlo cuando `cv` ya no lo
   * entregue. Devuelve `false` si la cuenta fue anonimizada: no se registra de nuevo.
   */
  boolean registerProfile(AccountId accountId, CandidateProfileId id);

  /** El perfil de una cuenta, si `matching` lo conoce y no fue anonimizado. */
  Optional<CandidateProfileId> findProfileIdByAccount(AccountId accountId);

  /**
   * Anonimización (BR-DATA-05): deja una lápida para la cuenta y anula el vector y la
   * descubribilidad de su perfil, en una sola transacción. Después, ninguna escritura de un cálculo
   * que ya estaba en curso puede dejar un vector. Idempotente: devuelve si esta llamada cambió
   * algo.
   */
  boolean anonymizeProfile(AccountId accountId);

  /**
   * Anonimización (BR-DATA-05): anula el bloque del vector y fuerza la descubribilidad a falso. No
   * borra la fila, para que repetir el evento sea idempotente. Devuelve si había fila.
   */
  boolean clearProfileEmbedding(CandidateProfileId id);

  // ---- experiencias (TD-038, tdd/matching-module.md §15.1) ----

  /** El modelo de cada experiencia ya embebida del perfil, por el *hash* de su texto. */
  Map<String, String> findExperienceModels(CandidateProfileId id);

  /**
   * Guarda el vector de una experiencia. Devuelve `false`, sin escribir, si la cuenta fue
   * anonimizada mientras el modelo trabajaba (BR-DATA-05).
   */
  boolean saveExperienceEmbedding(
      CandidateProfileId id, String contentHash, EmbeddingVector vector, String model, Instant at);

  /** Borra las experiencias del perfil cuyo *hash* ya no está entre las vigentes. */
  int retainExperiences(CandidateProfileId id, Set<String> contentHashes);

  Optional<JobEmbeddingState> findJobState(JobPostingId id);

  Optional<EntityEmbedding> findJobEmbedding(JobPostingId id);

  /** Igual que el del perfil: crea la fila con `publishedIfNew` o deja la copia como está. */
  void saveJobEmbedding(JobPostingId id, boolean publishedIfNew, EntityEmbedding embedding);

  /**
   * Fija las copias de «publicada» y de «en revisión» (BR-MATCH-08); crea la fila sin vector si no
   * existía. Los índices parciales solo pueden nombrar columnas de su propia tabla, por eso hay
   * copia.
   */
  void setJobCopies(JobPostingId id, boolean published, boolean reviewing);
}
