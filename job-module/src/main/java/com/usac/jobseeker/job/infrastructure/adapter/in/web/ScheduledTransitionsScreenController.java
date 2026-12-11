package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.uuidOrNotFound;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions.ListScheduledJobPostingTransitionsUseCase;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionCommand;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionUseCase;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import com.usac.jobseeker.job.infrastructure.config.JobProperties;
import java.security.Principal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * El panel de transiciones programadas dentro de la pantalla de gestión (BR-JOB-12 a 20). Es un
 * fragmento que la pantalla pide aparte al cargar: con la bandera `scheduled-transitions` apagada
 * responde `404` y la pantalla no muestra nada. La hora que escribe el reclutador se interpreta en
 * la zona configurada y se guarda en UTC; un error viaja como código fijo y el panel lo traduce.
 */
@Controller
public class ScheduledTransitionsScreenController {

  private static final String PANEL_VIEW = "job/scheduled-transitions :: panel";
  private static final String ROOT = "/app/jobs/{id}/scheduled-transitions";

  /** Los cuatro pares que se pueden programar, con el texto que ve el reclutador (BR-JOB-12). */
  private static final Map<String, String> PAIRS =
      Map.of(
          "DRAFT>PUBLISHED", "Publicar el borrador",
          "PUBLISHED>CLOSED", "Cerrar la vacante",
          "CLOSED>PUBLISHED", "Reabrir la vacante",
          "ARCHIVED>DELETED", "Eliminar la archivada");

  private final ScheduleJobPostingTransitionUseCase schedule;
  private final CancelScheduledJobPostingTransitionUseCase cancel;
  private final ListScheduledJobPostingTransitionsUseCase list;
  private final ZoneId zone;

  public ScheduledTransitionsScreenController(
      ScheduleJobPostingTransitionUseCase schedule,
      CancelScheduledJobPostingTransitionUseCase cancel,
      ListScheduledJobPostingTransitionsUseCase list,
      JobProperties properties) {
    this.schedule = schedule;
    this.cancel = cancel;
    this.list = list;
    this.zone = ZoneId.of(properties.scheduling().zone());
  }

  /** Una programación como se muestra. */
  public record Row(UUID id, String what, String when, String state, boolean pending) {}

  @GetMapping(ROOT)
  String panel(Principal principal, @PathVariable("id") String id, Model model) {
    return fill(principal, id, model, null);
  }

  @PostMapping(ROOT)
  String create(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "pair", required = false) String pair,
      @RequestParam(name = "when", required = false) String when,
      Model model) {
    ScheduleJobPostingTransitionCommand command = command(principal, id, pair, when);
    if (command == null) {
      return fill(principal, id, model, "Elige qué cambio programar y la fecha con su hora.");
    }
    try {
      schedule.execute(command);
    } catch (ValidationFailedException refused) {
      return fill(principal, id, model, describe(refused));
    }
    return fill(principal, id, model, null);
  }

  @PostMapping(ROOT + "/{scheduleId}/cancel")
  String remove(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("scheduleId") String scheduleId,
      Model model) {
    cancel.execute(
        new CancelScheduledJobPostingTransitionUseCase.Command(
            caller(principal), postingId(id), uuidOrNotFound(scheduleId)));
    return fill(principal, id, model, null);
  }

  // La hora llega como la escribe el navegador (`2026-12-20T14:00`) y se lee en la zona del
  // sistema; si algo no se puede leer, la orden no existe y el panel pide corregir.
  private ScheduleJobPostingTransitionCommand command(
      Principal principal, String id, String pair, String when) {
    if (pair == null || !PAIRS.containsKey(pair) || when == null) {
      return null;
    }
    try {
      String[] ends = pair.split(">");
      return new ScheduleJobPostingTransitionCommand(
          caller(principal),
          postingId(id),
          JobStatus.valueOf(ends[0]),
          JobStatus.valueOf(ends[1]),
          LocalDateTime.parse(when).atZone(zone).toInstant());
    } catch (DateTimeException _) {
      return null;
    }
  }

  private String fill(Principal principal, String id, Model model, String error) {
    JobPostingId posting = postingId(id);
    List<ScheduledTransition> all = list.execute(caller(principal), posting);
    model.addAttribute("jobId", posting.value());
    model.addAttribute("schedules", all.stream().map(this::row).toList());
    model.addAttribute(
        "pairs", PAIRS.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList());
    model.addAttribute("zoneName", zone.getId());
    model.addAttribute("error", error);
    return PANEL_VIEW;
  }

  private Row row(ScheduledTransition s) {
    String state =
        switch (s.state()) {
          case PENDING -> "Pendiente";
          case EXECUTED -> "Ejecutada";
          case CANCELLED -> "Cancelada";
          case SKIPPED -> "Omitida: " + reason(s.skipReason());
        };
    return new Row(
        s.id(),
        PAIRS.get(s.from() + ">" + s.to()),
        JobLabels.day(s.scheduledAt())
            + " "
            + s.scheduledAt().atZone(zone).toLocalTime().withSecond(0).withNano(0),
        state,
        s.isPending());
  }

  private static String reason(ScheduledTransition.SkipReason reason) {
    return switch (reason) {
      case POSTING_GONE -> "la vacante ya no existe";
      case EXPIRED -> "pasó demasiado tiempo desde su fecha";
      case STATE_CHANGED -> "la vacante ya no estaba en el estado esperado";
      case PUBLISHING_DENIED -> "la cuenta no podía publicar en ese momento";
      case OWNER_NOT_RECRUITER -> "la cuenta ya no es reclutadora";
      case REQUIRED_TO_PUBLISH -> "faltaba un requisito para publicar";
    };
  }

  // Solo códigos conocidos, con texto propio: nada de lo que llega se refleja.
  private static String describe(ValidationFailedException refused) {
    String code = refused.violations().isEmpty() ? "" : refused.violations().getFirst().code();
    return switch (code) {
      case "SCHEDULE_PAST" -> "La fecha debe ser futura, con al menos un minuto de margen.";
      case "SCHEDULE_TOO_FAR" -> "La fecha queda más lejos de lo que se permite programar.";
      case "CHAIN_ORDER" -> "Las fechas de una cadena deben seguir el orden de los cambios.";
      default -> "No se pudo programar ese cambio.";
    };
  }
}
