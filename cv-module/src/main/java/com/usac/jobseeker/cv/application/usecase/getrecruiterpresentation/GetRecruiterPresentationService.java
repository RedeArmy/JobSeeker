package com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfileCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoQuery;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoUseCase;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileStorePort;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import com.usac.jobseeker.cv.domain.model.RecruiterDetails;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo toma de las
 * colecciones la experiencia y la formación: certificaciones y proyectos nunca salen aquí.
 */
public class GetRecruiterPresentationService implements GetRecruiterPresentationUseCase {

  private final ProfessionalProfileReadPort profiles;
  private final ProfessionalProfileByPublicIdPort publicIds;
  private final ProfileCollectionsReadPort collections;
  private final RecruiterProfileStorePort recruiters;
  private final RecruiterCapabilityPort capabilities;
  private final GetMyProfilePhotoUseCase photos;

  public GetRecruiterPresentationService(
      ProfessionalProfileReadPort profiles,
      ProfessionalProfileByPublicIdPort publicIds,
      ProfileCollectionsReadPort collections,
      RecruiterProfileStorePort recruiters,
      RecruiterCapabilityPort capabilities,
      GetMyProfilePhotoUseCase photos) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.publicIds = Objects.requireNonNull(publicIds, "publicIds");
    this.collections = Objects.requireNonNull(collections, "collections");
    this.recruiters = Objects.requireNonNull(recruiters, "recruiters");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.photos = Objects.requireNonNull(photos, "photos");
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<RecruiterPresentation> byAccount(AccountId account) {
    return profiles.findByAccountId(account).flatMap(this::present);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<RecruiterPresentation> byPublicId(UUID publicId) {
    return publicIds.findById(new ProfessionalProfileId(publicId)).flatMap(this::present);
  }

  private Optional<RecruiterPresentation> present(ProfessionalProfile profile) {
    AccountId account = profile.accountId();
    if (!capabilities.isRecruiter(account)) {
      return Optional.empty();
    }
    RecruiterDetails details =
        recruiters.findByAccount(account).map(r -> r.details()).orElse(RecruiterDetails.EMPTY);
    ProfileCollections items = collections.findByProfileId(profile.id());
    return Optional.of(
        new RecruiterPresentation(
            profile.id().value(),
            account,
            profile.identity().fullName(),
            profile.identity().headline(),
            profile.identity().bio(),
            details.company(),
            details.specializations(),
            items.experiences().stream()
                .map(
                    e ->
                        new RecruiterPresentation.Position(
                            e.company(), e.title(), e.startDate(), e.endDate(), e.description()))
                .toList(),
            items.education().stream()
                .map(
                    e ->
                        new RecruiterPresentation.Study(
                            e.institution(), e.degree(), e.level().name(), e.completionDate()))
                .toList(),
            photos.describe(new GetMyProfilePhotoQuery(account)).isPresent()));
  }
}
