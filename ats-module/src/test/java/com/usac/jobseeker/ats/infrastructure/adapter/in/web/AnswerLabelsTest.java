package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.getapplication.ApplicationDetail;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las respuestas del formulario como las ve el reclutador (BR-APPQ-09). */
class AnswerLabelsTest {

  private static ApplicationDetail.Answer answer(
      String type, String field, List<String> value, String source, AnswerFileView file) {
    return new ApplicationDetail.Answer(
        0, type, "¿Pregunta?", List.of(), field, null, value, source, file);
  }

  @Test
  void aTextAnswerSaysWhereItCameFrom() {
    var shown =
        AnswerLabels.shown(
            List.of(
                answer("TEXT", null, List.of("Me gusta"), "CANDIDATE_PROVIDED", null),
                answer("TEXT", null, List.of(), "CANDIDATE_PROVIDED", null),
                answer("YES_NO", null, List.of("true"), "AUTO_FILLED_FROM_PROFILE", null)));

    assertThat(shown)
        .extracting(AnswerLabels.Shown::answer, AnswerLabels.Shown::origin)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("Me gusta", "Escrita por el candidato"),
            org.assertj.core.groups.Tuple.tuple("Sin respuesta", "Escrita por el candidato"),
            org.assertj.core.groups.Tuple.tuple("Sí", "Del perfil"));
    assertThat(shown).extracting(AnswerLabels.Shown::fileId).containsOnlyNulls();
  }

  // BR-DATA-05: con el archivo borrado se dice y no se ofrece descarga.
  @Test
  void aFileAnswerShowsTheNameAndOnlyOffersTheDownloadWhileItExists() {
    UUID id = UUID.randomUUID();
    var live = new AnswerFileView(id, "carta.pdf", "application/pdf", 10, Instant.EPOCH, false);
    var erased = new AnswerFileView(id, "archivo", "application/pdf", 10, Instant.EPOCH, true);

    var shown =
        AnswerLabels.shown(
            List.of(
                answer("FILE_UPLOAD", null, List.of(id.toString()), "CANDIDATE_PROVIDED", live),
                answer("FILE_UPLOAD", null, List.of(id.toString()), "CANDIDATE_PROVIDED", erased)));

    assertThat(shown.get(0).answer()).isEqualTo("carta.pdf");
    assertThat(shown.get(0).fileId()).isEqualTo(id);
    assertThat(shown.get(1).answer()).isEqualTo("Archivo eliminado por el titular");
    assertThat(shown.get(1).fileId()).isNull();
  }

  @Test
  void profileCatalogsUseTheSameWordsAsTheProfile() {
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "BACHELOR")).isEqualTo("Licenciatura o grado");
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "SECONDARY")).isEqualTo("Educación media");
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "TECHNICAL")).isEqualTo("Técnico");
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "POSTGRAD_SPECIALIZATION"))
        .isEqualTo("Especialización o postgrado");
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "MASTERS")).isEqualTo("Maestría");
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "DOCTORATE")).isEqualTo("Doctorado");
    assertThat(AnswerLabels.label("ACADEMIC_LEVEL", "OTRO")).isEqualTo("OTRO");
    assertThat(AnswerLabels.label("DESIRED_MODALITY", "REMOTE")).isEqualTo("Remoto");
    assertThat(AnswerLabels.label("DESIRED_MODALITY", "HYBRID")).isEqualTo("Híbrido");
    assertThat(AnswerLabels.label("DESIRED_MODALITY", "ONSITE")).isEqualTo("Presencial");
    assertThat(AnswerLabels.label("DESIRED_MODALITY", "OTRA")).isEqualTo("OTRA");
    assertThat(AnswerLabels.label("PREFERRED_WORK_SCHEDULE", "FULL_TIME"))
        .isEqualTo("Tiempo completo");
    assertThat(AnswerLabels.label("PREFERRED_WORK_SCHEDULE", "PART_TIME"))
        .isEqualTo("Medio tiempo");
    assertThat(AnswerLabels.label("PREFERRED_WORK_SCHEDULE", "WEEKENDS"))
        .isEqualTo("Fines de semana");
    assertThat(AnswerLabels.label("PREFERRED_WORK_SCHEDULE", "OTRO")).isEqualTo("OTRO");
    assertThat(AnswerLabels.label("COUNTRY_OF_RESIDENCE", "GT")).isEqualTo("Guatemala");
    assertThat(AnswerLabels.label("LANGUAGE_PROFICIENCY", "NATIVE")).isEqualTo("Nativo");
    assertThat(AnswerLabels.label("LANGUAGE_PROFICIENCY", "B2")).isEqualTo("B2");
    assertThat(AnswerLabels.label("SKILL", "false")).isEqualTo("No");
    assertThat(AnswerLabels.label(null, "true")).isEqualTo("Sí");
    assertThat(AnswerLabels.label(null, "texto")).isEqualTo("texto");
  }
}
