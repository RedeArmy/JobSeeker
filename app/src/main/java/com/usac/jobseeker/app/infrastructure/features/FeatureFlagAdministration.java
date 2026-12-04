package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlagState;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Lo que un operador hace con las banderas (ADR-0033, decisión 5), compartido por la API y la
 * pantalla. Para quien no es operador las banderas no existen (`404`), como en ADR-0029. Cada
 * cambio real se audita en la misma transacción; repetir el mismo valor no cambia ni audita nada.
 */
public class FeatureFlagAdministration {

  private static final String ACTION = "FEATURE_FLAG_CHANGED";
  private static final String TARGET = "FEATURE_FLAG";

  private final FeatureFlagStore store;
  private final CachedFeatureFlags cache;
  private final OperatorPolicyPort operators;
  private final AuditPort audit;

  FeatureFlagAdministration(
      FeatureFlagStore store,
      CachedFeatureFlags cache,
      OperatorPolicyPort operators,
      AuditPort audit) {
    this.store = Objects.requireNonNull(store, "store");
    this.cache = Objects.requireNonNull(cache, "cache");
    this.operators = Objects.requireNonNull(operators, "operators");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  public List<FeatureFlagStore.Flag> list(AccountId operator) {
    requireOperator(operator);
    return store.listAll();
  }

  @Transactional
  public boolean changeState(AccountId operator, String name, String state) {
    requireOperator(operator);
    requireFlag(name);
    FeatureFlagState parsed = parse(state);
    boolean changed = store.setState(name, parsed);
    if (changed) {
      audit.append(entry(operator, Map.of("flag", name, "state", parsed.name())));
      invalidateAfterCommit();
    }
    return changed;
  }

  @Transactional
  public boolean addPilotAccount(AccountId operator, String name, UUID account) {
    requireOperator(operator);
    requireFlag(name);
    boolean changed = store.addAccount(name, account);
    if (changed) {
      audit.append(entry(operator, Map.of("flag", name, "pilot", "added")));
      invalidateAfterCommit();
    }
    return changed;
  }

  @Transactional
  public boolean removePilotAccount(AccountId operator, String name, UUID account) {
    requireOperator(operator);
    requireFlag(name);
    boolean changed = store.removeAccount(name, account);
    if (changed) {
      audit.append(entry(operator, Map.of("flag", name, "pilot", "removed")));
      invalidateAfterCommit();
    }
    return changed;
  }

  // La caché se olvida al confirmar y no antes: dentro de la transacción, una lectura concurrente
  // releía el valor viejo y lo guardaba otros 5 s en esta misma instancia. No es una escritura tras
  // confirmar (ADR-0016 las prohíbe), solo olvidar un dato en memoria.
  private void invalidateAfterCommit() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              cache.invalidate();
            }
          });
    } else {
      cache.invalidate();
    }
  }

  // La cuenta del piloto no va en el registro: el objetivo es la bandera, y el detalle solo dice
  // qué cambió (BR-DATA-01).
  private static AuditEntry entry(AccountId operator, Map<String, String> details) {
    return new AuditEntry(operator, ACTION, TARGET, null, details);
  }

  private void requireOperator(AccountId account) {
    if (!operators.isOperator(account)) {
      throw new NotFoundException();
    }
  }

  private void requireFlag(String name) {
    if (name == null || !store.loadAll().containsKey(name)) {
      throw new NotFoundException();
    }
  }

  private static FeatureFlagState parse(String state) {
    if (state != null) {
      for (FeatureFlagState candidate : FeatureFlagState.values()) {
        if (candidate.name().equals(state)) {
          return candidate;
        }
      }
    }
    throw new ValidationFailedException(List.of(new FieldViolation("state", "UNKNOWN")));
  }
}
