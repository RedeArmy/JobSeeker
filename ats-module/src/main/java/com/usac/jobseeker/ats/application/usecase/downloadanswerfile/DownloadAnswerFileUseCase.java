package com.usac.jobseeker.ats.application.usecase.downloadanswerfile;

import java.net.URI;

/** Entrega la URL firmada de un archivo de respuesta, tras autorizar (ADR-0021 §3). */
public interface DownloadAnswerFileUseCase {

  /**
   * @return una URL de vida corta: un secreto al portador que nunca se registra
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException para quien no es el candidato
   *     ni el dueño de la vacante, o si el archivo no es de esa postulación
   * @throws com.usac.jobseeker.common.domain.error.GoneException si el titular fue anonimizado
   */
  URI execute(DownloadAnswerFileQuery query);
}
