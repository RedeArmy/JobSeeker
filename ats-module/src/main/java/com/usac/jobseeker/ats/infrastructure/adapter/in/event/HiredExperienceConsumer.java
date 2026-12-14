package com.usac.jobseeker.ats.infrastructure.adapter.in.event;

import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.auth.application.usecase.getcompanyname.GetCompanyNameUseCase;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.cv.application.usecase.proposeexperience.ProposeExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.proposeexperience.ProposeExperienceUseCase;
import com.usac.jobseeker.job.application.usecase.getpostingemployer.GetPostingEmployerUseCase;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Al contratar, propone la experiencia en el perfil del candidato (ADR-0035 D13); si la
 * contratación se deshace, retira la propuesta sin contestar. Mira el estado **actual** de la
 * postulación y no el del evento: reentregas y desorden no cambian el resultado.
 */
@Component
public class HiredExperienceConsumer implements OutboxEventConsumer {

  private static final Pattern APPLICATION =
      Pattern.compile("\"applicationId\"\\s*:\\s*\"([0-9a-fA-F-]{36})\"");

  private final ApplicationStorePort applications;
  private final GetPostingEmployerUseCase postings;
  private final GetCompanyNameUseCase companies;
  private final ProposeExperienceUseCase proposals;

  public HiredExperienceConsumer(
      ApplicationStorePort applications,
      GetPostingEmployerUseCase postings,
      GetCompanyNameUseCase companies,
      ProposeExperienceUseCase proposals) {
    this.applications = applications;
    this.postings = postings;
    this.companies = companies;
    this.proposals = proposals;
  }

  @Override
  public String name() {
    return "ats-hired-experience";
  }

  @Override
  public boolean handles(String eventType) {
    return ApplicationEvents.STATUS_CHANGED.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    Matcher id = APPLICATION.matcher(event.payload());
    if (!id.find()) {
      return;
    }
    applications
        .findById(new ApplicationId(UUID.fromString(id.group(1))))
        .ifPresent(this::reconcile);
  }

  private void reconcile(Application application) {
    UUID id = application.id().value();
    if (application.status() != ApplicationStatus.HIRED) {
      proposals.withdraw(id);
      return;
    }
    postings
        .execute(application.jobPostingId())
        .ifPresent(
            posting ->
                proposals.propose(
                    new ProposeExperienceCommand(
                        application.candidateAccountId(),
                        id,
                        posting.title(),
                        Optional.ofNullable(posting.companyId())
                            .flatMap(companies::execute)
                            .orElse(null),
                        LocalDate.ofInstant(application.updatedAt(), ZoneOffset.UTC))));
  }
}
