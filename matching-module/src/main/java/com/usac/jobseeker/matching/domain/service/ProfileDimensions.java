package com.usac.jobseeker.matching.domain.service;

import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.DimensionResult;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobSignals;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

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
    return weightedYears(experiences, weightOf, (a, b) -> false, today);
  }

  /**
   * Como la anterior, pero los tramos simultáneos de puestos relacionados se suman (ADR-0035 D53).
   * Sin ninguno relacionado es el tiempo de calendario, que es lo que miran la elegibilidad y la
   * tarjeta (D64).
   */
  static double weightedYears(
      List<CandidateSignals.Experience> experiences,
      ToDoubleFunction<CandidateSignals.Experience> weightOf,
      BiPredicate<CandidateSignals.Experience, CandidateSignals.Experience> related,
      LocalDate today) {
    List<Span> spans = spansOf(experiences, weightOf, today);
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
        List<Span> active =
            spans.stream()
                .filter(span -> !span.start().isAfter(from) && !span.end().isBefore(to))
                .toList();
        double weight =
            SimultaneousWork.value(
                active, Span::weight, (a, b) -> related.test(a.experience(), b.experience()));
        days += weight * ChronoUnit.DAYS.between(from, to);
      }
      previous = boundary;
    }
    return days / DAYS_PER_YEAR;
  }

  private static List<Span> spansOf(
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
        spans.add(new Span(experience, start, end, weightOf.applyAsDouble(experience)));
      }
    }
    return spans;
  }

  private record Span(
      CandidateSignals.Experience experience, LocalDate start, LocalDate end, double weight) {}

  // D54: lo que coincide en el tiempo se explica: qué se sumó y qué puestos distintos hay, cada
  // uno con su tiempo. El cargo es texto libre de la persona y va redactado.
  private static String simultaneity(
      List<CandidateSignals.Experience> experiences,
      BiPredicate<CandidateSignals.Experience, CandidateSignals.Experience> related,
      LocalDate today) {
    List<Span> spans = spansOf(experiences, e -> 1.0, today);
    boolean summed = false;
    Set<Span> distinct = new LinkedHashSet<>();
    for (int i = 0; i < spans.size(); i++) {
      for (int j = i + 1; j < spans.size(); j++) {
        Span a = spans.get(i);
        Span b = spans.get(j);
        if (a.start().isBefore(b.end()) && b.start().isBefore(a.end())) {
          if (related.test(a.experience(), b.experience())) {
            summed = true;
          } else {
            distinct.add(a);
            distinct.add(b);
          }
        }
      }
    }
    String sum = summed ? " Los puestos simultáneos relacionados suman su tiempo." : "";
    if (distinct.isEmpty()) {
      return sum;
    }
    return sum
        + " Puestos simultáneos distintos (el tiempo compartido cuenta una vez): "
        + distinct.stream()
            .map(
                s ->
                    String.format(
                        ES,
                        "%s, %.1f años",
                        PiiRedactor.redact(s.experience().title()).text(),
                        ChronoUnit.DAYS.between(s.start(), s.end()) / DAYS_PER_YEAR))
            .collect(Collectors.joining("; "))
        + '.';
  }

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
    return experience(candidate, job, today, affinities, weightOf, cosine -> false);
  }

  /**
   * @param relatedAt si dos experiencias con ese coseno entre sí son del mismo rol; sin coseno
   *     conocido se tratan como distintas (D53)
   */
  static DimensionResult experience(
      CandidateSignals candidate,
      JobSignals job,
      LocalDate today,
      ExperienceAffinities affinities,
      DoubleUnaryOperator weightOf,
      DoublePredicate relatedAt) {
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
    BiPredicate<CandidateSignals.Experience, CandidateSignals.Experience> related =
        (a, b) ->
            !affinities.byContentHash().isEmpty()
                && affinities
                    .between(
                        ExperienceTexts.of(a).contentHash(), ExperienceTexts.of(b).contentHash())
                    .filter(relatedAt::test)
                    .isPresent();
    // El peso se calcula una vez por experiencia: el recorrido de tramos lo consulta muchas.
    Map<CandidateSignals.Experience, Double> weights = new HashMap<>();
    candidate
        .experiences()
        .forEach(
            e -> {
              // Sin ninguna afinidad no hace falta redactar ni calcular el hash de cada texto.
              Optional<Double> cosine =
                  affinities.byContentHash().isEmpty()
                      ? Optional.empty()
                      : affinities.of(ExperienceTexts.of(e).contentHash());
              if (cosine.isEmpty()) {
                pending[0]++;
                weights.put(e, 1.0);
              } else {
                weights.put(e, weightOf.applyAsDouble(cosine.get()));
              }
            });
    double relevant = weightedYears(candidate.experiences(), weights::get, related, today);
    int minimum = required.get();
    double score = minimum <= 0 ? 1 : Math.min(1.0, relevant / minimum);
    String relation = relevant >= minimum ? "cumple" : "no alcanza";
    String relatedYears =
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
            "Acredita %.1f años de experiencia%s%s; la vacante pide %d: %s.%s",
            total,
            relatedYears,
            waiting,
            minimum,
            relation,
            simultaneity(candidate.experiences(), related, today)));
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
