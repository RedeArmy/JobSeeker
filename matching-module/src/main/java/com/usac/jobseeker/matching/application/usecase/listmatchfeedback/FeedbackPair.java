package com.usac.jobseeker.matching.application.usecase.listmatchfeedback;

import java.time.Instant;
import java.util.UUID;

/**
 * Una valoración para elegir qué etiquetar (BR-MATCH-11, TD-037). Sin cuentas: solo el par, el
 * lado, el veredicto, el motivo y el puntaje valorado. `disagreement` dice por qué conviene mirarla
 * primero, o es nulo.
 */
public record FeedbackPair(
    UUID candidateProfileId,
    UUID jobPostingId,
    String role,
    String verdict,
    String reason,
    double overall,
    boolean calibrated,
    String algorithmVersion,
    Instant at,
    String disagreement) {}
