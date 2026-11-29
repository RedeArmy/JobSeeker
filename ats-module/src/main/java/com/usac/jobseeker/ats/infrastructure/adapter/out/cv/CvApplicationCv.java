package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import com.usac.jobseeker.ats.application.support.ApplicationCvPort;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.CvDownload;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.PresignCvDownloadQuery;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.PresignCvDownloadUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Pide a `cv` la firma de la versión con que se postuló, con su caso de uso público (ARCH-04). */
@Component
public class CvApplicationCv implements ApplicationCvPort {

  private final PresignCvDownloadUseCase signer;

  public CvApplicationCv(PresignCvDownloadUseCase signer) {
    this.signer = signer;
  }

  @Override
  public Download presign(UUID candidateProfileId, UUID cvFileId) {
    return switch (signer.execute(new PresignCvDownloadQuery(candidateProfileId, cvFileId))) {
      case CvDownload.Available(var url) -> new Signed(url);
      case CvDownload.Deleted() -> new Gone();
      case CvDownload.NotFound() -> new Missing();
    };
  }
}
