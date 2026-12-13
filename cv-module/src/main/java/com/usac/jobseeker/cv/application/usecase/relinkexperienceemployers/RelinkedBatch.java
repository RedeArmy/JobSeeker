package com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers;

import java.util.UUID;

/**
 * Lo que dejó una tanda.
 *
 * @param last la última fila leída, desde donde sigue la próxima; nula si no hubo filas
 * @param scanned filas leídas; menos que el límite significa que no quedan
 * @param changed filas cuyo enlace cambió
 */
public record RelinkedBatch(UUID last, int scanned, int changed) {}
