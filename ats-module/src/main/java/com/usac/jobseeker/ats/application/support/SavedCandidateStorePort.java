package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de los candidatos guardados (ADR-0035 §8). */
public interface SavedCandidateStorePort {

  record Saved(UUID id, AccountId candidate, Instant savedAt) {}

  /** El que ya había si el reclutador lo tenía guardado: guardar es idempotente. */
  Saved save(Saved saved, AccountId recruiter);

  int count(AccountId recruiter);

  /** De la más reciente a la más antigua. */
  List<Saved> list(AccountId recruiter);

  Optional<Saved> find(AccountId recruiter, UUID id);

  boolean delete(AccountId recruiter, UUID id);

  /** Lo que la cuenta guardó y lo que otros guardaron de ella (BR-DATA-05). */
  int eraseOf(AccountId account);
}
