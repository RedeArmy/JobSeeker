package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesCommand;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Las búsquedas guardadas por la API y por la pantalla: la cuenta sale del token. */
class SavedJobSearchControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId who = new AccountId(caller);
  private final List<Object> received = new ArrayList<>();
  private RuntimeException failure;
  private final SavedJobSearch sample =
      new SavedJobSearch(
          UUID.randomUUID(),
          who,
          "backend",
          WorkModality.HYBRID,
          "GT",
          true,
          SearchAlertFrequency.WEEKLY,
          Instant.EPOCH,
          Instant.parse("2026-12-10T10:00:00Z"));

  private final SavedJobSearchController api =
      new SavedJobSearchController(
          command -> {
            received.add(command);
            return List.of(sample);
          },
          account -> List.of(sample));
  private final SavedJobSearchScreenController screen =
      new SavedJobSearchScreenController(
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return List.of(sample);
          },
          account -> List.of(sample));

  @Test
  void theApiTranslatesTheBodyAndSendsTheAccountFromTheToken() {
    assertThat(api.searches(principal))
        .singleElement()
        .satisfies(
            i -> {
              assertThat(i.frequency()).isEqualTo("WEEKLY");
              assertThat(i.modality()).isEqualTo("HYBRID");
            });
    api.save(principal, new SavedJobSearchController.Request("java", " remote ", "gt", "daily"));
    api.save(principal, new SavedJobSearchController.Request(null, null, "GT", "WEEKLY"));
    api.remove(principal, sample.id().toString());

    assertThat(received)
        .containsExactly(
            new ManageSavedJobSearchesCommand.Add(
                who, "java", WorkModality.REMOTE, "gt", SearchAlertFrequency.DAILY),
            new ManageSavedJobSearchesCommand.Add(
                who, null, null, "GT", SearchAlertFrequency.WEEKLY),
            new ManageSavedJobSearchesCommand.Remove(who, sample.id()));
    assertThatThrownBy(
            () ->
                api.save(
                    principal, new SavedJobSearchController.Request("x", "MARTE", null, "DAILY")))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> api.remove(principal, "no-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theScreenListsInPlainWordsAndOffersTheModalities() {
    var model = new ExtendedModelMap();

    assertThat(screen.searches(principal, null, model)).isEqualTo("job/saved-searches");
    @SuppressWarnings("unchecked")
    var rows = (List<SavedJobSearchScreenController.Row>) model.get("searches");
    assertThat(rows)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.what()).isEqualTo("«backend» · Híbrido · GT");
              assertThat(r.frequency()).isEqualTo("Cada semana");
              assertThat(r.since()).isEqualTo("2026-12-10");
            });
    assertThat(model.get("error")).isNull();
    var onlyCountry =
        new SavedJobSearch(
            UUID.randomUUID(),
            who,
            null,
            null,
            "SV",
            true,
            SearchAlertFrequency.DAILY,
            Instant.EPOCH,
            Instant.EPOCH);
    var other =
        new SavedJobSearchScreenController(command -> List.of(), account -> List.of(onlyCountry));
    var m2 = new ExtendedModelMap();
    other.searches(principal, null, m2);
    @SuppressWarnings("unchecked")
    var r2 = (List<SavedJobSearchScreenController.Row>) m2.get("searches");
    assertThat(r2.get(0).what()).isEqualTo("SV");
    assertThat(r2.get(0).frequency()).isEqualTo("Cada día");
  }

  @Test
  void theScreenTranslatesOnlyTwoKnownErrorCodesAndNeverReflectsTheRest() {
    for (var entry :
        java.util.Map.of("invalid", "Escribe algo", "full", "Ya tienes 10").entrySet()) {
      var model = new ExtendedModelMap();
      screen.searches(principal, entry.getKey(), model);
      assertThat((String) model.get("error")).startsWith(entry.getValue());
    }
    var hostile = new ExtendedModelMap();
    screen.searches(principal, "<script>x</script>", hostile);
    assertThat(hostile.get("error")).isNull();
  }

  @Test
  void savingRedirectsAndARefusalComesBackAsAFixedCode() {
    assertThat(screen.save(principal, "java", "REMOTE", "gt", "DAILY"))
        .isEqualTo("redirect:/app/jobs/searches");
    assertThat(screen.save(principal, "java", "marte", null, "raro"))
        .isEqualTo("redirect:/app/jobs/searches");

    failure = new ValidationFailedException(List.of(new FieldViolation("searches", "TOO_MANY")));
    assertThat(screen.save(principal, "x", null, null, "DAILY"))
        .isEqualTo("redirect:/app/jobs/searches?error=full");
    failure = new ValidationFailedException(List.of(new FieldViolation("text", "REQUIRED")));
    assertThat(screen.save(principal, " ", null, null, "DAILY"))
        .isEqualTo("redirect:/app/jobs/searches?error=invalid");
    failure = null;
    assertThat(screen.remove(principal, sample.id().toString()))
        .isEqualTo("redirect:/app/jobs/searches");
    assertThatThrownBy(() -> screen.remove(principal, "x")).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aSearchWithOnlyATextOrOnlyAModalityIsShownWithJustThatAndTheApiAcceptsBlanks() {
    var onlyText =
        new SavedJobSearch(
            UUID.randomUUID(),
            who,
            "java",
            null,
            null,
            true,
            SearchAlertFrequency.DAILY,
            Instant.EPOCH,
            Instant.EPOCH);
    var onlyModality =
        new SavedJobSearch(
            UUID.randomUUID(),
            who,
            null,
            WorkModality.ONSITE,
            null,
            true,
            SearchAlertFrequency.DAILY,
            Instant.EPOCH,
            Instant.EPOCH);
    var other =
        new SavedJobSearchScreenController(
            command -> List.of(), account -> List.of(onlyText, onlyModality));
    var model = new ExtendedModelMap();

    other.searches(principal, null, model);

    @SuppressWarnings("unchecked")
    var rows = (List<SavedJobSearchScreenController.Row>) model.get("searches");
    assertThat(rows)
        .extracting(SavedJobSearchScreenController.Row::what)
        .containsExactly("«java»", "Presencial");
    api.save(principal, new SavedJobSearchController.Request("x", " ", null, "DAILY"));
    assertThat(received)
        .singleElement()
        .isEqualTo(
            new ManageSavedJobSearchesCommand.Add(
                who, "x", null, null, SearchAlertFrequency.DAILY));
  }
}
