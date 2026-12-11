package com.usac.jobseeker.cv.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.listrecruitertemplates.ListRecruiterTemplatesService;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesCommand;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesService;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateStorePort;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateView;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.PhotoProcessorPort;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-CVGEN-01 y 03: las plantillas son del reclutador, con su logo ya re-codificado. */
class RecruiterTemplatesUseCasesTest {

  private static final byte[] PNG =
      java.util.Base64.getDecoder()
          .decode(
              "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

  private final AccountId owner = new AccountId(UUID.randomUUID());
  private final AccountId other = new AccountId(UUID.randomUUID());
  private final Set<AccountId> recruiters = new HashSet<>(Set.of(owner, other));
  private final Map<UUID, RecruiterTemplate> stored = new LinkedHashMap<>();
  private final List<String> metrics = new ArrayList<>();
  private boolean flagOn = true;
  private boolean infected;
  private int processedSize = 10;

  private final RecruiterTemplateStorePort store =
      new RecruiterTemplateStorePort() {
        @Override
        public List<RecruiterTemplate> findByOwner(AccountId who) {
          return stored.values().stream().filter(t -> t.recruiterAccountId().equals(who)).toList();
        }

        @Override
        public Optional<RecruiterTemplate> findOwned(AccountId who, UUID id) {
          return Optional.ofNullable(stored.get(id))
              .filter(t -> t.recruiterAccountId().equals(who));
        }

        @Override
        public boolean insertIfUnderLimit(RecruiterTemplate template, int limit) {
          if (findByOwner(template.recruiterAccountId()).size() >= limit) {
            return false;
          }
          stored.put(template.id(), template);
          return true;
        }

        @Override
        public boolean updateIfVersion(RecruiterTemplate template, long expectedVersion) {
          RecruiterTemplate current = stored.get(template.id());
          if (current == null || current.version() != expectedVersion) {
            return false;
          }
          stored.put(template.id(), template);
          return true;
        }

        @Override
        public boolean replaceLogo(AccountId who, UUID id, byte[] logo, String type, Instant now) {
          RecruiterTemplate current = stored.get(id);
          if (current == null || !current.recruiterAccountId().equals(who)) {
            return false;
          }
          stored.put(
              id,
              new RecruiterTemplate(
                  id,
                  who,
                  current.branding(),
                  logo,
                  type,
                  current.version() + 1,
                  current.createdAt(),
                  now));
          return true;
        }

        @Override
        public boolean delete(AccountId who, UUID id) {
          return findOwned(who, id).isPresent() && stored.remove(id) != null;
        }
      };

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId id) {
          return flagOn && FeatureFlags.CV_GENERATOR.equals(flag);
        }
      };

  private final MalwareScanPort scanner =
      content ->
          infected
              ? new MalwareScanPort.ScanVerdict.Infected("Eicar")
              : new MalwareScanPort.ScanVerdict.Clean();
  private final PhotoProcessorPort processor =
      (content, type) -> new PhotoProcessorPort.ProcessedPhoto(new byte[processedSize], type);

  private final ManageRecruiterTemplatesService manage =
      new ManageRecruiterTemplatesService(
          store,
          recruiters::contains,
          scanner,
          processor,
          flags,
          (useCase, outcome) -> metrics.add(outcome),
          new Stamp(
              Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC), UUID::randomUUID),
          org.springframework.transaction.support.TransactionOperations.withoutTransaction(),
          2_000_000);
  private final ListRecruiterTemplatesService list =
      new ListRecruiterTemplatesService(store, recruiters::contains, flags);

  private ManageRecruiterTemplatesCommand.Create create(String name) {
    return new ManageRecruiterTemplatesCommand.Create(owner, name, "Acme", "#112233", null, "Pie");
  }

  private UUID createOne() {
    return manage.execute(create("Mi agencia")).getFirst().id();
  }

  @Test
  void aRecruiterCreatesEditsAndDeletesOnlyTheirOwnTemplates() {
    UUID id = createOne();

    List<RecruiterTemplateView> edited =
        manage.execute(
            new ManageRecruiterTemplatesCommand.Update(
                owner, id, "Otro nombre", "Acme", "#445566", "#778899", null, 1));

    assertThat(edited)
        .singleElement()
        .satisfies(
            v -> {
              assertThat(v.name()).isEqualTo("Otro nombre");
              assertThat(v.version()).isEqualTo(2);
              assertThat(v.primaryColor()).isEqualTo("#445566");
            });
    assertThat(list.execute(owner)).hasSize(1);
    assertThat(list.execute(other)).isEmpty();
    assertThat(manage.execute(new ManageRecruiterTemplatesCommand.Delete(owner, id))).isEmpty();
  }

  // BR-CVGEN-01 y 03: la plantilla de otro no existe.
  @Test
  void anotherRecruitersTemplateIsNotFoundForEveryAction() {
    UUID id = createOne();

    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageRecruiterTemplatesCommand.Update(
                        other, id, "x", null, null, null, null, 1)))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> manage.execute(new ManageRecruiterTemplatesCommand.Delete(other, id)))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () -> manage.execute(new ManageRecruiterTemplatesCommand.RemoveLogo(other, id)))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () -> manage.execute(new ManageRecruiterTemplatesCommand.SetLogo(other, id, PNG)))
        .isInstanceOf(NotFoundException.class);
    assertThat(stored).hasSize(1);
  }

  @Test
  void aStaleVersionAndInvalidDataAreRejected() {
    UUID id = createOne();

    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageRecruiterTemplatesCommand.Update(
                        owner, id, "x", null, null, null, null, 9)))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> manage.execute(create(null)))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void theLimitOfTenTemplatesIsEnforced() {
    for (int i = 0; i < RecruiterTemplate.MAX_PER_RECRUITER; i++) {
      manage.execute(create("P" + i));
    }

    assertThatThrownBy(() -> manage.execute(create("Once")))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(list.execute(owner)).hasSize(10);
  }

  @Test
  void aLogoIsScannedReEncodedAndStoredOnTheRow() {
    UUID id = createOne();

    var views = manage.execute(new ManageRecruiterTemplatesCommand.SetLogo(owner, id, PNG));

    assertThat(views.getFirst().hasLogo()).isTrue();
    assertThat(stored.get(id).logoType()).isEqualTo("image/png");
    assertThat(stored.get(id).logo()).hasSize(10);
    assertThat(
            manage
                .execute(new ManageRecruiterTemplatesCommand.RemoveLogo(owner, id))
                .getFirst()
                .hasLogo())
        .isFalse();
  }

  @Test
  void aLogoThatIsNotAnImageIsTooBigInfectedOrStillTooBigAfterReducingIsRejected() {
    UUID id = createOne();
    byte[] notImage = "MZ ejecutable".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    assertThatThrownBy(
            () -> manage.execute(new ManageRecruiterTemplatesCommand.SetLogo(owner, id, notImage)))
        .isInstanceOf(FileRejectedException.class)
        .extracting(e -> ((FileRejectedException) e).reason())
        .isEqualTo(FileRejectedException.Reason.UNSUPPORTED_TYPE);
    infected = true;
    assertThatThrownBy(
            () -> manage.execute(new ManageRecruiterTemplatesCommand.SetLogo(owner, id, PNG)))
        .extracting(e -> ((FileRejectedException) e).reason())
        .isEqualTo(FileRejectedException.Reason.MALWARE_DETECTED);
    infected = false;
    processedSize = RecruiterTemplate.LOGO_MAX_BYTES + 1;
    assertThatThrownBy(
            () -> manage.execute(new ManageRecruiterTemplatesCommand.SetLogo(owner, id, PNG)))
        .extracting(e -> ((FileRejectedException) e).reason())
        .isEqualTo(FileRejectedException.Reason.TOO_LARGE);
    byte[] huge = new byte[2_000_001];
    System.arraycopy(PNG, 0, huge, 0, PNG.length);
    assertThatThrownBy(
            () -> manage.execute(new ManageRecruiterTemplatesCommand.SetLogo(owner, id, huge)))
        .extracting(e -> ((FileRejectedException) e).reason())
        .isEqualTo(FileRejectedException.Reason.TOO_LARGE);

    assertThat(stored.get(id).hasLogo()).isFalse();
  }

  @Test
  void withoutTheCapabilityOrTheFlagNothingExists() {
    AccountId nobody = new AccountId(UUID.randomUUID());
    assertThatThrownBy(() -> list.execute(nobody)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageRecruiterTemplatesCommand.Create(
                        nobody, "x", null, null, null, null)))
        .isInstanceOf(ForbiddenCapabilityException.class);

    flagOn = false;
    assertThatThrownBy(() -> list.execute(owner)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> manage.execute(create("x"))).isInstanceOf(NotFoundException.class);
    assertThat(stored).isEmpty();
    assertThat(FileType.PNG).isNotNull();
  }
}
