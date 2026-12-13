package com.usac.jobseeker.cv.application.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ManageCollectionsServicesTest.Fixture;
import com.usac.jobseeker.cv.application.usecase.getcurrentemployers.CurrentEmployersPort;
import com.usac.jobseeker.cv.application.usecase.getcurrentemployers.GetCurrentEmployersService;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileView;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.AddExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.EmployerDirectoryPort;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.ManageExperiencesService;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.ExperienceEmployerLinksPort;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersCommand;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersService;
import com.usac.jobseeker.cv.domain.model.Experience;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Enlace del empleo a empresas registradas, reenlace y empleadores activos (ADR-0035). */
class EmployerLinkingServicesTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate JAN = LocalDate.of(2022, 1, 1);

  private final UUID acme = UUID.randomUUID();
  private final UUID bank = UUID.randomUUID();
  private final Map<String, UUID> registered = new HashMap<>(Map.of("Acme", acme, "Banco", bank));
  private final EmployerDirectoryPort directory = name -> Optional.ofNullable(registered.get(name));

  private List<Experience> experiencesOf(Fixture f, ProfessionalProfileView view) {
    return view.collections().experiences();
  }

  private ProfessionalProfileView addJob(
      Fixture f, ManageExperiencesService service, String company, String client, long version) {
    return service.add(
        new AddExperienceCommand(
            f.account, version, company, "Dev", JAN, null, null, null, client));
  }

  @Test
  void savingAnExperienceLinksTheEmployerAndTheClientByExactName() {
    var f = new Fixture();
    f.createProfile(f.account);
    var service = new ManageExperiencesService(f.items.experiences, f.change, CLOCK, directory);

    var view = addJob(f, service, "Acme", "Banco", 1);

    assertThat(experiencesOf(f, view))
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.companyId()).isEqualTo(acme);
              assertThat(e.clientCompanyId()).isEqualTo(bank);
              assertThat(e.clientCompany()).isEqualTo("Banco");
            });
  }

  @Test
  void anUnregisteredEmployerLeavesTheLinksEmpty() {
    var f = new Fixture();
    f.createProfile(f.account);
    var service = new ManageExperiencesService(f.items.experiences, f.change, CLOCK, directory);

    var view = addJob(f, service, "Taller propio", null, 1);

    assertThat(experiencesOf(f, view))
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.companyId()).isNull();
              assertThat(e.clientCompanyId()).isNull();
              assertThat(e.clientCompany()).isNull();
            });
  }

  @Test
  void currentEmployersAreReadAtTheClockDateAndEmptyInputReadsNothing() {
    var asked = new ArrayList<LocalDate>();
    AccountId ana = new AccountId(UUID.randomUUID());
    CurrentEmployersPort port =
        (today, accounts) -> {
          asked.add(today);
          return Map.of(ana, Set.of(acme));
        };
    var service = new GetCurrentEmployersService(port, CLOCK);

    assertThat(service.execute(List.of())).isEmpty();
    assertThat(asked).isEmpty();
    assertThat(service.execute(List.of(ana))).containsEntry(ana, Set.of(acme));
    assertThat(asked).containsExactly(LocalDate.of(2026, 12, 10));
  }

  @Test
  void relinkingResolvesEachDistinctNameOnceAndReportsTheChanges() {
    UUID a = new UUID(0, 1);
    UUID b = new UUID(0, 2);
    var rows =
        List.of(
            new ExperienceEmployerLinksPort.Row(a, "Acme", null),
            new ExperienceEmployerLinksPort.Row(b, "Acme", "Banco"));
    var written = new ArrayList<ExperienceEmployerLinksPort.Link>();
    ExperienceEmployerLinksPort store =
        new ExperienceEmployerLinksPort() {
          @Override
          public List<Row> page(UUID after, int limit) {
            return after == null ? rows : List.of();
          }

          @Override
          public int relink(List<Link> links) {
            written.addAll(links);
            return links.size();
          }
        };
    var lookups = new ArrayList<String>();
    var service =
        new RelinkExperienceEmployersService(
            store,
            name -> {
              lookups.add(name);
              return Optional.ofNullable(registered.get(name));
            },
            (useCase, outcome) -> {});

    var first = service.execute(new RelinkExperienceEmployersCommand(null, 10));
    var second = service.execute(new RelinkExperienceEmployersCommand(b, 10));

    assertThat(first.scanned()).isEqualTo(2);
    assertThat(first.changed()).isEqualTo(2);
    assertThat(first.last()).isEqualTo(b);
    assertThat(lookups).containsExactlyInAnyOrder("Acme", "Banco");
    assertThat(written)
        .extracting(ExperienceEmployerLinksPort.Link::companyId)
        .containsExactly(acme, acme);
    assertThat(written.get(1).clientCompanyId()).isEqualTo(bank);
    assertThat(second.scanned()).isZero();
    assertThat(second.last()).isNull();
    assertThatThrownBy(() -> new RelinkExperienceEmployersCommand(null, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
