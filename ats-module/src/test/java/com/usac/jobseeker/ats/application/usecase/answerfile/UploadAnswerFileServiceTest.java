package com.usac.jobseeker.ats.application.usecase.answerfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.InMemoryAnswerFiles;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFilePolicy;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileCommand;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileService;
import com.usac.jobseeker.common.application.storage.MalwareScanPort.ScanVerdict;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

/** Subir el archivo de una respuesta (ADR-0021 §2 y §4, BR-APPQ-01). */
class UploadAnswerFileServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
  private static final byte[] PDF = "%PDF-1.7\nmi carta\n%%EOF".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

  private final AccountId me = new AccountId(UUID.randomUUID());
  private final InMemoryAnswerFiles files = new InMemoryAnswerFiles();
  private final FakeObjectStorage storage = new FakeObjectStorage();
  private final FakeScanner scanner = new FakeScanner();
  private final List<String> metrics = new ArrayList<>();
  private boolean isCandidate = true;

  private final UploadAnswerFileService upload =
      new UploadAnswerFileService(
          new com.usac.jobseeker.ats.application.support.ActorCapabilityPort() {
            @Override
            public boolean isCandidate(AccountId accountId) {
              return isCandidate;
            }

            @Override
            public boolean isRecruiter(AccountId accountId) {
              return false;
            }
          },
          new UploadAnswerFileService.Sources(
              files, storage, scanner, TransactionOperations.withoutTransaction()),
          new AnswerFilePolicy(1024, 2),
          (useCase, outcome) -> metrics.add(outcome),
          UUID::randomUUID,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private AnswerFileView send(byte[] content) {
    return upload.execute(new UploadAnswerFileCommand(me, "Carta de Juan Pérez.pdf", content));
  }

  @Test
  void aCleanFileIsStoredWithARandomKeyAndANameCleanedForDisplay() {
    AnswerFileView view = send(PDF);

    assertThat(view.name()).isEqualTo("Carta de Juan Pérez.pdf");
    assertThat(view.mediaType()).isEqualTo("application/pdf");
    assertThat(view.sizeBytes()).isEqualTo(PDF.length);
    var row = files.rows.get(view.id());
    assertThat(row.owner()).isEqualTo(me);
    assertThat(row.attached()).isFalse();
    assertThat(row.objectKey()).startsWith("answer/").doesNotContain("Pérez");
    assertThat(storage.objects).containsKey(row.objectKey());
    assertThat(scanner.scanned).isEqualTo(1);
    assertThat(metrics).containsExactly("uploaded");
  }

  // El tipo sale del contenido, no del nombre ni de lo que diga el cliente.
  @Test
  void theTypeComesFromTheContentAndTheExtensionIsOurs() {
    AnswerFileView view = upload.execute(new UploadAnswerFileCommand(me, "foto.pdf", PNG));

    assertThat(view.mediaType()).isEqualTo("image/png");
    assertThat(view.name()).isEqualTo("foto.png");
  }

  @Test
  void rejectionsStoreNothing() {
    assertThat(reason(() -> send(new byte[2048]))).isEqualTo(Reason.TOO_LARGE);
    assertThat(reason(() -> send("MZ-no-es-un-documento".getBytes(StandardCharsets.US_ASCII))))
        .isEqualTo(Reason.UNSUPPORTED_TYPE);
    scanner.verdict = new ScanVerdict.Infected("Eicar-Test-Signature");
    assertThat(reason(() -> send(PDF))).isEqualTo(Reason.MALWARE_DETECTED);

    assertThat(storage.objects).isEmpty();
    assertThat(files.rows).isEmpty();
    assertThat(metrics).containsExactly("too_large", "unsupported_type", "malware");
  }

  // ADR-0021 §7: nunca se guarda un archivo sin escanear porque el escáner no responda.
  @Test
  void whenTheScannerOrTheStoreAreDownNothingIsSavedWithoutScanning() {
    scanner.down = true;
    assertThatThrownBy(() -> send(PDF)).isInstanceOf(UpstreamUnavailableException.class);
    assertThat(storage.objects).isEmpty();

    scanner.down = false;
    storage.down = true;
    assertThatThrownBy(() -> send(PDF)).isInstanceOf(UpstreamUnavailableException.class);
    assertThat(files.rows).isEmpty();
    assertThat(metrics).containsExactly("unavailable", "unavailable");
  }

  // Subir sin postular se frena: el tope cuenta solo lo que aún no se usó.
  @Test
  void theNumberOfUploadsWaitingToBeUsedIsCapped() {
    send(PDF);
    send(PDF);

    assertThat(reason(() -> send(PDF))).isEqualTo(Reason.LIMIT_REACHED);
    assertThat(files.rows).hasSize(2);
  }

  @Test
  void onlyACandidateUploads() {
    isCandidate = false;

    assertThatThrownBy(() -> send(PDF)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(scanner.scanned).isZero();
    assertThat(metrics).containsExactly("forbidden");
  }

  // Si el alta falla tras guardar el objeto, no queda huérfano.
  @Test
  void aFailedRegistrationRemovesTheStoredObject() {
    var failing =
        new UploadAnswerFileService(
            allCandidates(),
            new UploadAnswerFileService.Sources(
                files,
                storage,
                scanner,
                new TransactionOperations() {
                  @Override
                  public <T> T execute(
                      org.springframework.transaction.support.TransactionCallback<T> action) {
                    throw new IllegalStateException("la base falló");
                  }
                }),
            new AnswerFilePolicy(1024, 2),
            (useCase, outcome) -> metrics.add(outcome),
            UUID::randomUUID,
            Clock.fixed(NOW, ZoneOffset.UTC));

    var command = new UploadAnswerFileCommand(me, "c.pdf", PDF);

    assertThatThrownBy(() -> failing.execute(command)).isInstanceOf(IllegalStateException.class);
    assertThat(storage.objects).isEmpty();
    assertThat(storage.deleted).hasSize(1);
  }

  private static com.usac.jobseeker.ats.application.support.ActorCapabilityPort allCandidates() {
    return new com.usac.jobseeker.ats.application.support.ActorCapabilityPort() {
      @Override
      public boolean isCandidate(AccountId accountId) {
        return true;
      }

      @Override
      public boolean isRecruiter(AccountId accountId) {
        return false;
      }
    };
  }

  private static Reason reason(Runnable action) {
    try {
      action.run();
    } catch (FileRejectedException e) {
      return e.reason();
    }
    throw new AssertionError("se esperaba un rechazo");
  }
}
