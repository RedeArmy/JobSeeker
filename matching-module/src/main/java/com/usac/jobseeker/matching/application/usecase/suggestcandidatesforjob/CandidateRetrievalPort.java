package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import java.util.List;
import java.util.Set;

/** Puerto de salida de la etapa 1 del pipeline de sugeridos (ADR-0017, decisión 3). */
public interface CandidateRetrievalPort {

  /**
   * Los `limit` perfiles **descubribles** más cercanos al vector, solo entre los calculados con
   * `model` (un vector de otro modelo no es comparable), ordenados del más al menos parecido. Un
   * perfil no descubrible o sin vector, o anonimizado, no aparece nunca (BR-VIS-04, BR-DATA-05), ni
   * ninguna de las cuentas de `excluded`: se filtran dentro de la consulta, para que la lista no
   * salga más corta por haberlas (ADR-0035 §2).
   */
  List<NearestProfile> nearestDiscoverable(
      EmbeddingVector query, String model, int limit, Set<AccountId> excluded);
}
