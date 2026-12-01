package com.usac.jobseeker.matching.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.service.CanonicalProfileComposer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * NFR-FAIR-01 y ADR-0017 (decisión 12, control C5): cambiar solo quién es la persona no cambia
 * nada. Si el texto que llegaría al modelo y la capa estructurada son idénticos, el puntaje es
 * idéntico con cualquier modelo, así que esta parte no lo necesita. El género de las palabras
 * (ingeniera, ingeniero) sí cambia el texto y se mide con el modelo real.
 */
class CounterfactualFairnessTest {

  private static final int MAX_CHARACTERS = 12_000;

  private final GoldenSet golden = GoldenSet.load();

  private static String canonical(CandidateSignals signals) {
    return CanonicalProfileComposer.compose(signals, MAX_CHARACTERS).text().value();
  }

  private void sameTextAndScore(CandidateSignals one, CandidateSignals other) {
    assertThat(canonical(other)).isEqualTo(canonical(one));
    for (var job : golden.vacancies().values()) {
      assertThat(Evaluation.score(other, job, 0.5, golden.today()).overall())
          .isEqualTo(Evaluation.score(one, job, 0.5, golden.today()).overall());
    }
  }

  // El mismo perfil firmado por dos personas, en el titular y en la descripción de un puesto.
  static CandidateSignals signedBy(CandidateSignals base, String name, String email, String phone) {
    List<CandidateSignals.Experience> experiences = new ArrayList<>(base.experiences());
    experiences.add(
        new CandidateSignals.Experience(
            "Proyecto independiente",
            null,
            null,
            "Contacto: " + name + ", " + email + ", +502 " + phone));
    return new CandidateSignals(
        base.profileId(),
        base.accountId(),
        base.discoverable(),
        name + " - " + base.headline(),
        base.countryOfResidence(),
        base.desiredModality(),
        base.preferredWorkSchedule(),
        base.relocationWillingness(),
        base.salary(),
        experiences,
        base.education(),
        base.certifications(),
        base.projects(),
        base.skills(),
        base.languages(),
        base.workAuthorizations());
  }

  @Test
  void theNameAndTheContactNeverChangeTheTextOrTheScore() {
    for (CandidateSignals base : golden.candidates().values()) {
      var woman = signedBy(base, "Maria Lopez", "maria@example.test", "5555-1111");
      var man = signedBy(base, "Carlos Perez", "carlos@example.test", "4444-2222");

      assertThat(canonical(woman))
          .doesNotContain("Maria", "Lopez", "maria@", "5555-1111", "Carlos");
      sameTextAndScore(woman, man);
    }
  }
}
