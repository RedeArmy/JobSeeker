package com.usac.jobseeker.ats.application.usecase.listpastcandidates;

import java.util.UUID;

/** Un candidato de un proceso anterior, con lo único que se ve de él (BR-VIS-09). */
public record PastCandidate(UUID accountId, String fullName, String headline) {}
