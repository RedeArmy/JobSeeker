package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.NoticeType;
import java.util.EnumMap;
import java.util.Map;

/**
 * Qué dice el correo de cada aviso. Son las mismas frases del inicio de la aplicación y, como allí,
 * ninguna lleva datos de otra persona ni de la postulación (ADR-0022, decisión 6). Una prueba exige
 * que cada tipo tenga la suya.
 */
public final class NoticeTexts {

  /** El asunto corto y la frase del cuerpo. */
  public record Text(String subject, String sentence) {}

  private static final Map<NoticeType, Text> TEXTS = build();

  private NoticeTexts() {}

  public static Text of(NoticeType type) {
    return TEXTS.get(type);
  }

  private static Map<NoticeType, Text> build() {
    Map<NoticeType, Text> texts = new EnumMap<>(NoticeType.class);
    texts.put(
        NoticeType.MEMBERSHIP_APPROVED,
        new Text(
            "tu pertenencia a la empresa fue aprobada",
            "Tu pertenencia a la empresa fue aprobada. Configura tu respaldo."));
    texts.put(
        NoticeType.MEMBERSHIP_REJECTED,
        new Text(
            "tu solicitud de pertenencia fue rechazada",
            "Tu solicitud de pertenencia a la empresa fue rechazada."));
    texts.put(
        NoticeType.REMOVED_FROM_COMPANY,
        new Text("un operador te retiró de la empresa", "Un operador te retiró de la empresa."));
    texts.put(
        NoticeType.BACKUP_REQUESTED,
        new Text(
            "un colega te pide ser su respaldo",
            "Un colega te pide ser su reclutador de respaldo."));
    texts.put(
        NoticeType.BACKUP_ACCEPTED,
        new Text("tu reclutador de respaldo aceptó", "Tu reclutador de respaldo aceptó."));
    texts.put(
        NoticeType.BACKUP_REMOVED,
        new Text(
            "te quedaste sin reclutador de respaldo",
            "Te quedaste sin reclutador de respaldo: configura uno nuevo."));
    texts.put(
        NoticeType.POSTINGS_RECEIVED,
        new Text(
            "recibiste vacantes como respaldo",
            "Recibiste vacantes como respaldo. Revísalas en «Mis vacantes»."));
    texts.put(
        NoticeType.POSTINGS_RETURNED,
        new Text(
            "recuperaste tus vacantes",
            "Recuperaste las vacantes que habían pasado a tu respaldo."));
    texts.put(
        NoticeType.POSTINGS_CLOSED,
        new Text(
            "se cerraron las vacantes publicadas de tu empresa",
            "Las vacantes publicadas de la empresa que dejaste se cerraron: no había respaldo."));
    texts.put(
        NoticeType.RECONTACT_INVITATION,
        new Text(
            "tienes una invitación para un proceso nuevo",
            "Tienes una invitación para un proceso nuevo. Revísala en «Invitaciones»."));
    texts.put(
        NoticeType.INVITATION_ACCEPTED,
        new Text(
            "un candidato aceptó tu invitación",
            "Un candidato aceptó tu invitación: ya está en el pipeline de la vacante."));
    texts.put(
        NoticeType.CONTACT_REQUEST,
        new Text(
            "un reclutador te invita a postular",
            "Un reclutador te invita a postular a una de sus vacantes. Revísala en «Invitaciones»."));
    texts.put(
        NoticeType.ELIGIBILITY_INVITATION,
        new Text(
            "un reclutador te invita a postular a su vacante",
            "Un reclutador te invita a postular a una vacante aunque no cumplas todos sus"
                + " requisitos. Revísala en «Invitaciones»."));
    texts.put(
        NoticeType.APPLICATION_UPDATED,
        new Text(
            "hay novedades en una de tus postulaciones",
            "Hay novedades en una de tus postulaciones. Revísala en «Mis postulaciones»."));
    texts.put(
        NoticeType.FOLLOW_UP_REQUEST,
        new Text(
            "te piden información sobre una postulación",
            "Un reclutador te pide información adicional sobre una de tus postulaciones."
                + " Respóndela en «Mis postulaciones»; no responder no detiene tu proceso."));
    texts.put(
        NoticeType.FOLLOW_UP_ANSWERED,
        new Text(
            "un candidato respondió tu solicitud",
            "Un candidato respondió tu solicitud de información. Revísala en el detalle de su"
                + " postulación."));
    texts.put(
        NoticeType.SAVED_SEARCH_DIGEST,
        new Text(
            "hay vacantes nuevas para una de tus búsquedas guardadas",
            "Hay vacantes nuevas que coinciden con una de tus búsquedas guardadas. Revísalas en"
                + " «Mis búsquedas»."));
    texts.put(
        NoticeType.SCHEDULED_TRANSITION_SKIPPED,
        new Text(
            "una transición programada de tu vacante no se ejecutó",
            "Una transición que programaste en una de tus vacantes no se ejecutó porque ya no"
                + " aplicaba. Revisa el estado de la vacante en «Mis vacantes»."));
    return texts;
  }
}
