package com.usac.jobseeker.auth.application.usecase.getsuccessionplan;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/**
 * Con qué empresa y a quién pasar lo de una cuenta (BR-JOB-24).
 *
 * @param companyId la empresa de la pertenencia activa; vacía si no tiene
 * @param backup el respaldo aceptado que hoy puede recibir; vacío si no hay
 */
public record SuccessionPlan(Optional<UUID> companyId, Optional<AccountId> backup) {}
