package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.LegalAcceptanceStorePort;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `legal_acceptances` (ADR-0032). Los documentos y versiones van como arreglos
 * paralelos y se cruzan con `unnest`: una sola sentencia constante sea cual sea su número.
 */
public class JdbcLegalAcceptanceRepository implements LegalAcceptanceStorePort {

  private static final String ACCOUNT = "account";
  private static final String DOCUMENTS = "documents";
  private static final String VERSION_LIST = "versions";

  private final JdbcClient jdbc;

  public JdbcLegalAcceptanceRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean acceptedAll(AccountId account, Collection<LegalDocument> documents) {
    long accepted =
        jdbc.sql(
                "select count(*) from legal_acceptances a"
                    + " join unnest(cast(:documents as text[]), cast(:versions as text[]))"
                    + " as d(document, version)"
                    + " on a.document = d.document and a.version = d.version"
                    + " where a.account_id = :account")
            .param(ACCOUNT, account.value())
            .param(DOCUMENTS, kinds(documents))
            .param(VERSION_LIST, versions(documents))
            .query(Long.class)
            .single();
    return accepted == documents.size();
  }

  // ON CONFLICT DO NOTHING: aceptar dos veces la misma versión conserva la primera fecha, que es la
  // evidencia de cuándo se aceptó.
  @Override
  public void record(AccountId account, Collection<LegalDocument> documents, Instant at) {
    jdbc.sql(
            "insert into legal_acceptances (account_id, document, version, accepted_at)"
                + " select :account, d.document, d.version, :at"
                + " from unnest(cast(:documents as text[]), cast(:versions as text[]))"
                + " as d(document, version)"
                + " on conflict (account_id, document, version) do nothing")
        .param(ACCOUNT, account.value())
        .param(DOCUMENTS, kinds(documents))
        .param(VERSION_LIST, versions(documents))
        .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
        .update();
  }

  private static String[] kinds(Collection<LegalDocument> documents) {
    return documents.stream().map(d -> d.kind().name()).toArray(String[]::new);
  }

  private static String[] versions(Collection<LegalDocument> documents) {
    return documents.stream().map(LegalDocument::version).toArray(String[]::new);
  }
}
