package com.usac.jobseeker.ats.application.usecase.managesavedcandidates;

import java.time.Instant;
import java.util.UUID;

/** Un guardado como se le muestra al reclutador: nombre y titular, sin contacto. */
public record SavedCandidate(UUID id, String fullName, String headline, Instant savedAt) {}
