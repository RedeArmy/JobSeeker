package com.usac.jobseeker.matching.application.usecase.embedentity;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.domain.service.ExperienceTexts;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TD-038 (§15.1): cada experiencia se embebe aparte, en el mismo trabajo que el perfil. */
class EmbedExperiencesTest {

  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final CandidateProfileId profile = new CandidateProfileId(UUID.randomUUID());
  private final InMemoryEmbeddingStore store = new InMemoryEmbeddingStore();
  private final List<String> sent = new ArrayList<>();
  private List<CandidateSignals.Experience> experiences =
      List.of(
          experience("Contador", 2010, "Cierres contables"),
          experience("Desarrollador", 2020, "Java y SQL"));
  private String model = "modelo-a";

  private static CandidateSignals.Experience experience(String title, int year, String text) {
    return new CandidateSignals.Experience(title, LocalDate.of(year, 1, 1), null, text);
  }

  private CandidateSignals signals() {
    return new CandidateSignals(
        profile,
        account,
        true,
        "Titular",
        "GT",
        "REMOTE",
        "FULL_TIME",
        false,
        null,
        experiences,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private EmbedProfileService service(int max) {
    return new EmbedProfileService(
        accountId -> Optional.of(signals()),
        new EmbeddingClientPort() {
          public String model() {
            return model;
          }

          public Embedded embed(EmbeddableText text) {
            sent.add(text.value());
            return new Embedded(EmbeddingVector.of(0.1f, 0.2f, 0.3f), model, false);
          }
        },
        store,
        (useCase, outcome) -> {},
        Clock.fixed(NOW, ZoneOffset.UTC),
        100_000,
        max);
  }

  private EmbedProfileUseCase.Result run(int max) {
    return service(max).execute(new EmbedProfileCommand(account));
  }

  private String hashOf(CandidateSignals.Experience experience) {
    return ExperienceTexts.of(experience).contentHash();
  }

  @Test
  void eachExperienceIsEmbeddedOnceAndOnlyWhatChangesIsEmbeddedAgain() {
    assertThat(run(20)).isEqualTo(EmbedProfileUseCase.Result.EMBEDDED);
    assertThat(sent).contains("Contador. Cierres contables", "Desarrollador. Java y SQL");
    assertThat(store.experiences.get(profile))
        .containsOnlyKeys(hashOf(experiences.get(0)), hashOf(experiences.get(1)));

    sent.clear();
    assertThat(run(20)).isEqualTo(EmbedProfileUseCase.Result.UNCHANGED);
    assertThat(sent).isEmpty();

    // Cambiar una experiencia borra la anterior y embebe solo la nueva (y el perfil, cuyo texto
    // también cambió).
    experiences = List.of(experiences.get(0), experience("Desarrollador", 2020, "Kotlin"));
    run(20);
    assertThat(sent)
        .contains("Desarrollador. Kotlin")
        .doesNotContain("Contador. Cierres contables");
    assertThat(store.experiences.get(profile))
        .containsOnlyKeys(hashOf(experiences.get(0)), hashOf(experiences.get(1)));
  }

  @Test
  void aNewModelReembedsTheExperiencesAndTheCapKeepsTheMostRecent() {
    run(1);
    assertThat(store.experiences.get(profile)).containsOnlyKeys(hashOf(experiences.get(1)));

    model = "modelo-b";
    sent.clear();
    run(1);
    assertThat(sent).contains("Desarrollador. Java y SQL");
    assertThat(store.experiences.get(profile))
        .containsEntry(hashOf(experiences.get(1)), "modelo-b");
  }

  // BR-DATA-05: anonimizada mientras el modelo trabajaba, no queda ningún vector de experiencia.
  @Test
  void anAnonymizedAccountKeepsNoExperienceVector() {
    run(20);
    store.anonymizeProfile(account);

    assertThat(store.experiences).doesNotContainKey(profile);
    assertThat(
            store.saveExperienceEmbedding(profile, "h", EmbeddingVector.of(0.1f), "modelo-a", NOW))
        .isFalse();
  }
}
