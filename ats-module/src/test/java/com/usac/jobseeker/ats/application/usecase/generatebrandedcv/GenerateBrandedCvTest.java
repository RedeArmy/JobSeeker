package com.usac.jobseeker.ats.application.usecase.generatebrandedcv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates.ListBrandedCvTemplatesService;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-CVGEN-04: el CV de marca solo de un postulante de una vacante que el reclutador gestiona. */
class GenerateBrandedCvTest {

  private static final Instant APPLIED = Instant.parse("2026-11-27T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final UUID template = UUID.randomUUID();
  private final InMemoryApplications store = new InMemoryApplications();
  private final List<AuditEntry> audits = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final List<String> requested = new ArrayList<>();
  private boolean isRecruiter = true;
  private boolean templateMissing;

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId accountId) {
          return false;
        }

        @Override
        public boolean isRecruiter(AccountId accountId) {
          return isRecruiter;
        }
      };

  private final BrandedCvPort cvs =
      new BrandedCvPort() {
        @Override
        public Rendered render(AccountId who, UUID templateId, AccountId person, boolean contact) {
          if (templateMissing) {
            throw new NotFoundException();
          }
          requested.add(templateId + ":" + person.value() + ":" + contact);
          return new Rendered(new byte[] {'%', 'P', 'D', 'F'}, "CV Luis.pdf");
        }

        @Override
        public List<Template> templatesOf(AccountId who) {
          return List.of(new Template(template, "Mi agencia"));
        }
      };

  private final GenerateBrandedCvService service =
      new GenerateBrandedCvService(
          capabilities,
          (owner, jobId) ->
              owner.equals(recruiter) && jobId.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          store,
          cvs,
          (useCase, outcome) -> metrics.add(outcome),
          audits::add);
  private final ListBrandedCvTemplatesService list =
      new ListBrandedCvTemplatesService(
          capabilities,
          (owner, jobId) ->
              owner.equals(recruiter) && jobId.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          store,
          cvs);

  private Application applicationOf(AccountId person, UUID jobId) {
    return store.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            person,
            jobId,
            UUID.randomUUID(),
            UUID.randomUUID(),
            APPLIED));
  }

  @Test
  void anApplicantsCvIsGeneratedWithoutContactByDefaultAndTheExportIsAudited() {
    Application application = applicationOf(candidate, job);

    var cv =
        service.execute(
            new GenerateBrandedCvQuery(recruiter, application.id().value(), template, false));

    assertThat(cv.fileName()).isEqualTo("CV Luis.pdf");
    assertThat(requested).containsExactly(template + ":" + candidate.value() + ":false");
    assertThat(audits)
        .singleElement()
        .satisfies(
            entry -> {
              assertThat(entry.action()).isEqualTo("BRANDED_CV_EXPORTED");
              assertThat(entry.details()).containsEntry("contact", "false");
              assertThat(entry.details().toString()).doesNotContain("Luis");
            });
    assertThat(metrics).containsExactly("without_contact");
  }

  @Test
  void includingContactIsRecordedAsADecisionOfThatExport() {
    Application application = applicationOf(candidate, job);

    service.execute(
        new GenerateBrandedCvQuery(recruiter, application.id().value(), template, true));

    assertThat(audits.getFirst().details()).containsEntry("contact", "true");
    assertThat(metrics).containsExactly("with_contact");
  }

  // BR-VIS: una postulación de una vacante que no gestiono no existe, ni la propia (BR-ACCT-05).
  @Test
  void anApplicationOfAnotherRecruitersJobOrTheirOwnIsNotFound() {
    Application foreign = applicationOf(candidate, UUID.randomUUID());
    Application mine = applicationOf(recruiter, job);

    for (Application application : List.of(foreign, mine)) {
      assertThatThrownBy(
              () ->
                  service.execute(
                      new GenerateBrandedCvQuery(
                          recruiter, application.id().value(), template, false)))
          .isInstanceOf(NotFoundException.class);
    }
    assertThatThrownBy(
            () ->
                service.execute(
                    new GenerateBrandedCvQuery(recruiter, UUID.randomUUID(), template, false)))
        .isInstanceOf(NotFoundException.class);
    assertThat(requested).isEmpty();
    assertThat(audits).isEmpty();
  }

  @Test
  void aTemplateThatIsNotTheirsIsNotFoundAndLeavesNoAudit() {
    Application application = applicationOf(candidate, job);
    templateMissing = true;

    assertThatThrownBy(
            () ->
                service.execute(
                    new GenerateBrandedCvQuery(
                        recruiter, application.id().value(), template, false)))
        .isInstanceOf(NotFoundException.class);

    assertThat(audits).isEmpty();
    assertThat(metrics).containsExactly("template_not_found");
  }

  @Test
  void withoutTheRecruiterCapabilityItIsForbidden() {
    Application application = applicationOf(candidate, job);
    isRecruiter = false;

    assertThatThrownBy(
            () ->
                service.execute(
                    new GenerateBrandedCvQuery(
                        recruiter, application.id().value(), template, false)))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> list.execute(recruiter, application.id().value()))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void theTemplateListFollowsTheSameAccessRule() {
    Application mine = applicationOf(candidate, job);
    Application foreign = applicationOf(candidate, UUID.randomUUID());

    assertThat(list.execute(recruiter, mine.id().value()))
        .extracting(BrandedCvPort.Template::name)
        .containsExactly("Mi agencia");
    assertThatThrownBy(() -> list.execute(recruiter, foreign.id().value()))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aRenderedCvNeverPrintsItsContent() {
    var rendered = new BrandedCvPort.Rendered(new byte[] {1, 2}, "x.pdf");

    assertThat(rendered.toString()).doesNotContain("1, 2", "x.pdf");
    assertThat(rendered).isEqualTo(new BrandedCvPort.Rendered(new byte[] {1, 2}, "x.pdf"));
    assertThat(rendered.content()).isNotSameAs(rendered.content());
    assertThat(rendered).hasSameHashCodeAs(new BrandedCvPort.Rendered(new byte[] {1, 2}, "x.pdf"));
  }
}
