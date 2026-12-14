package com.usac.jobseeker.auth.application.support;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de `company_aliases` (ADR-0024 enmienda 1, ADR-0035 D4). */
public interface CompanyAliasStorePort {

  /** Un nombre de la empresa: su propio nombre (no se puede quitar) o un alias aprobado. */
  record Alias(String key, String alias, boolean ownName) {}

  /** Los nombres de la empresa, el propio primero y luego por clave. */
  List<Alias> aliasesOf(UUID companyId);

  /** Añade el alias; una clave pertenece a una sola empresa. */
  AddResult add(UUID companyId, String key, String alias, Instant now);

  /** Qué pasó al añadir. */
  enum AddResult {
    ADDED,
    ALREADY_THERE,
    TAKEN_BY_ANOTHER,
    NO_SUCH_COMPANY
  }

  /** Quita un alias aprobado; el nombre propio no se quita. `false` si no había tal alias. */
  boolean remove(UUID companyId, String key);

  /** La empresa a la que pertenece exactamente esa clave. */
  Optional<UUID> companyOf(String key);

  /** Las empresas de cualquiera de las claves. */
  java.util.Set<UUID> companiesOf(java.util.Collection<String> keys);
}
