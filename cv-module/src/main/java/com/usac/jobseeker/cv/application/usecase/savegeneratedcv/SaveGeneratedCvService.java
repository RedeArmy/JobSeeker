package com.usac.jobseeker.cv.application.usecase.savegeneratedcv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GenerateMyCvUseCase;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;
import com.usac.jobseeker.cv.application.usecase.getmycv.CvFileView;
import com.usac.jobseeker.cv.application.usecase.uploadcv.UploadCvCommand;
import com.usac.jobseeker.cv.application.usecase.uploadcv.UploadCvUseCase;
import java.util.Objects;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Sin transacción propia:
 * `uploadcv` decide la suya y no retiene una conexión mientras escanea (TD-044). El PDF generado es
 * determinista, así que regenerar un CV que no cambió devuelve la versión vigente en vez de crear
 * otra.
 */
public class SaveGeneratedCvService implements SaveGeneratedCvUseCase {

  private final GenerateMyCvUseCase generate;
  private final UploadCvUseCase upload;

  public SaveGeneratedCvService(GenerateMyCvUseCase generate, UploadCvUseCase upload) {
    this.generate = Objects.requireNonNull(generate, "generate");
    this.upload = Objects.requireNonNull(upload, "upload");
  }

  @Override
  public CvFileView execute(AccountId account) {
    GeneratedCv cv = generate.execute(account);
    return upload.execute(new UploadCvCommand(account, cv.fileName(), cv.content()));
  }
}
