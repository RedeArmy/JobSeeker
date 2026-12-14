package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesUseCase;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import org.springframework.stereotype.Component;

/**
 * Lo que las pantallas del pipeline leen además de las postulaciones; agrupado para que el
 * controlador no pase de siete parámetros.
 */
@Component
public record PipelineBoardExtras(ListSubstagesUseCase substages, FeatureFlagsPort flags) {}
