package com.usac.jobseeker.auth.application.usecase.getproductmetrics;

/** Las métricas de éxito del producto, para un operador (REQ-P-07). */
public interface GetProductMetricsUseCase {
  ProductMetrics execute(GetProductMetricsQuery query);
}
