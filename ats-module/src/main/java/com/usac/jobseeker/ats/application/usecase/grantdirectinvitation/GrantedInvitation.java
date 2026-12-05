package com.usac.jobseeker.ats.application.usecase.grantdirectinvitation;

import java.util.UUID;

/**
 * La invitación vigente del sugerido.
 *
 * @param created falso si ya estaba invitado: no se le avisa dos veces
 */
public record GrantedInvitation(UUID invitationId, boolean created) {}
