package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

/** Ordenar las vacantes publicadas por cercanía a lo que se busca (ADR-0023). */
public interface RankJobsByQueryUseCase {
  RankJobsByQueryResult execute(RankJobsByQueryQuery query);
}
