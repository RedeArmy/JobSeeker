package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.multipart.MultipartFile;

/** El formulario de postulación en pantalla: preguntas para pintar y lectura de lo enviado. */
class ApplicationFormLinesTest {

  private static ApplicationForm.AskedQuestion question(
      int position, String type, String field, List<String> options, List<String> prefilled) {
    return new ApplicationForm.AskedQuestion(
        position, type, "¿Pregunta " + position + "?", true, options, field, null, prefilled);
  }

  @Test
  void eachTypeGetsItsControl() {
    var form =
        new ApplicationForm(
            "h1",
            List.of(
                question(0, "TEXT", null, List.of(), List.of()),
                question(1, "NUMBER", null, List.of(), List.of("4")),
                question(2, "YES_NO", null, List.of(), List.of()),
                question(
                    3, "SINGLE_CHOICE", "DESIRED_MODALITY", List.of("REMOTE"), List.of("REMOTE")),
                question(4, "MULTIPLE_CHOICE", null, List.of("a", "b"), List.of()),
                question(5, "FILE_UPLOAD", null, List.of(), List.of())));

    var lines = ApplicationFormLines.of(form);

    assertThat(lines)
        .extracting(ApplicationFormLines.Line::kind)
        .containsExactly("text", "number", "yesno", "single", "multiple", "file");
    assertThat(lines).extracting(ApplicationFormLines.Line::name).startsWith("a0", "a1");
    assertThat(lines.get(1).text()).isEqualTo("4");
    assertThat(lines.get(1).fromProfile()).isTrue();
    assertThat(lines.get(2).choices())
        .extracting(ApplicationFormLines.Choice::label)
        .containsExactly("Sí", "No");
    assertThat(lines.get(3).choices().get(0).selected()).isTrue();
    assertThat(lines.get(3).choices().get(0).label()).isEqualTo("Remoto");
  }

  @Test
  void catalogLabelsUseTheWordsOfTheProfile() {
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "BACHELOR"))
        .isEqualTo("Licenciatura o grado");
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "SECONDARY"))
        .isEqualTo("Educación media");
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "TECHNICAL")).isEqualTo("Técnico");
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "POSTGRAD_SPECIALIZATION"))
        .isEqualTo("Especialización o postgrado");
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "MASTERS")).isEqualTo("Maestría");
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "DOCTORATE")).isEqualTo("Doctorado");
    assertThat(ApplicationFormLines.label("ACADEMIC_LEVEL", "X")).isEqualTo("X");
    assertThat(ApplicationFormLines.label("DESIRED_MODALITY", "HYBRID")).isEqualTo("Híbrido");
    assertThat(ApplicationFormLines.label("DESIRED_MODALITY", "ONSITE")).isEqualTo("Presencial");
    assertThat(ApplicationFormLines.label("DESIRED_MODALITY", "X")).isEqualTo("X");
    assertThat(ApplicationFormLines.label("PREFERRED_WORK_SCHEDULE", "FULL_TIME"))
        .isEqualTo("Tiempo completo");
    assertThat(ApplicationFormLines.label("PREFERRED_WORK_SCHEDULE", "PART_TIME"))
        .isEqualTo("Medio tiempo");
    assertThat(ApplicationFormLines.label("PREFERRED_WORK_SCHEDULE", "WEEKENDS"))
        .isEqualTo("Fines de semana");
    assertThat(ApplicationFormLines.label("PREFERRED_WORK_SCHEDULE", "X")).isEqualTo("X");
    assertThat(ApplicationFormLines.label("COUNTRY_OF_RESIDENCE", "GT")).isEqualTo("Guatemala");
    assertThat(ApplicationFormLines.label("LANGUAGE_PROFICIENCY", "NATIVE")).isEqualTo("Nativo");
    assertThat(ApplicationFormLines.label("LANGUAGE_PROFICIENCY", "B2")).isEqualTo("B2");
    assertThat(ApplicationFormLines.label(null, "false")).isEqualTo("No");
    assertThat(ApplicationFormLines.label(null, "otro")).isEqualTo("otro");
  }

  @Test
  void whatWasSentIsReadByPositionAndAnEmptyConfirmedAnswerStillCounts() {
    var params = new LinkedMultiValueMap<String, String>();
    params.add("fingerprint", "h1");
    params.add("a0", "REMOTE");
    params.add("c0", "true");
    params.add("a2", "texto");
    params.add("c3", "true");
    params.add("a", "sin posición");
    params.add("ax", "no es número");
    params.add("a-1", "negativa");

    var submitted = ApplicationFormLines.submitted(params);

    assertThat(submitted.fingerprint()).isEqualTo("h1");
    assertThat(submitted.answers()).containsOnlyKeys(0, 2, 3);
    assertThat(submitted.answers().get(0).confirmed()).isTrue();
    assertThat(submitted.answers().get(2).confirmed()).isFalse();
    assertThat(submitted.answers().get(3).values()).isEmpty();
    assertThat(ApplicationFormLines.submitted(new LinkedMultiValueMap<>())).isNull();
  }

  @Test
  void aFileFieldIsUploadedAndItsIdBecomesTheAnswer() {
    var me = new AccountId(UUID.randomUUID());
    UUID stored = UUID.randomUUID();
    List<String> uploaded = new ArrayList<>();
    var params = new LinkedMultiValueMap<String, String>();
    var files = new LinkedMultiValueMap<String, MultipartFile>();
    files.add("f1", new Stub("a.pdf", new byte[] {1}));
    files.add("f2", new Stub("", new byte[0]));
    files.add("fx", new Stub("b.pdf", new byte[] {2}));
    files.add("otro", new Stub("c.pdf", new byte[] {3}));
    files.add("f", new Stub("d.pdf", new byte[] {4}));

    ApplicationFormLines.attachUploads(
        command -> {
          uploaded.add(command.originalName());
          return new AnswerFileView(stored, "a.pdf", "application/pdf", 1, Instant.EPOCH, false);
        },
        me,
        params,
        files);
    ApplicationFormLines.attachUploads(command -> null, me, params, null);

    assertThat(uploaded).containsExactly("a.pdf");
    assertThat(params.getFirst("a1")).isEqualTo(stored.toString());
    assertThat(params).doesNotContainKey("a2");
  }

  @Test
  void everyRejectionReasonHasAMessage() {
    for (var reason : FileRejectedException.Reason.values()) {
      assertThat(AnswerUploads.message(new FileRejectedException(reason))).isNotBlank();
    }
  }

  private record Stub(String originalFilename, byte[] content) implements MultipartFile {
    @Override
    public String getName() {
      return "f";
    }

    @Override
    public String getOriginalFilename() {
      return originalFilename;
    }

    @Override
    public String getContentType() {
      return null;
    }

    @Override
    public boolean isEmpty() {
      return content.length == 0;
    }

    @Override
    public long getSize() {
      return content.length;
    }

    @Override
    public byte[] getBytes() {
      return content;
    }

    @Override
    public java.io.InputStream getInputStream() {
      return new java.io.ByteArrayInputStream(content);
    }

    @Override
    public void transferTo(java.io.File dest) {
      throw new UnsupportedOperationException();
    }
  }
}
