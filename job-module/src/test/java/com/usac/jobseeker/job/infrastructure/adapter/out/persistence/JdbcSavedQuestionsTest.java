package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort.Bank;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las bolsas de guardadas contra la tabla real de su migración (Postgres 17, ADR-0032): qué bolsa
 * ve cada cuenta, el máximo en una sola sentencia y cómo siguen a su cuenta.
 */
class JdbcSavedQuestionsTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcSavedQuestionsRepository saved = new JdbcSavedQuestionsRepository(jdbc);
  private final UUID company = UUID.randomUUID();
  private AccountId ana;
  private AccountId beto;

  private AccountId account() {
    AccountId id = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", id.value())
        .update();
    return id;
  }

  @BeforeEach
  void accounts() {
    ana = account();
    beto = account();
  }

  private static ApplicationQuestion question(String prompt) {
    return new ApplicationQuestion(
        QuestionType.SINGLE_CHOICE, prompt, true, List.of("Ya", "En un mes"), null, null, null);
  }

  private SavedQuestion stored(Bank bank, ApplicationQuestion question) {
    SavedQuestion q =
        new SavedQuestion(
            UUID.randomUUID(), Optional.ofNullable(bank.companyId()), bank.owner(), question, 0);
    assertThat(saved.createWithin(bank, q, 10, NOW)).isTrue();
    return q;
  }

  @Test
  void eachAccountSeesItsPersonalBankOrItsCompanyOne() {
    Bank personal = new Bank(null, ana);
    Bank acme = new Bank(company, beto);
    var linked =
        new ApplicationQuestion(
            QuestionType.SINGLE_CHOICE,
            "¿Inglés?",
            false,
            List.of(),
            ProfileField.LANGUAGE_PROFICIENCY,
            "en",
            MappingSource.MANUAL);
    SavedQuestion mine = stored(personal, question("¿Cuándo?"));
    SavedQuestion shared = stored(acme, linked);

    assertThat(saved.findBank(personal)).containsExactly(mine);
    assertThat(saved.findBank(acme)).containsExactly(shared);
    assertThat(saved.findBank(new Bank(company, ana))).containsExactly(shared);
    assertThat(saved.findBank(new Bank(null, beto))).isEmpty();
    assertThat(saved.inBank(personal, List.of(mine.id(), shared.id())))
        .isEqualTo(Set.of(mine.id()));
    assertThat(saved.inBank(personal, List.of())).isEmpty();
    assertThat(saved.find(shared.id())).contains(shared);
  }

  @Test
  void aFullBankRejectsTheNextOneInOneStatement() {
    Bank personal = new Bank(null, ana);
    for (int i = 0; i < 2; i++) {
      stored(personal, question("¿" + i + "?"));
    }
    SavedQuestion third =
        new SavedQuestion(UUID.randomUUID(), Optional.empty(), ana, question("¿3?"), 0);

    assertThat(saved.createWithin(personal, third, 2, NOW)).isFalse();
    assertThat(saved.createWithin(new Bank(company, ana), third, 2, NOW)).isTrue();
  }

  @Test
  void updatesAndDeletesNeedTheVersion() {
    SavedQuestion q = stored(new Bank(null, ana), question("¿Cuándo?"));

    assertThat(saved.updateIfVersion(q.id(), 0, question("¿Turno?"), NOW)).isTrue();
    assertThat(saved.updateIfVersion(q.id(), 0, question("¿Otro?"), NOW)).isFalse();
    assertThat(saved.find(q.id()).orElseThrow().question().prompt()).isEqualTo("¿Turno?");
    assertThat(saved.deleteIfVersion(q.id(), 0)).isFalse();
    assertThat(saved.deleteIfVersion(q.id(), 1)).isTrue();
    assertThat(saved.find(q.id())).isEmpty();
  }

  // BR-APPQ-12: entrar en una empresa le pasa las personales; anonimizar borra las personales que
  // queden y deja las de la empresa.
  @Test
  void savedQuestionsFollowTheirAccount() {
    SavedQuestion first = stored(new Bank(null, ana), question("¿1?"));
    SavedQuestion shared = stored(new Bank(company, ana), question("¿2?"));

    assertThat(saved.moveToCompany(ana, company)).isEqualTo(1);
    assertThat(saved.moveToCompany(ana, company)).isZero();
    assertThat(saved.find(first.id()).orElseThrow().companyId()).contains(company);
    SavedQuestion later = stored(new Bank(null, ana), question("¿3?"));
    assertThat(saved.deletePersonal(ana)).isEqualTo(1);
    assertThat(saved.find(later.id())).isEmpty();
    assertThat(saved.findBank(new Bank(company, beto)))
        .extracting(SavedQuestion::id)
        .containsExactlyInAnyOrder(first.id(), shared.id());
  }

  @Test
  void theDatabaseRepeatsTheShape() {
    var row =
        jdbc.sql(
                "insert into saved_questions (id, owner_account_id, question_type, prompt)"
                    + " values (:id, :owner, 'MULTIPLE_CHOICE', '¿Turnos?')")
            .param("id", UUID.randomUUID())
            .param("owner", ana.value());

    assertThatThrownBy(row::update).isInstanceOf(DataIntegrityViolationException.class);
  }

  // Son datos de quien las guardó: salen en su exportación, sin su empresa.
  @Test
  void theOwnersDataExportCarriesThem() {
    stored(new Bank(company, ana), question("¿Exportada?"));

    String section = new JdbcJobPersonalData(jdbc).sections(ana).get("savedQuestions");

    assertThat(section)
        .contains("¿Exportada?")
        .contains("\"in_company\":true")
        .doesNotContain(company.toString());
  }
}
