package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.UUID;

/**
 * La experiencia que el sistema propone a quien fue contratado (ADR-0035 D13). No entra en el
 * perfil hasta que la persona la confirma o la edita.
 *
 * @param company la empresa de la vacante; nula si el reclutador es independiente
 */
public record ExperienceProposal(
    UUID id,
    AccountId account,
    UUID applicationId,
    String title,
    String company,
    String description,
    LocalDate startDate) {}
