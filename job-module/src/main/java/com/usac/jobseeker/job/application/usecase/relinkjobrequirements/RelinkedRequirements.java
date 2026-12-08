package com.usac.jobseeker.job.application.usecase.relinkjobrequirements;

import java.util.UUID;

/**
 * Lo que dejó una tanda.
 *
 * @param last el último requisito leído; nulo si no hubo
 * @param scanned cuántos se leyeron; menos que el límite significa que no quedan
 * @param changed cuántos cambiaron de enlace
 */
public record RelinkedRequirements(UUID last, int scanned, int changed) {}
