package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.usecase.InMemoryAnswerFiles;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileQuery;
import com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers.ListMyApplicationAnswersService;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.AnswerSource;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.ats.infrastructure.adapter.in.scheduled.OrphanAnswerFilesJob;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

/** Los adaptadores de entrada de los archivos de respuesta: solo traducen. */
class AnswerFileApiTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<Object> calls = new ArrayList<>();
  private final UUID application = UUID.randomUUID();
  private final UUID file = UUID.randomUUID();

  private final AnswerFileController api =
      new AnswerFileController(
          command -> {
            calls.add(command);
            return new com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView(
                file, "carta.pdf", "application/pdf", 8, NOW, false);
          },
          query -> {
            calls.add(query);
            return URI.create("https://almacen.test/answer/x");
          });

  private final AnswerFileScreenController screen =
      new AnswerFileScreenController(query -> URI.create("https://almacen.test/answer/y"));

  @Test
  void uploadingReturnsTheIdAndNeverTheKey() {
    var response = api.uploadFile(principal, new Stub("carta.pdf", new byte[] {1, 2}));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(response.getBody().id()).isEqualTo(file);
    assertThat(response.getBody().name()).isEqualTo("carta.pdf");
    assertThat(calls).hasSize(1);
  }

  @Test
  void aMissingOrEmptyFileIsAValidationError() {
    var empty = new Stub("a.pdf", new byte[0]);

    assertThatThrownBy(() -> api.uploadFile(principal, null))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> api.uploadFile(principal, empty))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(calls).isEmpty();
  }

  @Test
  void downloadingRedirectsWithoutCachingAndAMalformedIdDoesNotExist() {
    var response = api.downloadFile(principal, application.toString(), file.toString());

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
    assertThat(response.getHeaders().getLocation()).hasHost("almacen.test");
    assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    assertThat(calls)
        .singleElement()
        .isEqualTo(new DownloadAnswerFileQuery(new AccountId(caller), application, file));
    String fileId = file.toString();
    String applicationId = application.toString();
    assertThatThrownBy(() -> api.downloadFile(principal, "x", fileId))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> api.downloadFile(principal, applicationId, "y"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theScreenRouteRedirectsAndMapsItsFailuresToPages() {
    var response = screen.file(principal, application.toString(), file.toString());

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
    assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    String fileId = file.toString();
    assertThatThrownBy(() -> screen.file(principal, "x", fileId))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.notFound()).isEqualTo("ats/not-found");
    assertThat(screen.gone()).isEqualTo("ats/not-found");
    assertThat(screen.unavailable()).isEqualTo("ats/not-found");
  }

  @Test
  void theReconciliationJobSurvivesAnUnavailableStore() {
    List<String> runs = new ArrayList<>();
    new OrphanAnswerFilesJob(
            () -> {
              runs.add("ok");
              return new com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles
                  .ReconcileOrphanAnswerFilesUseCase.Result(0, 0, 0, 0, false);
            })
        .run();
    new OrphanAnswerFilesJob(
            () -> {
              throw new UpstreamUnavailableException("object_storage", new IOException("caído"));
            })
        .run();

    assertThat(runs).containsExactly("ok");
  }

  // BR-APPQ-13 y 09: el candidato ve sus respuestas, y las de archivo con su nombre.
  @Test
  void theCandidateListsHisAnswersWithTheirFiles() {
    var applications = new InMemoryApplications();
    var answers = new com.usac.jobseeker.ats.application.usecase.InMemoryApplicationAnswers();
    var files = new InMemoryAnswerFiles();
    var me = new AccountId(caller);
    Application mine =
        applications.put(
            Application.submit(
                new ApplicationId(UUID.randomUUID()),
                UUID.randomUUID(),
                me,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                NOW));
    files.put(
        new AnswerFile(
            file,
            me,
            "answer/" + file,
            "carta.pdf",
            FileType.PDF,
            8,
            "a".repeat(64),
            NOW,
            mine.id(),
            false));
    answers.insertAll(
        mine.id(),
        List.of(
            new ApplicationAnswer(
                new FormQuestion(
                    0, QuestionType.FILE_UPLOAD, "Carta", true, List.of(), null, null, List.of()),
                List.of(file.toString()),
                AnswerSource.CANDIDATE_PROVIDED,
                NOW),
            new ApplicationAnswer(
                new FormQuestion(
                    1, QuestionType.TEXT, "Por qué", false, List.of(), null, null, List.of()),
                List.of("porque sí"),
                AnswerSource.CANDIDATE_PROVIDED,
                NOW)));
    List<String> metrics = new ArrayList<>();
    var service =
        new ListMyApplicationAnswersService(
            applications, answers, files, (useCase, outcome) -> metrics.add(outcome));

    var listed = service.execute(me, mine.id().value());

    assertThat(listed).hasSize(2);
    assertThat(listed.get(0).file().name()).isEqualTo("carta.pdf");
    assertThat(listed.get(1).file()).isNull();
    var stranger = new AccountId(UUID.randomUUID());
    UUID mineId = mine.id().value();
    assertThatThrownBy(() -> service.execute(stranger, mineId))
        .isInstanceOf(NotFoundException.class);
    assertThat(metrics).containsExactly("found", "not_found");
  }

  /** Un archivo recibido sin servidor. */
  private record Stub(String originalFilename, byte[] content) implements MultipartFile {
    @Override
    public String getName() {
      return "file";
    }

    @Override
    public String getOriginalFilename() {
      return originalFilename;
    }

    @Override
    public String getContentType() {
      return null;
    }

    @Override
    public boolean isEmpty() {
      return content.length == 0;
    }

    @Override
    public long getSize() {
      return content.length;
    }

    @Override
    public byte[] getBytes() {
      return content;
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(content);
    }

    @Override
    public void transferTo(java.io.File dest) {
      throw new UnsupportedOperationException();
    }
  }
}
