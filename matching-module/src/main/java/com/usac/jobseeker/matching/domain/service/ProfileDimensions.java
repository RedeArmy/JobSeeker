package com.usac.jobseeker.matching.domain.service;

import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.DimensionResult;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobSignals;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.DoubleUnaryOperator;
import java.util.function.ToDoubleFunction;

/** Las dimensiones de trayectoria: experiencia (25 %) y formación (15 %). Funciones puras. */
final class ProfileDimensions {

  private static final String EXPERIENCE_TYPE = "EXPERIENCE_YEARS";
  private static final String EDUCATION_TYPE = "EDUCATION";
  private static final double DAYS_PER_YEAR = 365.25;
  private static final Locale ES = Locale.forLanguageTag("es");
  // Por debajo de una décima de año, total y relacionados se muestran como la misma cifra.
  private static final double ROUNDING = 0.05;

  private ProfileDimensions() {}

  /**
   * Años de experiencia: el total de la unión de los periodos declarados, de modo que dos empleos
   * simultáneos no cuentan doble. Es lo que se muestra en la tarjeta del sugerido.
   */
  static double yearsOf(List<CandidateSignals.Experience> experiences, LocalDate today) {
    return weightedYears(experiences, e -> 1.0, today);
  }

  /**
   * La unión de los periodos donde cada día vale el **mayor** peso entre las experiencias que lo
   * cubren (TD-038, `tdd/matching-module.md` §15.2). Con todos los pesos en 1 es el total de
   * siempre; y como un día nunca vale menos por sumar otra experiencia, declarar una más nunca baja
   * el resultado (control C3).
   */
  static double weightedYears(
      List<CandidateSignals.Experience> experiences,
      ToDoubleFunction<CandidateSignals.Experience> weightOf,
      LocalDate today) {
    List<Span> spans = new ArrayList<>();
    for (CandidateSignals.Experience experience : experiences) {
      LocalDate start = experience.startDate();
      // Nunca más allá de hoy: un contrato con fin futuro solo suma el tiempo ya trabajado.
      LocalDate declared = experience.endDate();
      LocalDate end = declared == null || declared.isAfter(today) ? today : declared;
      if (start != null && start.isBefore(end)) {
        spans.add(new Span(start, end, weightOf.applyAsDouble(experience)));
      }
    }
    TreeSet<LocalDate> boundaries = new TreeSet<>();
    spans.forEach(
        span -> {
          boundaries.add(span.start());
          boundaries.add(span.end());
        });
    double days = 0;
    LocalDate previous = null;
    for (LocalDate boundary : boundaries) {
      if (previous != null) {
        LocalDate from = previous;
        LocalDate to = boundary;
        double weight =
            spans.stream()
                .filter(span -> !span.start().isAfter(from) && !span.end().isBefore(to))
                .mapToDouble(Span::weight)
                .max()
                .orElse(0);
        days += weight * ChronoUnit.DAYS.between(from, to);
      }
      previous = boundary;
    }
    return days / DAYS_PER_YEAR;
  }

  private record Span(LocalDate start, LocalDate end, double weight) {}

  /** Sin afinidades conocidas: todas las experiencias cuentan enteras (la versión 2). */
  static DimensionResult experience(CandidateSignals candidate, JobSignals job, LocalDate today) {
    return experience(candidate, job, today, ExperienceAffinities.NONE, cosine -> 1.0);
  }

  /**
   * TD-038: los años que cuentan son los **relacionados** con la vacante. Cada experiencia pesa
   * según su afinidad (`weightOf` del coseno); una sin afinidad conocida está pendiente y cuenta
   * entera, para no castigar a nadie por la latencia del sistema (§15.3).
   */
  static DimensionResult experience(
      CandidateSignals candidate,
      JobSignals job,
      LocalDate today,
      ExperienceAffinities affinities,
      DoubleUnaryOperator weightOf) {
    Optional<Integer> required =
        job.requirements().stream()
            .filter(r -> EXPERIENCE_TYPE.equals(r.type()) && r.minYears() != null)
            .map(JobSignals.Requirement::minYears)
            .max(Integer::compare);
    if (required.isEmpty()) {
      return DimensionResult.notApplicable("La vacante no pide años de experiencia.");
    }
    if (candidate.experiences().isEmpty()) {
      return DimensionResult.notDeclared("Dato no declarado: experiencia.");
    }
    int[] pending = {0};
    double total = yearsOf(candidate.experiences(), today);
    double relevant =
        weightedYears(
            candidate.experiences(),
            e -> {
              // Sin ninguna afinidad no hace falta redactar ni calcular el hash de cada texto.
              Optional<Double> cosine =
                  affinities.byContentHash().isEmpty()
                      ? Optional.empty()
                      : affinities.of(ExperienceTexts.of(e).contentHash());
              if (cosine.isEmpty()) {
                pending[0]++;
                return 1.0;
              }
              return weightOf.applyAsDouble(cosine.get());
            },
            today);
    int minimum = required.get();
    double score = minimum <= 0 ? 1 : Math.min(1.0, relevant / minimum);
    String relation = relevant >= minimum ? "cumple" : "no alcanza";
    String related =
        Math.abs(total - relevant) < ROUNDING
            ? ""
            : String.format(ES, ", %.1f relacionados con la vacante", relevant);
    String waiting =
        pending[0] == 0 || pending[0] == candidate.experiences().size()
            ? ""
            : String.format(ES, " (afinidad pendiente en %d)", pending[0]);
    return DimensionResult.available(
        score,
        String.format(
            ES,
            "Acredita %.1f años de experiencia%s%s; la vacante pide %d: %s.",
            total,
            related,
            waiting,
            minimum,
            relation));
  }

  /**
   * Cuenta el nivel más alto **terminado**: un estudio sin fecha de finalización está en curso y no
   * acredita todavía el título. El nombre de la institución no entra nunca (ADR-0017, decisión 2).
   */
  static DimensionResult education(CandidateSignals candidate, JobSignals job, LocalDate today) {
    int required =
        job.requirements().stream()
            .filter(r -> EDUCATION_TYPE.equals(r.type()))
            .mapToInt(r -> ScoreCatalogs.educationRank(r.educationLevel()))
            .max()
            .orElse(0);
    if (required == 0) {
      return DimensionResult.notApplicable("La vacante no pide un nivel de formación.");
    }
    int highest =
        candidate.education().stream()
            .filter(e -> e.completionDate() != null && !e.completionDate().isAfter(today))
            .mapToInt(e -> ScoreCatalogs.educationRank(e.level()))
            .max()
            .orElse(0);
    if (highest == 0) {
      return DimensionResult.notDeclared("Dato no declarado: formación terminada.");
    }
    double score = Math.min(1.0, (double) highest / required);
    return DimensionResult.available(
        score,
        highest >= required
            ? "Su formación terminada alcanza el nivel que pide la vacante."
            : "Su formación terminada está por debajo del nivel que pide la vacante.");
  }
}
