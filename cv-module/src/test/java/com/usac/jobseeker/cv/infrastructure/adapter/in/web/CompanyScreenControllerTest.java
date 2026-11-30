package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.getmycompany.MyCompany;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La pantalla pone los nombres y traduce: las reglas son de `auth`. */
class CompanyScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId beto = new AccountId(UUID.randomUUID());
  private final AccountId sinPerfil = new AccountId(UUID.randomUUID());
  private final List<Object> received = new ArrayList<>();
  private boolean rejectsInput;
  private int nameLookups;

  private final CompanyScreenController controller =
      new CompanyScreenController(
          account ->
              new MyCompany(
                  Optional.of(new MyCompany.Membership("Acme", true)),
                  List.of(beto, sinPerfil),
                  Optional.of(new MyCompany.Backup(beto, false)),
                  List.of(sinPerfil),
                  List.of()),
          command -> {
            if (rejectsInput) {
              throw new ValidationFailedException(
                  List.of(
                      new com.usac.jobseeker.common.domain.error.FieldViolation("x", "INVALID")));
            }
            received.add(command);
          },
          received::add,
          command -> {
            if (rejectsInput) {
              throw new ValidationFailedException(
                  List.of(
                      new com.usac.jobseeker.common.domain.error.FieldViolation("x", "INVALID")));
            }
            received.add(command);
          },
          received::add,
          received::add,
          query -> {
            nameLookups++;
            return List.of(
                new ApplicantProfile(beto.value(), "Beto Ruiz", null, null, null, false));
          });

  @Test
  void colleaguesAndBackupAreShownWithTheirNamesOrAShortIdentifier() {
    var model = new ExtendedModelMap();

    assertThat(controller.show(principal, null, model)).isEqualTo("cv/company");

    @SuppressWarnings("unchecked")
    var colleagues = (List<CompanyScreenController.Person>) model.get("colleagues");
    assertThat(colleagues)
        .extracting(CompanyScreenController.Person::name)
        .containsExactly("Beto Ruiz", "Reclutador " + sinPerfil.value().toString().substring(0, 8));
    assertThat(model).containsEntry("active", true).containsEntry("error", null);
    assertThat(((CompanyScreenController.Backup) model.get("backup")).accepted()).isFalse();
    assertThat(nameLookups).isOne();
  }

  @Test
  void anErrorCodeBecomesItsMessageAndAnUnknownOneNothing() {
    var model = new ExtendedModelMap();
    controller.show(principal, "backup", model);
    var unknown = new ExtendedModelMap();
    controller.show(principal, "<script>", unknown);

    assertThat((String) model.get("error")).contains("no puede ser tu respaldo");
    assertThat(unknown.get("error")).isNull();
  }

  @Test
  void everyActionGoesBackToThePage() {
    assertThat(controller.join(principal, "Acme")).isEqualTo("redirect:/app/company");
    assertThat(controller.leave(principal)).isEqualTo("redirect:/app/company");
    assertThat(controller.choose(principal, beto.toString())).isEqualTo("redirect:/app/company");
    assertThat(controller.removeBackup(principal)).isEqualTo("redirect:/app/company");
    assertThat(controller.accept(principal, beto.toString())).isEqualTo("redirect:/app/company");
    assertThat(received).hasSize(5);
  }

  @Test
  void invalidInputGoesBackWithItsCodeAndErrorsHaveTheirViews() {
    rejectsInput = true;

    assertThat(controller.join(principal, "")).endsWith("?error=name");
    assertThat(controller.choose(principal, beto.toString())).endsWith("?error=backup");
    assertThat(controller.invalidState()).endsWith("?error=state");
    assertThat(controller.gone()).endsWith("?error=gone");
    assertThat(controller.forbidden()).isEqualTo("cv/company-forbidden");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.choose(principal, "x"))
        .isInstanceOf(com.usac.jobseeker.common.domain.error.NotFoundException.class);
  }
}
