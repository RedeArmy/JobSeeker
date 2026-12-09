package com.usac.jobseeker.ats.application.usecase;

import com.usac.jobseeker.ats.application.support.ApplicationAnswersStorePort;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Las respuestas del formulario en memoria, con la cuenta de cada postulación para vaciarlas. */
public final class InMemoryApplicationAnswers implements ApplicationAnswersStorePort {

  public final Map<ApplicationId, List<ApplicationAnswer>> byApplication = new HashMap<>();
  public final Map<ApplicationId, AccountId> candidates = new HashMap<>();

  @Override
  public void insertAll(ApplicationId application, List<ApplicationAnswer> answers) {
    byApplication.put(application, new ArrayList<>(answers));
  }

  @Override
  public List<ApplicationAnswer> findByApplication(ApplicationId application) {
    return List.copyOf(byApplication.getOrDefault(application, List.of()));
  }

  @Override
  public int eraseAnswersOf(AccountId candidate) {
    int erased = 0;
    for (var entry : byApplication.entrySet()) {
      if (!candidate.equals(candidates.get(entry.getKey()))) {
        continue;
      }
      List<ApplicationAnswer> emptied = new ArrayList<>();
      for (ApplicationAnswer a : entry.getValue()) {
        if (!a.value().isEmpty()) {
          erased++;
        }
        emptied.add(new ApplicationAnswer(a.question(), List.of(), a.source(), a.answeredAt()));
      }
      entry.setValue(emptied);
    }
    return erased;
  }
}
