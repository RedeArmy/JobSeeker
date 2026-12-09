package com.usac.jobseeker.matching.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * La sugerencia del vínculo de una pregunta (BR-APPQ-04): nada se codifica. `minSimilarity` es
 * provisional por modelo hasta calibrarlo con preguntas etiquetadas (TD-064). `timeout` es por
 * llamada; la primera sugerencia también calcula las descripciones, una llamada por cada una.
 */
@ConfigurationProperties("jobseeker.matching.question-link")
public record QuestionLinkProperties(
    @DefaultValue("3s") Duration timeout,
    @DefaultValue("3") int maxSuggestions,
    @DefaultValue("0.45") double minSimilarity,
    @DefaultValue("2") int maxConcurrent,
    @DefaultValue("30s") Duration cooldown,
    @DefaultValue(
            "Instruct: Given a job application question, retrieve the candidate profile field that"
                + " answers it Query: ")
        String instruction) {}
