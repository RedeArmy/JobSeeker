package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.ApplicationCvPort;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.CvDownload;
import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Cada respuesta de `cv` tiene su equivalente en `ats`. */
class CvApplicationCvTest {

  private final UUID profile = UUID.randomUUID();
  private final UUID file = UUID.randomUUID();

  @Test
  void eachAnswerOfCvIsTranslated() {
    URI url = URI.create("https://almacen.example/firmada");

    assertThat(answering(new CvDownload.Available(url)).presign(profile, file))
        .isEqualTo(new ApplicationCvPort.Signed(url));
    assertThat(answering(new CvDownload.Deleted()).presign(profile, file))
        .isInstanceOf(ApplicationCvPort.Gone.class);
    assertThat(answering(new CvDownload.NotFound()).presign(profile, file))
        .isInstanceOf(ApplicationCvPort.Missing.class);
  }

  private CvApplicationCv answering(CvDownload answer) {
    return new CvApplicationCv(
        query -> {
          assertThat(query.candidateProfileId()).isEqualTo(profile);
          assertThat(query.cvFileId()).isEqualTo(file);
          return answer;
        });
  }
}
