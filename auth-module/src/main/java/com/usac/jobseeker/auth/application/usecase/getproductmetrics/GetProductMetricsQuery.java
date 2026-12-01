package com.usac.jobseeker.auth.application.usecase.getproductmetrics;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

public record GetProductMetricsQuery(AccountId operator) {
  public GetProductMetricsQuery {
    Objects.requireNonNull(operator, "operator");
  }
}
