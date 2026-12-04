package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.common.application.features.FeatureFlagState;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Dónde viven las banderas (ADR-0033). Lo implementa la tabla; las pruebas usan uno falso. */
public interface FeatureFlagStore {

  /** Todas las banderas y sus pilotos, de una vez: es lo que se guarda en caché. */
  Map<String, Flag> loadAll();

  /**
   * @return `true` si el estado cambió; `false` si ya era ese o la bandera no existe
   */
  boolean setState(String name, FeatureFlagState state);

  /**
   * @return `true` si la cuenta no estaba en la lista
   */
  boolean addAccount(String name, UUID account);

  /**
   * @return `true` si la cuenta estaba en la lista
   */
  boolean removeAccount(String name, UUID account);

  /** Una bandera con su lista de piloto. */
  record Flag(
      String name,
      FeatureFlagState state,
      String description,
      Set<UUID> pilotAccounts,
      Instant updatedAt) {

    public Flag {
      pilotAccounts = Set.copyOf(pilotAccounts);
    }
  }

  /** Para mostrarlas en orden. */
  default List<Flag> listAll() {
    return loadAll().values().stream().sorted(java.util.Comparator.comparing(Flag::name)).toList();
  }
}
