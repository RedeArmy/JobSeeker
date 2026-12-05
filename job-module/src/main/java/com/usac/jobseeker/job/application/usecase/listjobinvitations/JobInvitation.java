package com.usac.jobseeker.job.application.usecase.listjobinvitations;

import java.time.Instant;
import java.util.UUID;

/** Una invitación vigente tal como la ve el reclutador: el perfil opaco, nunca la cuenta. */
public record JobInvitation(UUID candidateProfileId, Instant invitedAt) {}
