package com.usac.jobseeker.cv.application.usecase.presigncvdownload;

/**
 * La URL firmada de una versión concreta del CV (ADR-0021 §3), **sin autorizar**: autoriza quien la
 * pide (`ats`, por la postulación). Interna: no hay endpoint (tdd/ats-tracker-modules.md §5).
 */
public interface PresignCvDownloadUseCase {
  CvDownload execute(PresignCvDownloadQuery query);
}
