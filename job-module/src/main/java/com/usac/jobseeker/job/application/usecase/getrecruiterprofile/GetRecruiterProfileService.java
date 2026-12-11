package com.usac.jobseeker.job.application.usecase.getrecruiterprofile;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import com.usac.jobseeker.job.application.support.RecruiterProfileView;
import com.usac.jobseeker.job.application.support.RecruiterStandingPort;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingQuery;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingUseCase;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-ACCT-08: el perfil de un
 * reclutador es público, de solo lectura y solo mientras tenga una vacante publicada, para que no
 * sea un directorio navegable de personas. La tarjeta de una vacante pasa por la lectura normal de
 * la vacante, así que hereda su visibilidad (propiedad, elegibilidad que oculta).
 */
public class GetRecruiterProfileService implements GetRecruiterProfileUseCase {

  private final GetJobPostingUseCase postings;
  private final JobPostingStorePort store;
  private final RecruiterCardPort cards;
  private final RecruiterStandingPort standings;
  private final FeatureFlagsPort flags;

  public GetRecruiterProfileService(
      GetJobPostingUseCase postings,
      JobPostingStorePort store,
      RecruiterCardPort cards,
      RecruiterStandingPort standings,
      FeatureFlagsPort flags) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.store = Objects.requireNonNull(store, "store");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.standings = Objects.requireNonNull(standings, "standings");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterProfileView ofPosting(AccountId viewer, JobPostingId posting) {
    requireEnabled(viewer);
    var view = postings.execute(new GetJobPostingQuery(viewer, posting));
    if (view.posting().status() != JobStatus.PUBLISHED) {
      throw new NotFoundException();
    }
    return cards
        .byAccount(view.posting().recruiterAccountId())
        .map(card -> present(card))
        .orElseThrow(NotFoundException::new);
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterProfileView byPublicId(AccountId viewer, UUID publicId) {
    return present(visible(viewer, publicId));
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterCardPort.Photo photo(AccountId viewer, UUID publicId) {
    return cards.photoOf(visible(viewer, publicId).account()).orElseThrow(NotFoundException::new);
  }

  private RecruiterCardPort.Card visible(AccountId viewer, UUID publicId) {
    requireEnabled(viewer);
    RecruiterCardPort.Card card = cards.byPublicId(publicId).orElseThrow(NotFoundException::new);
    if (!store.hasPublished(card.account())) {
      throw new NotFoundException();
    }
    return card;
  }

  private void requireEnabled(AccountId viewer) {
    if (!flags.isEnabledFor(FeatureFlags.RECRUITER_PUBLIC_PROFILE, viewer)) {
      throw new NotFoundException();
    }
  }

  private RecruiterProfileView present(RecruiterCardPort.Card card) {
    return RecruiterProfileView.of(
        card, standings.standingOf(card.account()) == RecruiterVerification.VERIFIED);
  }
}
