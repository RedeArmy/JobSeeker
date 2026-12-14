package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestedCandidate;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestionsResult;
import com.usac.jobseeker.matching.domain.model.CandidateCard;
import com.usac.jobseeker.matching.domain.model.CompatibilityScore;
import com.usac.jobseeker.matching.domain.model.DimensionScore;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Los candidatos sugeridos de una vacante con su puntaje explicable (BR-MATCH-02, BR-VIS-04) y una
 * tarjeta enmascarada (REQ-C-07). **El coseno bruto no aparece** (ADR-0017), y tampoco nombre,
 * foto, contacto, enlaces ni la cuenta del candidato: son identificadores opacos. Con
 * `talent-discovery-identity` se añade `identity`, sin foto ni contacto (ADR-0035).
 */
@Schema(description = "Candidatos sugeridos para una vacante, del mejor al peor.")
public record SuggestionsResponse(
    @Schema(
            description =
                "`OK`, `PAUSED` (la vacante está en `REVIEWING`, BR-MATCH-08) o `PENDING_EMBEDDING`"
                    + " (la vacante aún no tiene vector).")
        String status,
    @Schema(
            description =
                "Versión del algoritmo con que se puntuó (BR-MATCH-04); nulo si no hubo candidatos.")
        String algorithmVersion,
    @Schema(
            description =
                "Falso hasta que exista la calibración del protocolo de 300 pares: el puntaje se muestra,"
                    + " marcado como no calibrado, y no sirve para medir la precisión (ADR-0017).")
        boolean calibrated,
    @Schema(
            description =
                "Los candidatos, en el orden final: porcentaje mostrado y, a igualdad, `ACTIVELY_LOOKING` primero (BR-MATCH-07).")
        List<Candidate> candidates,
    @Schema(
            description =
                "Cuántos perfiles **nuevos** más puedes ver en la ventana de 24 h. Volver a ver uno que"
                    + " ya viste no gasta cuota.",
            example = "180")
        int remainingQuota) {

  /** Un candidato sugerido. */
  @Schema(description = "Un candidato sugerido, sin datos de contacto.")
  public record Candidate(
      @Schema(description = "Posición en el ranking, desde 1.", example = "1") int rank,
      @Schema(description = "Identificador opaco del perfil de candidato.")
          String candidateProfileId,
      Score score,
      @Schema(
              description =
                  "`ACTIVELY_LOOKING`, `OPEN`, `UNAVAILABLE` o `UNSET`, tal como lo ve esta cuenta: `UNSET` si el candidato"
                      + " la excluyó de ver su estado (BR-VIS-06). Solo ordena; nunca cambia el puntaje.")
          String availability,
      Profile profile,
      Eligibility eligibility,
      @Schema(
              description =
                  "Nombre y perfil del candidato (BR-DISC-01), sin foto ni datos de contacto. Solo"
                      + " aparece con `talent-discovery-identity` encendida para esta cuenta.")
          @JsonInclude(JsonInclude.Include.NON_NULL)
          Identity identity,
      @Schema(description = "Tu empresa ya lo procesó; aparece solo cuando es así (D12).")
          @JsonInclude(JsonInclude.Include.NON_DEFAULT)
          boolean processedByCompany) {}

  /** La identidad de un sugerido. */
  @Schema(description = "Nombre y perfil profesional, sin foto, correo, teléfono ni enlaces.")
  public record Identity(
      String fullName,
      String headline,
      @Schema(description = "Biografía, sin datos de contacto.") String about,
      @Schema(description = "Puestos, del más reciente al más antiguo.") List<Position> experiences,
      List<Study> education) {}

  /** Un puesto. */
  public record Position(
      String title,
      String company,
      String startDate,
      @Schema(description = "Nulo si sigue activo.") String endDate) {}

  /** Una formación. */
  public record Study(String degree, String institution, String completionDate) {}

  /** Las reglas de elegibilidad que incumple (BR-ELIG-12); nunca entran en el puntaje. */
  @Schema(
      description =
          "Las reglas de elegibilidad de la vacante que el candidato incumple, para decidir si"
              + " invitarlo pese a ellas (BR-ELIG-09). No cambian el puntaje (BR-ELIG-06).")
  public record Eligibility(
      @Schema(description = "Ya tiene una invitación directa vigente, que salta todas las reglas.")
          boolean invited,
      @Schema(
              description =
                  "Tipos de regla incumplidos, p. ej. `COUNTRY_OF_RESIDENCE`; vacía si cumple"
                      + " todas o está invitado.")
          List<String> unmetRules) {}

  /** El puntaje de compatibilidad con su desglose. */
  @Schema(
      description =
          "Puntaje de 0 a 100 con el desglose por dimensión y la afinidad semántica visible.")
  public record Score(
      @Schema(description = "Porcentaje de compatibilidad mostrado, entero.", example = "78")
          int overall,
      @Schema(
              description =
                  "Fracción de lo que la vacante pide que el candidato declaró (0 a 1). Las listas solo incluyen"
                      + " perfiles con una completitud mínima.",
              example = "0.8")
          double completeness,
      @Schema(
              description =
                  "`α`: peso de la afinidad semántica; 1 si la vacante no tiene requisitos comparables.",
              example = "0.3")
          double alpha,
      @Schema(
              description =
                  "Puntaje de la capa estructurada (0 a 1); 0 si no hay dimensiones disponibles.")
          double structured,
      @Schema(description = "Afinidad semántica calibrada (0 a 1), nunca el coseno bruto.")
          double semantic,
      List<Dimension> dimensions) {}

  /** Una fila del desglose. */
  @Schema(description = "Una dimensión del puntaje con su explicación.")
  public record Dimension(
      @Schema(
              description =
                  "`SKILLS`, `EXPERIENCE`, `EDUCATION`, `LOCATION_MODALITY`, `SALARY` o `LANGUAGES`.")
          String dimension,
      @Schema(
              description =
                  "`AVAILABLE`, `NOT_DECLARED` (el candidato no lo declaró), `NOT_APPLICABLE` (la vacante no lo"
                      + " pide) o `NOT_COMPARABLE` (p. ej. salarios en monedas distintas, BR-MATCH-10).")
          String status,
      @Schema(
              description =
                  "Puntaje de la dimensión (0 a 1); sin significado si no está `AVAILABLE`.")
          double score,
      @Schema(
              description =
                  "Peso con que contribuyó, renormalizado entre las dimensiones disponibles; 0 si quedó excluida.")
          double weight,
      @Schema(description = "Explicación en español con la evidencia citada.")
          String explanation) {}

  /** La tarjeta enmascarada: solo contexto profesional. */
  @Schema(
      description =
          "Contexto profesional del candidato, sin nombre, foto, contacto, enlaces ni instituciones.")
  public record Profile(
      String headline,
      String country,
      @Schema(description = "Años de experiencia acreditados.", example = "4.5")
          double yearsOfExperience,
      @Schema(description = "Nivel de formación terminado más alto.") String highestEducation,
      @Schema(description = "Hasta cinco habilidades.") List<String> topSkills) {}

  static SuggestionsResponse from(
      SuggestionsResult result, Map<UUID, CandidateIdentity> identities) {
    List<Candidate> candidates =
        IntStream.range(0, result.candidates().size())
            .mapToObj(
                i -> {
                  SuggestedCandidate suggested = result.candidates().get(i);
                  return candidate(i + 1, suggested, identities.get(suggested.profile().value()));
                })
            .toList();
    return new SuggestionsResponse(
        result.status().name(),
        result.algorithmVersion() == null ? null : result.algorithmVersion().value(),
        result.calibrated(),
        candidates,
        result.remainingQuota());
  }

  private static Candidate candidate(
      int rank, SuggestedCandidate suggested, CandidateIdentity identity) {
    CandidateCard card = suggested.card();
    return new Candidate(
        rank,
        suggested.profile().toString(),
        scoreOf(suggested.score()),
        suggested.availability().name(),
        new Profile(
            card.headline(),
            card.country(),
            card.yearsOfExperience(),
            card.highestEducation(),
            card.topSkills()),
        new Eligibility(suggested.eligibility().invited(), suggested.eligibility().unmetRules()),
        identity == null ? null : identityOf(identity),
        suggested.processedByCompany());
  }

  private static Identity identityOf(CandidateIdentity identity) {
    return new Identity(
        identity.fullName(),
        identity.headline(),
        identity.bio(),
        identity.positions().stream()
            .map(p -> new Position(p.title(), p.company(), text(p.startDate()), text(p.endDate())))
            .toList(),
        identity.studies().stream()
            .map(s -> new Study(s.degree(), s.institution(), text(s.completionDate())))
            .toList());
  }

  private static String text(LocalDate date) {
    return date == null ? null : date.toString();
  }

  /** El puntaje con su desglose tal como sale en cualquier respuesta (sugeridos y candidato). */
  static Score scoreOf(CompatibilityScore score) {
    List<Dimension> dimensions =
        score.breakdown().dimensions().stream().map(SuggestionsResponse::dimension).toList();
    return new Score(
        (int) Math.round(score.overall()),
        score.breakdown().completeness(),
        score.breakdown().alpha(),
        score.breakdown().structured(),
        score.breakdown().semantic(),
        dimensions);
  }

  private static Dimension dimension(DimensionScore d) {
    return new Dimension(
        d.dimension().name(), d.status().name(), d.score(), d.weight(), d.explanation());
  }
}
