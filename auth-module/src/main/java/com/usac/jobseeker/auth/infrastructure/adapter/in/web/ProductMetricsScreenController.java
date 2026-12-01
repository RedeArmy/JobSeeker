package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsQuery;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsUseCase;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.ProductMetrics;
import com.usac.jobseeker.auth.domain.service.SurveyStatistics;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

/** El tablero de las tres métricas de la tesis para un operador (REQ-P-07). */
@Controller
public class ProductMetricsScreenController {

  private static final String NO_DATA = "Sin datos";

  private final GetProductMetricsUseCase metrics;

  public ProductMetricsScreenController(GetProductMetricsUseCase metrics) {
    this.metrics = metrics;
  }

  /** Una fila ya formateada: la cifra, su intervalo y con cuántos casos. */
  record Row(String metric, String target, String value, String interval, int n) {}

  record Section(String title, List<Row> rows) {}

  @GetMapping("/app/operator/metrics")
  String page(Principal principal, Model model) {
    ProductMetrics found =
        metrics.execute(
            new GetProductMetricsQuery(new AccountId(UUID.fromString(principal.getName()))));
    model.addAttribute(
        "sections",
        List.of(
            section("Todas las cuentas", found.all()),
            section("Candidatos", found.candidates()),
            section("Reclutadores", found.recruiters())));
    return "auth/metrics";
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "auth/metrics-not-found";
  }

  private static Section section(String title, ProductMetrics.Segment segment) {
    return new Section(
        title, List.of(adoption(segment.adoption()), sus(segment.sus()), nps(segment.nps())));
  }

  private static Row adoption(SurveyStatistics.Proportion p) {
    return new Row(
        "Adopción a 30 días",
        "60 % o más",
        p.rate() == null ? NO_DATA : percent(p.rate()),
        p.rate() == null ? "—" : percent(p.low()) + " a " + percent(p.high()),
        p.n());
  }

  private static Row sus(SurveyStatistics.Mean m) {
    return new Row(
        "Usabilidad (SUS)",
        "72 o más",
        m.mean() == null ? NO_DATA : whole(m.mean()),
        m.low() == null ? "—" : whole(m.low()) + " a " + whole(m.high()),
        m.n());
  }

  private static Row nps(SurveyStatistics.Nps n) {
    return new Row(
        "Satisfacción (NPS)",
        "40 o más",
        n.score() == null ? NO_DATA : whole(n.score()),
        n.low() == null ? "—" : whole(n.low()) + " a " + whole(n.high()),
        n.n());
  }

  private static String percent(double fraction) {
    return Math.round(fraction * 100) + " %";
  }

  private static String whole(double value) {
    return String.valueOf(Math.round(value));
  }
}
