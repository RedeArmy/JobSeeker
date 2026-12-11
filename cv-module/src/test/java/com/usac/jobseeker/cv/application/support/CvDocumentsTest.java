package com.usac.jobseeker.cv.application.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.CandidateCollections;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateLanguage;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.LanguageProficiency;
import com.usac.jobseeker.cv.domain.model.ProfessionalIdentity;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-CVGEN-02 y 04: qué entra a un CV generado y cuándo lleva contacto. */
class CvDocumentsTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
  private final AccountId account = new AccountId(UUID.randomUUID());
  private final ProfessionalProfile professional =
      ProfessionalProfile.create(
          new ProfessionalProfileId(UUID.randomUUID()),
          account,
          ProfessionalIdentity.of("Ana", "Titular", "Bio"),
          NOW);
  private final CandidateProfile candidate =
      CandidateProfile.create(
          new CandidateProfileId(UUID.randomUUID()),
          account,
          CandidateDetails.of(
              "ana@example.test", "123", "GT", null, null, true, null, null, null, null),
          NOW);
  private final CandidateCollections items =
      new CandidateCollections(
          List.of(),
          List.of(
              new CandidateLanguage("en", LanguageProficiency.B2),
              new CandidateLanguage("xx", LanguageProficiency.NATIVE)),
          List.of("GT"));

  @Test
  void contactOnlyTravelsWhenItIsAsked() {
    var without =
        CvDocuments.of(
            professional, ProfileCollections.empty(), Optional.of(candidate), items, false);
    var with =
        CvDocuments.of(
            professional, ProfileCollections.empty(), Optional.of(candidate), items, true);

    assertThat(without.contactEmail()).isNull();
    assertThat(without.contactPhone()).isNull();
    assertThat(with.contactEmail()).isEqualTo("ana@example.test");
    assertThat(with.contactPhone()).isEqualTo("123");
  }

  @Test
  void languagesUseSpanishNamesAndKeepUnknownCodes() {
    var doc =
        CvDocuments.of(
            professional, ProfileCollections.empty(), Optional.of(candidate), items, false);

    assertThat(doc.languages()).containsExactly("inglés (B2)", "xx (nativo)");
  }
}
