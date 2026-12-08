package com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations;

import java.time.Instant;
import java.util.UUID;

/**
 * Una vacante a la que el candidato fue invitado. Solo tipos simples: la consume `tracker`
 * (ARCH-04).
 */
public record MyEligibilityInvitation(
    UUID jobPostingId, String title, Instant invitedAt, boolean acceptingApplications) {}
