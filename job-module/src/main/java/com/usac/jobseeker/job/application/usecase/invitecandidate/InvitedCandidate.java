package com.usac.jobseeker.job.application.usecase.invitecandidate;

import java.util.UUID;

/**
 * La invitación vigente de la pareja.
 *
 * @param created falso si ya existía: invitar dos veces no avisa dos veces
 */
public record InvitedCandidate(UUID invitationId, boolean created) {}
