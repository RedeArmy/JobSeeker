package com.usac.jobseeker.ats.application.usecase.answerfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.usecase.InMemoryAnswerFiles;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileQuery;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileService;
import com.usac.jobseeker.ats.application.usecase.eraseanswerfiles.EraseAnswerFilesService;
import com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles.AnswerFileReconciliationPolicy;
import com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles.ReconcileOrphanAnswerFilesService;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.storage.FileDeletionRequested;
import com.usac.jobseeker.common.domain.error.GoneException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

/** Descargar, borrar al anonimizar y reconciliar los archivos de respuesta (ADR-0021 §3 y §6). */
class AnswerFileLifecycleTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId stranger = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemoryApplications applications = new InMemoryApplications();
  private final InMemoryAnswerFiles files = new InMemoryAnswerFiles();
  private final FakeObjectStorage storage = new FakeObjectStorage();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();

  private final DownloadAnswerFileService download =
      new DownloadAnswerFileService(
          new ActorCapabilityPort() {
            @Override
            public boolean isCandidate(AccountId accountId) {
              return true;
            }

            @Override
            public boolean isRecruiter(AccountId accountId) {
              return true;
            }
          },
          (who, posting) ->
              who.equals(recruiter) && posting.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          applications,
          files,
          storage,
          (useCase, outcome) -> metrics.add(outcome),
          audit::add);

  private Application applied() {
    return applications.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            candidate,
            job,
            UUID.randomUUID(),
            UUID.randomUUID(),
            NOW));
  }

  private AnswerFile file(AccountId owner, ApplicationId application, Instant at) {
    return files.put(
        new AnswerFile(
            UUID.randomUUID(),
            owner,
            storedKey(),
            "carta.pdf",
            FileType.PDF,
            512,
            "c".repeat(64),
            at,
            application,
            false));
  }

  private String storedKey() {
    String key = "answer/" + UUID.randomUUID();
    storage.objects.put(key, NOW.minus(Duration.ofDays(3)));
    return key;
  }

  // ---- descargar ----

  @Test
  void theCandidateAndTheOwnerOfTheJobGetASignedUrlAndOnlyTheRecruiterIsAudited() {
    Application application = applied();
    AnswerFile letter = file(candidate, application.id(), NOW);

    var mine =
        download.execute(
            new DownloadAnswerFileQuery(candidate, application.id().value(), letter.id()));
    assertThat(mine.toString()).contains(letter.objectKey());
    assertThat(audit).isEmpty();

    download.execute(new DownloadAnswerFileQuery(recruiter, application.id().value(), letter.id()));
    assertThat(audit)
        .singleElement()
        .satisfies(e -> assertThat(e.action()).isEqualTo("APPLICANT_FILE_ACCESSED"));
    assertThat(storage.presigned).isEqualTo(2);
  }

  // Para cualquier otro la postulación, o el archivo, no existe.
  @Test
  void anyoneElseOrAFileOfAnotherApplicationDoesNotExist() {
    Application application = applied();
    Application other = applied();
    AnswerFile letter = file(candidate, application.id(), NOW);
    AnswerFile unrelated = file(candidate, other.id(), NOW);

    for (var query :
        List.of(
            new DownloadAnswerFileQuery(stranger, application.id().value(), letter.id()),
            new DownloadAnswerFileQuery(candidate, application.id().value(), unrelated.id()),
            new DownloadAnswerFileQuery(candidate, application.id().value(), UUID.randomUUID()),
            new DownloadAnswerFileQuery(candidate, UUID.randomUUID(), letter.id()))) {
      assertThatThrownBy(() -> download.execute(query)).isInstanceOf(NotFoundException.class);
    }
    assertThat(storage.presigned).isZero();
  }

  // BR-ACCT-05: quien es el candidato de la postulación nunca la ve como reclutador.
  @Test
  void aRecruiterWhoOwnsTheJobButIsTheCandidateIsTreatedAsTheCandidate() {
    Application own =
        applications.put(
            Application.submit(
                new ApplicationId(UUID.randomUUID()),
                UUID.randomUUID(),
                recruiter,
                job,
                UUID.randomUUID(),
                UUID.randomUUID(),
                NOW));
    AnswerFile letter = file(recruiter, own.id(), NOW);

    download.execute(new DownloadAnswerFileQuery(recruiter, own.id().value(), letter.id()));

    assertThat(audit).isEmpty();
  }

  @Test
  void anErasedFileIsGone() {
    Application application = applied();
    AnswerFile letter = file(candidate, application.id(), NOW);
    files.eraseOf(candidate);

    var query = new DownloadAnswerFileQuery(recruiter, application.id().value(), letter.id());

    assertThatThrownBy(() -> download.execute(query)).isInstanceOf(GoneException.class);
  }

  // ---- borrar al anonimizar ----

  @Test
  void erasingMarksEveryFileOfTheAccountAndAsksForTheirDeletionInTheSameTransaction() {
    Application application = applied();
    AnswerFile used = file(candidate, application.id(), NOW);
    AnswerFile waiting = file(candidate, null, NOW);
    AnswerFile someoneElses = file(stranger, null, NOW);
    var erase =
        new EraseAnswerFilesService(files, events::add, (u, o) -> metrics.add(o), UUID::randomUUID);

    erase.execute(candidate);

    assertThat(files.rows.get(used.id()).erased()).isTrue();
    assertThat(files.rows.get(used.id()).displayName()).isEqualTo("archivo");
    assertThat(files.rows.get(waiting.id()).erased()).isTrue();
    assertThat(files.rows.get(someoneElses.id()).erased()).isFalse();
    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo(FileDeletionRequested.EVENT_TYPE);
              assertThat(e.payload()).contains(used.objectKey(), waiting.objectKey());
              assertThat(e.payload()).doesNotContain(someoneElses.objectKey());
            });
    // Idempotente: una segunda entrega no pide nada más.
    erase.execute(candidate);
    assertThat(events).hasSize(1);
  }

  // ---- reconciliar ----

  private ReconcileOrphanAnswerFilesService reconcile(int deleteLimit) {
    return new ReconcileOrphanAnswerFilesService(
        storage,
        files,
        TransactionOperations.withoutTransaction(),
        new AnswerFileReconciliationPolicy(Duration.ofHours(24), 2, 10, deleteLimit, 10),
        (u, o) -> metrics.add(o),
        Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void anAbandonedUploadAndAnObjectWithoutARowAreRemovedButNothingYoungOrInUse() {
    Application application = applied();
    AnswerFile inUse = file(candidate, application.id(), NOW.minus(Duration.ofDays(3)));
    AnswerFile abandoned = file(candidate, null, NOW.minus(Duration.ofDays(2)));
    AnswerFile fresh = file(candidate, null, NOW.minus(Duration.ofHours(1)));
    String orphan = storedKey();
    String young = "answer/" + UUID.randomUUID();
    storage.objects.put(young, NOW.minus(Duration.ofHours(1)));
    String foreign = "otra-cosa/" + UUID.randomUUID();
    storage.objects.put(foreign, NOW.minus(Duration.ofDays(9)));

    var result = reconcile(10).execute();

    assertThat(result.expired()).isEqualTo(1);
    assertThat(result.orphans()).isEqualTo(1);
    assertThat(result.halted()).isFalse();
    assertThat(files.rows).containsKeys(inUse.id(), fresh.id()).doesNotContainKey(abandoned.id());
    assertThat(storage.objects)
        .containsKeys(inUse.objectKey(), fresh.objectKey(), young, foreign)
        .doesNotContainKeys(abandoned.objectKey(), orphan);
  }

  // Demasiados huérfanos de golpe es una anomalía: no se borra nada del almacén.
  @Test
  void tooManyOrphansAtOnceHaltsWithoutDeletingFromTheStore() {
    String a = storedKey();
    String b = storedKey();

    var result = reconcile(1).execute();

    assertThat(result.halted()).isTrue();
    assertThat(storage.objects).containsKeys(a, b);
    assertThat(metrics).contains("halted");
  }

  // Un fallo del almacén al recorrer se propaga y el recorrido continúa donde quedó.
  @Test
  void anUnavailableStoreFailsTheScanAndALargeStoreIsScannedInPages() {
    storage.down = true;
    var service = reconcile(10);
    assertThatThrownBy(service::execute)
        .isInstanceOf(com.usac.jobseeker.common.domain.error.UpstreamUnavailableException.class);
    assertThat(metrics).contains("unavailable");

    storage.down = false;
    for (int i = 0; i < 5; i++) {
      storage.objects.put("answer/" + UUID.randomUUID(), NOW);
    }
    storage.objects.put("answer/clave-que-no-creamos", NOW.minus(Duration.ofDays(5)));
    var small =
        new ReconcileOrphanAnswerFilesService(
            storage,
            files,
            TransactionOperations.withoutTransaction(),
            new AnswerFileReconciliationPolicy(Duration.ofHours(24), 2, 3, 10, 10),
            (u, o) -> metrics.add(o),
            Clock.fixed(NOW, ZoneOffset.UTC));

    var first = small.execute();
    var second = small.execute();

    assertThat(first.scanned()).isPositive();
    assertThat(second.scanned()).isPositive();
    assertThat(first.halted()).isFalse();
  }
}
