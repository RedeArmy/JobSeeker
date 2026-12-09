package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.listmyinvitations.Invitation;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedApplication;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedForm;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileCommand;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

/** Postular desde la pantalla: llama a `ats` con la clave y traduce cada rechazo a un mensaje. */
class ApplyScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID job = UUID.randomUUID();
  private final UUID application = UUID.randomUUID();
  private final List<SubmitApplicationCommand> sent = new ArrayList<>();

  private final UUID invitation = UUID.randomUUID();
  private final List<RespondInvitationCommand> responses = new ArrayList<>();
  private ApplicationForm form = new ApplicationForm("vacio", List.of());

  private final List<UploadAnswerFileCommand> uploads = new ArrayList<>();
  private final UUID storedFile = UUID.randomUUID();
  private final UploadAnswerFileUseCase upload =
      command -> {
        uploads.add(command);
        return new AnswerFileView(
            storedFile, "carta.pdf", "application/pdf", 10, Instant.EPOCH, false);
      };

  private final ApplyScreenController controller =
      new ApplyScreenController(
          command -> {
            sent.add(command);
            return new SubmittedApplication(
                application, command.jobPostingId(), "ACTIVE", "NEW", 1, Instant.EPOCH);
          },
          query -> form,
          candidate -> List.of(new Invitation(invitation, job, Instant.EPOCH, "RECONTACT")),
          command -> {
            responses.add(command);
            return Optional.of(application);
          },
          upload);

  private static final ApplicationForm.AskedQuestion MODALITY =
      new ApplicationForm.AskedQuestion(
          0,
          "SINGLE_CHOICE",
          "¿Qué modalidad?",
          true,
          List.of("REMOTE", "HYBRID", "ONSITE"),
          "DESIRED_MODALITY",
          null,
          List.of("HYBRID"));
  private static final ApplicationForm.AskedQuestion WHY =
      new ApplicationForm.AskedQuestion(
          1, "TEXT", "¿Por qué?", false, List.of(), null, null, List.of());

  private static MultiValueMap<String, String> params(String... pairs) {
    MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      params.add(pairs[i], pairs[i + 1]);
    }
    return params;
  }

  @SuppressWarnings("unchecked")
  private static List<String> errors(ExtendedModelMap model) {
    return (List<String>) model.get("errors");
  }

  @SuppressWarnings("unchecked")
  private static List<ApplyScreenController.Link> links(ExtendedModelMap model) {
    return (List<ApplyScreenController.Link>) model.get("links");
  }

  @Test
  void applyingSendsTheCallerTheJobAndTheKeyAndAnswersWithTheApplication() {
    var model = new ExtendedModelMap();

    assertThat(controller.apply(principal, job.toString(), "clave-1", params(), null, model))
        .isEqualTo("tracker/apply :: done");

    assertThat(model).containsEntry("applicationId", application);
    assertThat(sent)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.candidate().value()).isEqualTo(caller);
              assertThat(c.jobPostingId()).isEqualTo(job);
              assertThat(c.idempotencyKey()).isEqualTo("clave-1");
              // Sin huella la pantalla no tenía formulario: una vacante de un clic.
              assertThat(c.form()).isNull();
            });
  }

  @Test
  void aBlankKeyIsNoKeyAndAJobThatIsNotAUuidDoesNotExist() {
    controller.apply(principal, job.toString(), " ", params(), null, new ExtendedModelMap());
    var model = new ExtendedModelMap();
    var noParams = params();

    assertThat(sent.get(0).idempotencyKey()).isNull();
    assertThatThrownBy(() -> controller.apply(principal, "x", null, noParams, null, model))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void whatIsMissingIsListedWithWhereToCompleteIt() {
    var model = new ExtendedModelMap();

    assertThat(
            controller.missing(
                new ApplicationRequirementsMissingException(List.of("CV", "CONTACT", "OTRO")),
                model))
        .isEqualTo("tracker/apply :: errors");

    assertThat(errors(model)).containsExactly("Antes de postular te falta:");
    assertThat(links(model))
        .extracting(ApplyScreenController.Link::href)
        .containsExactly("/app/candidate-cv", "/app/candidate-profile", "/app/home");
  }

  @Test
  void everyRejectionHasItsSpanishMessage() {
    var already = new ExtendedModelMap();
    controller.denied(
        new ApplicationDeniedException(ApplicationDeniedException.Reason.ALREADY_APPLIED), already);
    var own = new ExtendedModelMap();
    controller.denied(
        new ApplicationDeniedException(ApplicationDeniedException.Reason.SELF_APPLICATION), own);
    var model = new ExtendedModelMap();

    assertThat(errors(already)).containsExactly("Ya postulaste a esta vacante.");
    assertThat(links(already))
        .extracting(ApplyScreenController.Link::href)
        .containsExactly("/app/applications");
    assertThat(errors(own)).containsExactly("No puedes postular a una vacante tuya.");
    controller.notAccepting(model);
    assertThat(errors(model)).containsExactly("Esta vacante dejó de recibir postulaciones.");
    controller.gone(model);
    assertThat(errors(model)).containsExactly("Esta vacante ya no está disponible.");
    controller.notCandidate(model);
    assertThat(errors(model)).first().asString().contains("capacidad de candidato");
    assertThat(controller.reload(model)).isEqualTo("tracker/apply :: errors");
    assertThat(errors(model)).first().asString().contains("Recarga");
  }

  // ---- formulario de postulación (TDD de ats y tracker §10.6) ----

  @SuppressWarnings("unchecked")
  @Test
  void theFormShowsTheCatalogInSpanishAndMarksWhatTheProfileAnswers() {
    form = new ApplicationForm("h1", List.of(MODALITY, WHY));
    var model = new ExtendedModelMap();

    assertThat(controller.form(principal, job.toString(), "clave-1", model))
        .isEqualTo("tracker/apply :: form");

    var lines = (List<ApplicationFormLines.Line>) model.get("questions");
    assertThat(model).containsEntry("fingerprint", "h1").containsEntry("idempotencyKey", "clave-1");
    assertThat(model.get("action")).isEqualTo("/app/jobs/" + job + "/application");
    ApplicationFormLines.Line modality = lines.get(0);
    assertThat(modality.kind()).isEqualTo("single");
    assertThat(modality.fromProfile()).isTrue();
    assertThat(modality.choices())
        .extracting(ApplicationFormLines.Choice::label)
        .containsExactly("Remoto", "Híbrido", "Presencial");
    assertThat(modality.choices())
        .filteredOn(ApplicationFormLines.Choice::selected)
        .extracting(ApplicationFormLines.Choice::value)
        .containsExactly("HYBRID");
    assertThat(lines.get(1).name()).isEqualTo("a1");
    assertThat(lines.get(1).fromProfile()).isFalse();
  }

  @Test
  void theAnswersAndTheirConfirmationReachAtsByPosition() {
    controller.apply(
        principal,
        job.toString(),
        null,
        params("fingerprint", "h1", "a0", "HYBRID", "c0", "true", "a1", "Me interesa", "c9", "x"),
        null,
        new ExtendedModelMap());

    SubmittedForm sentForm = sent.get(0).form();
    assertThat(sentForm.fingerprint()).isEqualTo("h1");
    assertThat(sentForm.answers().get(0))
        .isEqualTo(new SubmittedForm.Answer(List.of("HYBRID"), true));
    assertThat(sentForm.answers().get(1))
        .isEqualTo(new SubmittedForm.Answer(List.of("Me interesa"), false));
    // Un «Confirmo» sin respuesta llega como respuesta vacía: `ats` dirá que falta.
    assertThat(sentForm.answers().get(9)).isEqualTo(new SubmittedForm.Answer(List.of(), true));
  }

  @Test
  void eachInvalidAnswerIsNamedByItsNumberAndAChangedFormAsksToReload() {
    var model = new ExtendedModelMap();
    controller.invalid(
        new ValidationFailedException(
            List.of(
                new FieldViolation("answers[0]", "NOT_CONFIRMED"),
                new FieldViolation("answers[1]", "REQUIRED"),
                new FieldViolation("answers[2]", "INVALID_VALUE"))),
        model);
    assertThat(errors(model))
        .containsExactly(
            "Pregunta 1: confirma la respuesta tomada de tu perfil, o cámbiala.",
            "Pregunta 2: falta la respuesta.",
            "Pregunta 3: la respuesta no es válida.");

    var stale = new ExtendedModelMap();
    controller.formChanged(stale);
    assertThat(errors(stale)).first().asString().contains("cambiaron");
  }

  // BR-VIS-10: aceptar una invitación a una vacante con preguntas pasa por el mismo formulario.
  @Test
  void anInvitationIsAcceptedWithItsAnswers() {
    form = new ApplicationForm("h1", List.of(WHY));
    var page = new ExtendedModelMap();
    assertThat(controller.invitationForm(principal, invitation.toString(), page))
        .isEqualTo("tracker/invitation-form");
    assertThat(page.get("action")).isEqualTo("/app/invitations/" + invitation + "/answers");
    assertThat(controller.invitationForm(principal, UUID.randomUUID().toString(), page))
        .isEqualTo("redirect:/app/invitations?message=gone");

    var model = new ExtendedModelMap();
    assertThat(
            controller.acceptWithAnswers(
                principal,
                invitation.toString(),
                params("fingerprint", "h1", "a0", "x"),
                null,
                model))
        .isEqualTo("tracker/apply :: done");
    assertThat(responses)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.accept()).isTrue();
              assertThat(r.form().fingerprint()).isEqualTo("h1");
            });
  }

  // BR-APPQ-01: el archivo se sube aparte y su identificador pasa a ser la respuesta de esa
  // posición; un campo de archivo vacío no sube nada.
  @Test
  void aChosenFileIsUploadedAndItsIdBecomesTheAnswer() {
    var files = new org.springframework.util.LinkedMultiValueMap<String, MultipartFile>();
    files.add("f0", new Stub("mi carta.pdf", "%PDF-1.7".getBytes()));
    files.add("f1", new Stub("", new byte[0]));

    controller.apply(
        principal,
        job.toString(),
        null,
        params("fingerprint", "h1", "a1", "texto"),
        files,
        new ExtendedModelMap());

    assertThat(uploads)
        .singleElement()
        .satisfies(u -> assertThat(u.originalName()).isEqualTo("mi carta.pdf"));
    assertThat(sent.get(0).form().answers().get(0).values()).containsExactly(storedFile.toString());
    assertThat(sent.get(0).form().answers().get(1).values()).containsExactly("texto");
  }

  @Test
  void aRejectedFileExplainsWhy() {
    var model = new ExtendedModelMap();

    assertThat(
            controller.fileRejected(
                new FileRejectedException(FileRejectedException.Reason.TOO_LARGE), model))
        .isEqualTo("tracker/apply :: errors");
    assertThat(model.get("errors").toString()).contains("5 MB");
    assertThat(controller.storageDown(model)).isEqualTo("tracker/apply :: errors");
  }

  /** Un archivo recibido, sin servidor: lo mínimo que lee `AnswerUploads`. */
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
