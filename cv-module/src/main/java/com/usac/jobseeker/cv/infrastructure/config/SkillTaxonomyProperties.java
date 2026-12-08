package com.usac.jobseeker.cv.infrastructure.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * La taxonomía de habilidades (ADR-0019, `tdd/cv-module.md` §10.9).
 *
 * @param languages los idiomas de ESCO que se importan: el contenido es mayormente en español con
 *     términos técnicos en inglés (hallazgo F5)
 * @param relinkBatchSize filas por transacción al re-enlazar tras una importación
 */
@ConfigurationProperties("jobseeker.cv.taxonomy")
record SkillTaxonomyProperties(
    @DefaultValue({"es", "en"}) List<String> languages, @DefaultValue("500") int relinkBatchSize) {}
