package com.usac.jobseeker.ats.application.usecase.listfollowups;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.application.support.AnswerFileViews;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FollowUpItem;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Ve las solicitudes el
 * candidato de la postulación o quien gestiona su vacante (BR-VIS-03); para los demás no existe.
 */
public class ListFollowUpsService implements ListFollowUpsUseCase {

  private static final String USE_CASE = "list_follow_ups";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort applications;
  private final FollowUpStorePort store;
  private final AnswerFileStorePort files;
  private final UseCaseMetricsPort metrics;

  public ListFollowUpsService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort applications,
      FollowUpStorePort store,
      AnswerFileStorePort files,
      UseCaseMetricsPort metrics) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.store = Objects.requireNonNull(store, "store");
    this.files = Objects.requireNonNull(files, "files");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public List<FollowUpView> execute(ListFollowUpsQuery query) {
    Application application =
        applications
            .findById(new ApplicationId(query.applicationId()))
            .filter(a -> mayRead(query.actor(), a))
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    metrics.count(USE_CASE, "found");
    List<FollowUpRequest> requests = store.findByApplication(application.id());
    var shown =
        AnswerFileViews.lookup(
            files,
            requests.stream()
                .flatMap(r -> r.items().stream())
                .filter(i -> i.type() == QuestionType.FILE_UPLOAD)
                .map(FollowUpItem::answer)
                .toList());
    return requests.stream().map(r -> view(r, shown)).toList();
  }

  private boolean mayRead(AccountId actor, Application application) {
    if (application.candidateAccountId().equals(actor)) {
      return true;
    }
    return capabilities.isRecruiter(actor)
        && jobs.jobStatus(actor, application.jobPostingId()).isPresent();
  }

  private static FollowUpView view(FollowUpRequest request, Map<UUID, AnswerFileView> shown) {
    List<FollowUpItem> items = request.items();
    return new FollowUpView(
        request.id(),
        request.status().name(),
        request.createdAt(),
        request.respondedAt(),
        IntStream.range(0, items.size())
            .mapToObj(
                i -> {
                  FollowUpItem item = items.get(i);
                  return new FollowUpView.Item(
                      i,
                      item.prompt(),
                      item.type().name(),
                      item.required(),
                      item.options(),
                      item.answer(),
                      item.type() == QuestionType.FILE_UPLOAD
                          ? AnswerFileViews.of(shown, item.answer())
                          : null);
                })
            .toList());
  }
}
