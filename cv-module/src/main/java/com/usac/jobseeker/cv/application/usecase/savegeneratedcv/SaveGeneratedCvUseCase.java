package com.usac.jobseeker.cv.application.usecase.savegeneratedcv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getmycv.CvFileView;

/** Genera el CV propio y lo guarda como una versión más del CV (BR-CVGEN-05). */
public interface SaveGeneratedCvUseCase {

  /**
   * Con las mismas reglas que un archivo subido: escaneo, tope de versiones y no duplicar la
   * vigente (si el CV generado es idéntico a la versión vigente, esa es la que se devuelve).
   *
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la función está apagada o
   *     falta algún perfil
   * @throws com.usac.jobseeker.common.domain.error.FileRejectedException si se alcanzó el tope o el
   *     PDF excede el tamaño
   */
  CvFileView execute(AccountId account);
}
