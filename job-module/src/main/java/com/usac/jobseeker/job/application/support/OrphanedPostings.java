package com.usac.jobseeker.job.application.support;

import java.util.List;
import java.util.Objects;

/**
 * Qué vacantes de empresa se quedaron sin nadie que las atienda (BR-JOB-27): su reclutador dejó la
 * empresa o su cuenta se anonimizó. Una eliminación en gracia no cuenta, porque aún puede cancelar.
 */
public class OrphanedPostings {

  // Un piloto cabe de sobra; si no, se pagina.
  private static final int SCAN_LIMIT = 1_000;

  private final PostingTransferPort postings;
  private final SuccessionPort succession;

  public OrphanedPostings(PostingTransferPort postings, SuccessionPort succession) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.succession = Objects.requireNonNull(succession, "succession");
  }

  public List<PostingTransferPort.CompanyPosting> find() {
    return postings.findCompanyProcesses(SCAN_LIMIT).stream().filter(this::isOrphaned).toList();
  }

  public boolean isOrphaned(PostingTransferPort.CompanyPosting process) {
    var owner = process.posting().recruiterAccountId();
    return switch (succession.standing(owner)) {
      case GONE -> true;
      case PENDING_DELETION -> false;
      case ACTIVE ->
          succession.plan(owner).companyId().filter(process.companyId()::equals).isEmpty();
    };
  }
}
