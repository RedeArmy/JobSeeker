package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * La función de elegibilidad de contacto (ADR-0035 §2): la unión de lo que impone el candidato y de
 * los procesos de la empresa. Quien está dentro no aparece ni se le puede escribir, y nadie puede
 * saber por cuál de las reglas.
 */
public class ContactRestrictions {

  /** Sin ninguna restricción. */
  public static final ContactRestrictions NONE =
      new ContactRestrictions(
          recruiter -> Set.of(),
          new CompanyProcessPort() {
            @Override
            public Set<AccountId> inProcessWithColleagues(AccountId recruiter) {
              return Set.of();
            }

            @Override
            public Set<AccountId> alreadyApplied(AccountId recruiter, UUID jobPostingId) {
              return Set.of();
            }

            @Override
            public Set<AccountId> processedBefore(AccountId recruiter, Set<AccountId> among) {
              return Set.of();
            }
          });

  private final ContactRestrictionPort candidates;
  private final CompanyProcessPort processes;

  public ContactRestrictions(ContactRestrictionPort candidates, CompanyProcessPort processes) {
    this.candidates = Objects.requireNonNull(candidates, "candidates");
    this.processes = Objects.requireNonNull(processes, "processes");
  }

  /** A quién no sugerirle para esa vacante. */
  public Set<AccountId> forSuggestions(AccountId recruiter, JobPostingId job) {
    Set<AccountId> restricted = new HashSet<>(forContact(recruiter));
    restricted.addAll(processes.alreadyApplied(recruiter, job.value()));
    return restricted;
  }

  /** A quién no puede escribir ni invitar. */
  public Set<AccountId> forContact(AccountId recruiter) {
    Set<AccountId> restricted = new HashSet<>(candidates.restrictedFor(recruiter));
    restricted.addAll(processes.inProcessWithColleagues(recruiter));
    return restricted;
  }

  /** A cuáles de los mostrados la empresa ya procesó, para avisarlo (ADR-0035 §5). */
  public Set<AccountId> processedBefore(AccountId recruiter, Set<AccountId> shown) {
    return shown.isEmpty() ? Set.of() : processes.processedBefore(recruiter, shown);
  }
}
