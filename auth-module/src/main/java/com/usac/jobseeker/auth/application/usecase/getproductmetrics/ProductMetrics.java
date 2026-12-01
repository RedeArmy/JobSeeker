package com.usac.jobseeker.auth.application.usecase.getproductmetrics;

import com.usac.jobseeker.auth.domain.service.SurveyStatistics.Mean;
import com.usac.jobseeker.auth.domain.service.SurveyStatistics.Nps;
import com.usac.jobseeker.auth.domain.service.SurveyStatistics.Proportion;

/**
 * Las tres métricas, en total y por capacidad. Una cuenta con las dos capacidades cuenta en ambas.
 */
public record ProductMetrics(Segment all, Segment candidates, Segment recruiters) {

  public record Segment(Proportion adoption, Mean sus, Nps nps) {}
}
