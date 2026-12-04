package com.usac.jobseeker.matching.application.usecase.listmatchfeedback;

import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.MatchFeedbackStorePort;
import com.usac.jobseeker.matching.domain.model.MatchFeedback;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Marca tres desacuerdos que
 * merecen etiquetarse antes que el resto: los dos lados opinan distinto del mismo par, «no útil»
 * con un puntaje alto y «útil» con uno bajo. Los umbrales son valores iniciales, como el resto del
 * puntaje sin calibrar (TD-037).
 */
public class ListMatchFeedbackService implements ListMatchFeedbackUseCase {

  /** A partir de aquí, «no útil» contradice al puntaje. */
  static final double HIGH = 70;

  /** Hasta aquí, «útil» contradice al puntaje. */
  static final double LOW = 40;

  /** Lo más que se devuelve de una vez. */
  static final int MAX_LIMIT = 500;

  private final MatchFeedbackStorePort feedback;
  private final OperatorPolicyPort operators;

  public ListMatchFeedbackService(MatchFeedbackStorePort feedback, OperatorPolicyPort operators) {
    this.feedback = Objects.requireNonNull(feedback, "feedback");
    this.operators = Objects.requireNonNull(operators, "operators");
  }

  @Override
  @Transactional(readOnly = true)
  public List<FeedbackPair> execute(AccountId operator, int limit) {
    if (!operators.isOperator(operator)) {
      throw new NotFoundException();
    }
    List<MatchFeedback> latest = feedback.latest(Math.clamp(limit, 1, MAX_LIMIT));
    Map<String, List<MatchFeedback>> byPair =
        latest.stream().collect(Collectors.groupingBy(ListMatchFeedbackService::pairOf));
    return latest.stream()
        .map(f -> view(f, disagreement(f, byPair.get(pairOf(f)))))
        .sorted(
            Comparator.comparing((FeedbackPair p) -> p.disagreement() == null)
                .thenComparing(FeedbackPair::at, Comparator.reverseOrder()))
        .toList();
  }

  private static String pairOf(MatchFeedback f) {
    return f.profile().value() + "/" + f.job().value();
  }

  private static String disagreement(MatchFeedback f, List<MatchFeedback> samePair) {
    boolean sidesDisagree =
        samePair.stream().map(MatchFeedback::verdict).anyMatch(v -> v != f.verdict());
    if (sidesDisagree) {
      return "SIDES_DISAGREE";
    }
    if (f.verdict() == MatchFeedback.Verdict.NOT_USEFUL && f.overall() >= HIGH) {
      return "HIGH_SCORE_NOT_USEFUL";
    }
    if (f.verdict() == MatchFeedback.Verdict.USEFUL && f.overall() <= LOW) {
      return "LOW_SCORE_USEFUL";
    }
    return null;
  }

  private static FeedbackPair view(MatchFeedback f, String disagreement) {
    return new FeedbackPair(
        f.profile().value(),
        f.job().value(),
        f.role().name(),
        f.verdict().name(),
        f.reason() == null ? null : f.reason().name(),
        f.overall(),
        f.calibrated(),
        f.algorithmVersion(),
        f.at(),
        disagreement);
  }
}
