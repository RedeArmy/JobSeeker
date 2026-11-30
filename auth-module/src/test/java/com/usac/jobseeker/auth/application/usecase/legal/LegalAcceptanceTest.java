package com.usac.jobseeker.auth.application.usecase.legal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.LegalAcceptanceStorePort;
import com.usac.jobseeker.auth.application.support.LegalPolicy;
import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsCommand;
import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsCommand.Shown;
import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsService;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceQuery;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceService;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.auth.domain.model.LegalDocument.Kind;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * TD-052: sin documentos exigidos no se pide nada; con ellos, hasta aceptar la versión vigente de
 * cada uno, y una versión nueva vuelve a pedirla. Nadie acepta una versión que no vio.
 */
class LegalAcceptanceTest {

  private static final LegalDocument TERMS_V1 = new LegalDocument(Kind.TERMS, "v1", "https://t");
  private static final LegalDocument TERMS_V2 = new LegalDocument(Kind.TERMS, "v2", "https://t");
  private static final LegalDocument PRIVACY = new LegalDocument(Kind.PRIVACY, "p1", "https://p");

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final Set<String> stored = new HashSet<>();
  private final List<String> metrics = new ArrayList<>();
  private int reads;

  private final LegalAcceptanceStorePort store =
      new LegalAcceptanceStorePort() {
        @Override
        public boolean acceptedAll(AccountId who, Collection<LegalDocument> documents) {
          reads++;
          return documents.stream().allMatch(d -> stored.contains(key(who, d)));
        }

        @Override
        public void save(AccountId who, Collection<LegalDocument> documents, Instant at) {
          documents.forEach(d -> stored.add(key(who, d)));
        }
      };

  private static String key(AccountId who, LegalDocument d) {
    return who + "/" + d.kind() + "@" + d.version();
  }

  private CheckLegalAcceptanceService check(LegalDocument... required) {
    return new CheckLegalAcceptanceService(store, new LegalPolicy(List.of(required)));
  }

  private AcceptLegalDocumentsService accept(LegalDocument... required) {
    return new AcceptLegalDocumentsService(
        store,
        new LegalPolicy(List.of(required)),
        (u, o) -> metrics.add(u + ":" + o),
        Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));
  }

  @Test
  void withoutRequiredDocumentsNothingIsAskedNorRead() {
    assertThat(check().execute(new CheckLegalAcceptanceQuery(account))).isEmpty();
    assertThat(reads).isZero();
  }

  @Test
  void theCurrentVersionsAreAskedUntilAcceptedAndANewVersionAsksAgain() {
    assertThat(check(TERMS_V1, PRIVACY).execute(new CheckLegalAcceptanceQuery(account)))
        .containsExactly(TERMS_V1, PRIVACY);

    accept(TERMS_V1, PRIVACY)
        .execute(
            new AcceptLegalDocumentsCommand(
                account, List.of(new Shown(Kind.PRIVACY, "p1"), new Shown(Kind.TERMS, "v1"))));

    assertThat(check(TERMS_V1, PRIVACY).execute(new CheckLegalAcceptanceQuery(account))).isEmpty();
    assertThat(check(TERMS_V2, PRIVACY).execute(new CheckLegalAcceptanceQuery(account)))
        .containsExactly(TERMS_V2, PRIVACY);
    assertThat(metrics).containsExactly("accept_legal_documents:accepted");
  }

  // Se publicó otra versión entre ver y enviar, o falta un documento: no se registra nada.
  @Test
  void acceptingWhatWasNotShownIsStale() {
    var service = accept(TERMS_V2, PRIVACY);
    var oldVersion =
        new AcceptLegalDocumentsCommand(
            account, List.of(new Shown(Kind.TERMS, "v1"), new Shown(Kind.PRIVACY, "p1")));
    var missing = new AcceptLegalDocumentsCommand(account, List.of(new Shown(Kind.TERMS, "v2")));
    var nothingRequired =
        new AcceptLegalDocumentsCommand(account, List.of(new Shown(Kind.TERMS, "v2")));

    assertThatThrownBy(() -> service.execute(oldVersion)).isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> service.execute(missing)).isInstanceOf(StaleStateException.class);
    var withoutPolicy = accept();
    assertThatThrownBy(() -> withoutPolicy.execute(nothingRequired))
        .isInstanceOf(StaleStateException.class);
    assertThat(stored).isEmpty();
    assertThat(metrics).containsOnly("accept_legal_documents:stale");
  }
}
