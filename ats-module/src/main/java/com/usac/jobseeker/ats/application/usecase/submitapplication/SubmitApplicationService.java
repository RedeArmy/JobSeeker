package com.usac.jobseeker.ats.application.usecase.submitapplication;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.AnswerFileBinding;
import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationAnswersStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationOutbox;
import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswers;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.GivenAnswer;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.application.idempotency.IdempotencyKeysPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Postular es una sola
 * transacción con un orden fijo (regla 3 del TDD): validar la vacante, la preparación y el
 * duplicado; insertar la postulación con su historial; pedir a `matching` la copia del perfil;
 * publicar el evento. Si cualquier paso falla no queda nada: ni postulación sin foto, ni evento sin
 * postulación, ni clave de idempotencia gastada.
 */
public class SubmitApplicationService implements SubmitApplicationUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(SubmitApplicationService.class);
  private static final String USE_CASE = "submit_application";

  private final Ports ports;
  private final Forms forms;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  /** Los puertos de salida, agrupados para que el constructor siga siendo legible. */
  public record Ports(
      ActorCapabilityPort capabilities,
      IdempotencyKeysPort idempotency,
      JobApplicationGatePort gate,
      JobEligibilityPort eligibility,
      ApplicantReadinessPort readiness,
      ApplicationStorePort store,
      ApplicationSnapshotPort snapshots,
      DomainEventPublisherPort events) {

    public Ports {
      Objects.requireNonNull(capabilities, "capabilities");
      Objects.requireNonNull(idempotency, "idempotency");
      Objects.requireNonNull(gate, "gate");
      Objects.requireNonNull(eligibility, "eligibility");
      Objects.requireNonNull(readiness, "readiness");
      Objects.requireNonNull(store, "store");
      Objects.requireNonNull(snapshots, "snapshots");
      Objects.requireNonNull(events, "events");
    }
  }

  /** El formulario de `job` y dónde se guardan sus respuestas (TDD de ats y tracker §10.6). */
  public record Forms(
      ApplicationFormPort forms, ApplicationAnswersStorePort answers, AnswerFileStorePort files) {

    public Forms {
      Objects.requireNonNull(forms, "forms");
      Objects.requireNonNull(answers, "answers");
      Objects.requireNonNull(files, "files");
    }
  }

  public SubmitApplicationService(
      Ports ports, Forms forms, UseCaseMetricsPort metrics, Supplier<UUID> ids, Clock clock) {
    this.ports = Objects.requireNonNull(ports, "ports");
    this.forms = Objects.requireNonNull(forms, "forms");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public SubmittedApplication execute(SubmitApplicationCommand command) {
    if (!ports.capabilities().isCandidate(command.candidate())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    // La clave se reserva antes de cualquier efecto: un reintento simultáneo espera aquí a que este
    // confirme y recibe la misma postulación (regla 5 del TDD).
    if (command.idempotencyKey() != null) {
      Optional<String> earlier =
          ports
              .idempotency()
              .claim(command.candidate(), command.idempotencyKey(), requestHash(command));
      if (earlier.isPresent()) {
        return replay(earlier.get());
      }
    }
    ApplicantReadinessPort.Readiness ready = checkAll(command);
    List<ApplicationAnswer> answers = answersTo(command);
    UUID profile = ready.candidateProfileId().orElseThrow();
    Application.Transition submitted =
        Application.submit(
            new ApplicationId(ids.get()),
            profile,
            command.candidate(),
            command.jobPostingId(),
            ready.cvFileId().orElseThrow(),
            ids.get(),
            clock.instant());
    // BR-TRACK-01 lo impone el índice único, no la lectura previa: si otro envío ganó la carrera
    // entre la comprobación y aquí, este no escribe nada.
    if (!ports.store().insertIfNoneOpen(submitted.application(), submitted.change())) {
      throw failed(
          "already_applied",
          new ApplicationDeniedException(ApplicationDeniedException.Reason.ALREADY_APPLIED));
    }
    Application application = submitted.application();
    if (!answers.isEmpty()) {
      forms.answers().insertAll(application.id(), answers);
      // BR-APPQ-01: los archivos que respondió quedan de esta postulación; si otro envío usó alguno
      // entretanto, la sentencia condicional lo detecta y todo se deshace.
      AnswerFileBinding.attach(
          forms.files(), command.candidate(), application.id(), fileUses(answers), clock.instant());
    }
    ports
        .snapshots()
        .snapshotOnSubmit(command.candidate(), command.jobPostingId(), application.id());
    publish(application);
    if (command.idempotencyKey() != null) {
      ports
          .idempotency()
          .complete(command.candidate(), command.idempotencyKey(), application.id().toString());
    }
    metrics.count(USE_CASE, "submitted");
    LOG.info("event=application_submitted use_case={} Postulación enviada", USE_CASE);
    return SubmittedApplication.of(application);
  }

  // La vacante primero: si no existe para el candidato, no importa qué le falte a su perfil.
  private ApplicantReadinessPort.Readiness checkAll(SubmitApplicationCommand command) {
    switch (ports.gate().check(command.candidate(), command.jobPostingId())) {
      case NOT_FOUND -> throw failed("not_found", new NotFoundException());
      case OWN_JOB ->
          throw failed(
              "self_application",
              new ApplicationDeniedException(ApplicationDeniedException.Reason.SELF_APPLICATION));
      case NOT_ACCEPTING -> throw failed("not_accepting", new InvalidStateException());
      case OPEN -> {
        // Sigue con la elegibilidad y la preparación del candidato.
      }
    }
    // BR-ELIG-02/04: una regla que oculta la vacante la hace inexistente para él, como en el
    // listado; las demás le impiden postular y le dicen qué incumple (BR-ELIG-03). Va antes que la
    // preparación: si no puede postular, no tiene sentido pedirle que suba su CV.
    JobEligibilityPort.Eligibility eligible =
        ports.eligibility().check(command.candidate(), command.jobPostingId());
    if (eligible.hidden()) {
      throw failed("not_found", new NotFoundException());
    }
    if (!eligible.unmet().isEmpty()) {
      throw failed("not_eligible", new ApplicationNotEligibleException(eligible.unmet()));
    }
    ApplicantReadinessPort.Readiness ready = ports.readiness().check(command.candidate());
    if (!ready.ready()) {
      throw failed(
          "requirements_missing", new ApplicationRequirementsMissingException(ready.missing()));
    }
    // La lectura previa solo da un mensaje claro en el caso común; la garantía es el índice.
    if (ports
        .store()
        .hasOpenApplication(ready.candidateProfileId().orElseThrow(), command.jobPostingId())) {
      throw failed(
          "already_applied",
          new ApplicationDeniedException(ApplicationDeniedException.Reason.ALREADY_APPLIED));
    }
    return ready;
  }

  // BR-APPQ-13: el formulario se vuelve a pedir a `job` y se compara su huella con la que vio el
  // candidato; si cambió, no se guarda nada y la pantalla lo recarga. Las respuestas se validan
  // contra la pregunta de hoy y su origen se decide aquí, no en el cliente (BR-APPQ-05 y 06).
  private List<ApplicationAnswer> answersTo(SubmitApplicationCommand command) {
    ApplicationFormPort.Form form =
        forms.forms().formFor(command.candidate(), command.jobPostingId());
    SubmittedForm sent = command.form();
    // Un cuerpo sin huella es una postulación de un clic, como sin cuerpo.
    boolean noForm = sent == null || sent.fingerprint() == null;
    if (form.questions().isEmpty() && noForm) {
      return List.of();
    }
    if (noForm || !form.fingerprint().equals(sent.fingerprint())) {
      throw failed("stale_form", new StaleStateException());
    }
    try {
      Map<Integer, GivenAnswer> given = new HashMap<>();
      sent.answers()
          .forEach(
              (position, a) -> given.put(position, new GivenAnswer(a.values(), a.confirmed())));
      List<ApplicationAnswer> answered =
          ApplicationAnswers.answer(form.questions(), given, clock.instant());
      AnswerFileBinding.verify(forms.files(), command.candidate(), fileUses(answered));
      return answered;
    } catch (ValidationFailedException invalid) {
      throw failed("invalid_answers", invalid);
    }
  }

  // Las respuestas de archivo no vacías, con la posición donde se reportaría un error.
  private static List<AnswerFileBinding.Use> fileUses(List<ApplicationAnswer> answers) {
    return answers.stream()
        .filter(a -> a.question().type() == QuestionType.FILE_UPLOAD && !a.value().isEmpty())
        .map(
            a ->
                new AnswerFileBinding.Use(
                    "answers[" + a.question().position() + "]", UUID.fromString(a.value().get(0))))
        .toList();
  }

  // Lo guardado es el identificador; se devuelve la postulación como está ahora.
  private SubmittedApplication replay(String storedId) {
    Application application =
        ports
            .store()
            .findById(new ApplicationId(UUID.fromString(storedId)))
            .orElseThrow(
                () -> new IllegalStateException("La clave apunta a una postulación inexistente"));
    metrics.count(USE_CASE, "replayed");
    return SubmittedApplication.of(application);
  }

  private void publish(Application application) {
    ports
        .events()
        .publish(ApplicationOutbox.event(ids.get(), application, ApplicationEvents.SUBMITTED));
  }

  // La huella distingue la operación y la vacante: la misma clave para otra vacante es un error
  // del cliente, no una repetición.
  private static String requestHash(SubmitApplicationCommand command) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest((USE_CASE + ":" + command.jobPostingId()).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException impossible) {
      // Toda JVM trae SHA-256 (especificación de MessageDigest).
      throw new IllegalStateException(impossible);
    }
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
