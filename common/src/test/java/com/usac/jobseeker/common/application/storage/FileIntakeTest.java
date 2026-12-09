package com.usac.jobseeker.common.application.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.storage.MalwareScanPort.ScanVerdict;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class FileIntakeTest {

  private static final byte[] CONTENT = {1, 2, 3};
  private static final StoredObjectKey KEY = StoredObjectKey.random(FilePurpose.CV);

  private final List<String> counted = new ArrayList<>();
  private ScanVerdict verdict = new ScanVerdict.Clean();
  private boolean scannerDown;
  private boolean storageDown;

  private final MalwareScanPort scanner =
      content -> {
        if (scannerDown) {
          throw new UpstreamUnavailableException("antivirus", null);
        }
        return verdict;
      };

  // Solo `put` y `delete` importan aquí; el resto del puerto no se toca.
  private final ObjectStoragePort storage =
      (ObjectStoragePort)
          Proxy.newProxyInstance(
              getClass().getClassLoader(),
              new Class<?>[] {ObjectStoragePort.class},
              (proxy, method, args) -> {
                if (storageDown) {
                  throw new UpstreamUnavailableException("almacén", null);
                }
                return "put".equals(method.getName()) ? KEY : null;
              });

  private final FileIntake intake =
      new FileIntake(
          storage, scanner, (useCase, outcome) -> counted.add(useCase + ":" + outcome), "uc");

  @Test
  void aCleanFileIsNotReported() {
    AtomicReference<String> seen = new AtomicReference<>();

    assertThatCode(() -> intake.scan(CONTENT, seen::set)).doesNotThrowAnyException();

    assertThat(seen).hasValue(null);
    assertThat(counted).isEmpty();
  }

  @Test
  void anInfectedFileIsRejectedAndItsSignatureReported() {
    verdict = new ScanVerdict.Infected("Eicar");
    AtomicReference<String> seen = new AtomicReference<>();

    assertThatThrownBy(() -> intake.scan(CONTENT, seen::set))
        .isInstanceOfSatisfying(
            FileRejectedException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.MALWARE_DETECTED));

    assertThat(seen).hasValue("Eicar");
    assertThat(counted).containsExactly("uc:malware");
  }

  @Test
  void withoutAVerdictNothingIsAccepted() {
    scannerDown = true;

    assertThatThrownBy(() -> intake.scan(CONTENT, signature -> {}))
        .isInstanceOf(UpstreamUnavailableException.class);

    assertThat(counted).containsExactly("uc:unavailable");
  }

  @Test
  void aStoredObjectIsReturnedAndAnUnavailableStoreIsCounted() {
    assertThat(intake.put(FilePurpose.CV, CONTENT, FileType.PDF)).isEqualTo(KEY);

    storageDown = true;
    assertThatThrownBy(() -> intake.put(FilePurpose.CV, CONTENT, FileType.PDF))
        .isInstanceOf(UpstreamUnavailableException.class);

    assertThat(counted).containsExactly("uc:unavailable");
  }

  @Test
  void aFailedCleanupIsReportedButNeverThrown() {
    storageDown = true;
    var orphans = new ArrayList<String>();

    assertThatCode(() -> intake.discard(KEY, () -> orphans.add("x"))).doesNotThrowAnyException();

    assertThat(orphans).hasSize(1);
  }

  @Test
  void aRejectionIsCountedUnderItsOutcome() {
    assertThat(intake.rejected(Reason.TOO_LARGE, "too_large").reason()).isEqualTo(Reason.TOO_LARGE);

    assertThat(counted).containsExactly("uc:too_large");
  }
}
