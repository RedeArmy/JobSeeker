package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import java.util.List;
import java.util.UUID;

/** Los vecinos de un vector entre las vacantes publicadas. */
public interface NearestJobsPort {

  /** Solo vectores del mismo modelo y con la similitud mínima, del más cercano al menos. */
  List<UUID> nearestPublished(EmbeddingVector query, String model, int limit, double minSimilarity);
}
