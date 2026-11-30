package com.usac.jobseeker.ats.application.usecase.listmyinvitations;

import java.time.Instant;
import java.util.UUID;

/** Una invitación pendiente, como la ve el candidato. */
public record Invitation(UUID invitationId, UUID jobPostingId, Instant createdAt) {}
