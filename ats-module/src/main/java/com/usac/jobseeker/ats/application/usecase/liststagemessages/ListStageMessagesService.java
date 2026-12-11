package com.usac.jobseeker.ats.application.usecase.liststagemessages;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.StageMessageStorePort;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.Map;
import java.util.Objects;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Una vacante ajena es `404`.
 */
public class ListStageMessagesService implements ListStageMessagesUseCase {

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final StageMessageStorePort messages;

  public ListStageMessagesService(
      ActorCapabilityPort capabilities, OwnedJobPort jobs, StageMessageStorePort messages) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.messages = Objects.requireNonNull(messages, "messages");
  }

  @Override
  public Map<PipelineStage, String> execute(ListStageMessagesQuery query) {
    if (!capabilities.isRecruiter(query.recruiter())) {
      throw new ForbiddenCapabilityException();
    }
    if (jobs.jobStatus(query.recruiter(), query.jobPostingId()).isEmpty()) {
      throw new NotFoundException();
    }
    return messages.findByJob(query.jobPostingId());
  }
}
