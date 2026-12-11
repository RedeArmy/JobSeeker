package com.usac.jobseeker.job.infrastructure.adapter.out.cv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoQuery;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoUseCase;
import com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation.GetRecruiterPresentationUseCase;
import com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation.RecruiterPresentation;
import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Traduce la presentación de un reclutador de `cv` a los valores de `job`: `job` nunca nombra otro
 * tipo de `cv` fuera de este adaptador (ARCH-04). Se registra como componente porque es el único
 * lugar donde puede hacerlo.
 */
@Component
public class CvRecruiterCards implements RecruiterCardPort {

  private final GetRecruiterPresentationUseCase presentation;
  private final GetMyProfilePhotoUseCase photos;

  public CvRecruiterCards(
      GetRecruiterPresentationUseCase presentation, GetMyProfilePhotoUseCase photos) {
    this.presentation = presentation;
    this.photos = photos;
  }

  @Override
  public Optional<Card> byAccount(AccountId account) {
    return presentation.byAccount(account).map(CvRecruiterCards::card);
  }

  @Override
  public Optional<Card> byPublicId(UUID publicId) {
    return presentation.byPublicId(publicId).map(CvRecruiterCards::card);
  }

  @Override
  public Optional<Photo> photoOf(AccountId account) {
    return photos
        .read(new GetMyProfilePhotoQuery(account))
        .map(p -> new Photo(p.content(), p.mediaType()));
  }

  private static Card card(RecruiterPresentation p) {
    return new Card(
        p.publicId(),
        p.account(),
        p.fullName(),
        p.headline(),
        p.bio(),
        p.company(),
        p.specializations(),
        p.experiences().stream()
            .map(e -> new Experience(e.company(), e.title(), e.start(), e.end(), e.description()))
            .toList(),
        p.education().stream()
            .map(e -> new Education(e.institution(), e.degree(), e.level(), e.completion()))
            .toList(),
        p.hasPhoto());
  }
}
