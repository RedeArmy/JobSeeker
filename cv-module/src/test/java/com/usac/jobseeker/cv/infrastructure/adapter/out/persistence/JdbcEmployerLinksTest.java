package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.ExperienceEmployerLinksPort.Link;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.ExperienceEmployerLinksPort.Row;
import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.ProfessionalIdentity;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileItemId;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Enlace del empleo, empleadores activos y reenlace contra Postgres real (ADR-0032). */
class JdbcEmployerLinksTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcProfessionalProfileRepository profiles =
      new JdbcProfessionalProfileRepository(jdbc);
  private final JdbcExperienceRepository experiences = new JdbcExperienceRepository(jdbc);
  private final JdbcCurrentEmployers current = new JdbcCurrentEmployers(jdbc);
  private final JdbcExperienceEmployerLinks links = new JdbcExperienceEmployerLinks(jdbc);

  private record Owner(AccountId account, ProfessionalProfileId profile) {}

  private Owner owner() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    var profile =
        ProfessionalProfile.create(
            new ProfessionalProfileId(UUID.randomUUID()),
            account,
            ProfessionalIdentity.of("Ana", null, null),
            Instant.parse("2026-11-23T10:00:00Z"));
    profiles.insertIfAbsent(profile);
    return new Owner(account, profile.id());
  }

  private ProfileItemId add(
      Owner owner, String company, LocalDate end, UUID companyId, String client, UUID clientId) {
    var id = new ProfileItemId(UUID.randomUUID());
    experiences.insert(
        owner.profile(),
        new Experience(
            id,
            company,
            "Dev",
            LocalDate.of(2020, 1, 1),
            end,
            null,
            null,
            client,
            companyId,
            clientId));
    return id;
  }

  @Test
  void theLinksAndTheClientCompanyArePersistedAndReadBack() {
    var o = owner();
    UUID acme = UUID.randomUUID();
    UUID bank = UUID.randomUUID();
    var id = add(o, "Acme", null, acme, "Banco", bank);

    var read =
        new JdbcProfileCollectionsRepository(jdbc)
            .findByProfileId(o.profile())
            .experiences()
            .getFirst();
    assertThat(read.id()).isEqualTo(id);

    assertThat(read.companyId()).isEqualTo(acme);
    assertThat(read.clientCompany()).isEqualTo("Banco");
    assertThat(read.clientCompanyId()).isEqualTo(bank);
  }

  @Test
  void onlyActiveRegisteredPositionsCountAndAFutureEndDateStillCounts() {
    var o = owner();
    UUID openCompany = UUID.randomUUID();
    UUID endedCompany = UUID.randomUUID();
    UUID futureCompany = UUID.randomUUID();
    UUID clientCompany = UUID.randomUUID();
    add(o, "Abierta", null, openCompany, null, null);
    add(o, "Cerrada", TODAY.minusDays(1), endedCompany, null, null);
    add(o, "Temporal", TODAY.plusDays(30), futureCompany, "Cliente", clientCompany);
    add(o, "No registrada", null, null, null, null);

    var found = current.activeOn(TODAY, List.of(o.account())).get(o.account());

    assertThat(found).containsExactlyInAnyOrder(openCompany, futureCompany, clientCompany);
    // El último día de un puesto con fecha de fin todavía cuenta; al día siguiente ya no.
    assertThat(current.activeOn(TODAY.plusDays(30), List.of(o.account())).get(o.account()))
        .contains(futureCompany);
    assertThat(current.activeOn(TODAY.plusDays(31), List.of(o.account())).get(o.account()))
        .doesNotContain(futureCompany, clientCompany);
  }

  @Test
  void accountsWithoutRegisteredActivePositionsAreAbsentAndEachSeesOnlyItsOwn() {
    var ana = owner();
    var luis = owner();
    UUID acme = UUID.randomUUID();
    add(ana, "Acme", null, acme, null, null);
    add(luis, "Sin enlace", null, null, null, null);

    var found = current.activeOn(TODAY, List.of(ana.account(), luis.account()));

    assertThat(found).containsOnlyKeys(ana.account());
    assertThat(found.get(ana.account())).containsExactly(acme);
  }

  @Test
  void relinkingWritesOnlyWhenTheLinkChangesAndRespectsTheTextThatWasRead() {
    var o = owner();
    var id = add(o, "Acme", null, null, null, null);
    UUID acme = UUID.randomUUID();

    assertThat(everyRow()).anySatisfy(r -> assertThat(r.id()).isEqualTo(id.value()));
    assertThat(links.relink(List.of(new Link(id.value(), "Acme", null, acme, null)))).isEqualTo(1);
    assertThat(links.relink(List.of(new Link(id.value(), "Acme", null, acme, null))))
        .as("repetirlo no escribe")
        .isZero();
    assertThat(
            links.relink(
                List.of(new Link(id.value(), "Texto viejo", null, UUID.randomUUID(), null))))
        .as("el texto cambió entre la lectura y la escritura")
        .isZero();
    assertThat(
            new JdbcProfileCollectionsRepository(jdbc)
                .findByProfileId(o.profile())
                .experiences()
                .getFirst()
                .companyId())
        .isEqualTo(acme);
  }

  // La base la comparten las pruebas del módulo y los identificadores son aleatorios: con más de
  // una
  // página, la fila recién creada puede no estar en la primera.
  private List<Row> everyRow() {
    var all = new ArrayList<Row>();
    for (var page = links.page(null, 100);
        !page.isEmpty();
        page = links.page(page.getLast().id(), 100)) {
      all.addAll(page);
    }
    return all;
  }

  @Test
  void pagingIsByKeyWithoutRepeatingRows() {
    var o = owner();
    for (int i = 0; i < 3; i++) {
      add(o, "Empresa " + i, null, null, null, null);
    }

    var first = links.page(null, 2);
    var next = links.page(first.getLast().id(), 100);

    assertThat(first).hasSize(2);
    assertThat(next)
        .isNotEmpty()
        .extracting(Row::id)
        .doesNotContainAnyElementsOf(first.stream().map(Row::id).toList());
  }
}
