package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedForm;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

/**
 * El formulario de postulación en pantalla (TDD de ats y tracker §10.6): las preguntas listas para
 * pintar y la lectura de lo enviado. Cada respuesta va en `a{posición}` y su «Confirmo» en
 * `c{posición}`; la huella en `fingerprint`.
 */
final class ApplicationFormLines {

  static final String FINGERPRINT = "fingerprint";
  private static final String ANSWER = "a";
  private static final String CONFIRM = "c";
  private static final Locale SPANISH = Locale.forLanguageTag("es");

  private ApplicationFormLines() {}

  /**
   * Una pregunta en pantalla.
   *
   * @param kind `text`, `number`, `yesno`, `single`, `multiple` o `file`: decide el control
   * @param fromProfile el perfil ya la responde; se pide confirmarla (BR-APPQ-06)
   */
  record Line(
      String name,
      String confirm,
      String kind,
      String prompt,
      boolean required,
      List<Choice> choices,
      String text,
      boolean fromProfile) {}

  /** Una opción con su etiqueta y si está marcada por el prellenado. */
  record Choice(String value, String label, boolean selected) {}

  static List<Line> of(ApplicationForm form) {
    return form.questions().stream().map(ApplicationFormLines::line).toList();
  }

  private static Line line(ApplicationForm.AskedQuestion q) {
    Set<String> prefilled = Set.copyOf(q.prefilled());
    List<String> values = "YES_NO".equals(q.type()) ? List.of("true", "false") : q.options();
    List<Choice> choices = new ArrayList<>();
    for (String value : values) {
      choices.add(new Choice(value, label(q.field(), value), prefilled.contains(value)));
    }
    return new Line(
        ANSWER + q.position(),
        CONFIRM + q.position(),
        kind(q.type()),
        q.prompt(),
        q.required(),
        choices,
        q.prefilled().isEmpty() ? "" : q.prefilled().get(0),
        !q.prefilled().isEmpty());
  }

  private static String kind(String type) {
    return switch (type) {
      case "NUMBER" -> "number";
      case "YES_NO" -> "yesno";
      case "SINGLE_CHOICE" -> "single";
      case "MULTIPLE_CHOICE" -> "multiple";
      case "FILE_UPLOAD" -> "file";
      default -> "text";
    };
  }

  // Las mismas palabras que el perfil del candidato (ProfileLabels de `cv`) para los catálogos.
  // Los archivos viajan en `f{posición}` y su id pasa a ser la respuesta `a{posición}`.
  static void attachUploads(
      UploadAnswerFileUseCase upload,
      AccountId candidate,
      MultiValueMap<String, String> params,
      MultiValueMap<String, MultipartFile> files) {
    AnswerUploads.apply(upload, candidate, params, files, "f", ANSWER);
  }

  static String label(String field, String value) {
    if (field == null) {
      return switch (value) {
        case "true" -> "Sí";
        case "false" -> "No";
        default -> value;
      };
    }
    return switch (field) {
      case "ACADEMIC_LEVEL" -> education(value);
      case "DESIRED_MODALITY" -> modality(value);
      case "PREFERRED_WORK_SCHEDULE" -> schedule(value);
      case "COUNTRY_OF_RESIDENCE" -> Locale.of("", value).getDisplayCountry(SPANISH);
      case "LANGUAGE_PROFICIENCY" -> "NATIVE".equals(value) ? "Nativo" : value;
      default -> label(null, value);
    };
  }

  private static String education(String level) {
    return switch (level) {
      case "SECONDARY" -> "Educación media";
      case "TECHNICAL" -> "Técnico";
      case "BACHELOR" -> "Licenciatura o grado";
      case "POSTGRAD_SPECIALIZATION" -> "Especialización o postgrado";
      case "MASTERS" -> "Maestría";
      case "DOCTORATE" -> "Doctorado";
      default -> level;
    };
  }

  private static String modality(String modality) {
    return switch (modality) {
      case "REMOTE" -> "Remoto";
      case "HYBRID" -> "Híbrido";
      case "ONSITE" -> "Presencial";
      default -> modality;
    };
  }

  private static String schedule(String schedule) {
    return switch (schedule) {
      case "FULL_TIME" -> "Tiempo completo";
      case "PART_TIME" -> "Medio tiempo";
      case "WEEKENDS" -> "Fines de semana";
      default -> schedule;
    };
  }

  /** Lo enviado, o nulo si la pantalla no tenía formulario (una vacante de un clic). */
  static SubmittedForm submitted(MultiValueMap<String, String> params) {
    String fingerprint = params.getFirst(FINGERPRINT);
    if (fingerprint == null) {
      return null;
    }
    Map<Integer, SubmittedForm.Answer> answers = new HashMap<>();
    params.forEach(
        (name, values) -> {
          Integer position = position(name, ANSWER);
          if (position != null) {
            answers.put(position, new SubmittedForm.Answer(values, confirmed(params, position)));
          }
        });
    // Una prellenada que se dejó vacía no manda `a{n}`, pero su «Confirmo» sí cuenta.
    params.keySet().stream()
        .map(name -> position(name, CONFIRM))
        .filter(p -> p != null && !answers.containsKey(p))
        .forEach(p -> answers.put(p, new SubmittedForm.Answer(List.of(), true)));
    return new SubmittedForm(fingerprint, answers);
  }

  private static boolean confirmed(MultiValueMap<String, String> params, int position) {
    return "true".equals(params.getFirst(CONFIRM + position));
  }

  private static Integer position(String name, String prefix) {
    if (!name.startsWith(prefix) || name.length() == prefix.length()) {
      return null;
    }
    try {
      int position = Integer.parseInt(name.substring(prefix.length()));
      return position >= 0 ? position : null;
    } catch (NumberFormatException _) {
      return null;
    }
  }
}
