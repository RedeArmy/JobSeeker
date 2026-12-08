package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

/**
 * El resultado de una importación.
 *
 * @param applied falso si ya estaba importado exactamente lo mismo y no se escribió nada
 */
public record ImportedTaxonomy(String version, boolean applied, int concepts, int labels) {}
