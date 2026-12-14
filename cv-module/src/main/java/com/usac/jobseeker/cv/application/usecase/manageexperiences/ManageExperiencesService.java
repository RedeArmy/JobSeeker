package com.usac.jobseeker.cv.application.usecase.manageexperiences;

import com.usac.jobseeker.cv.application.support.ProfileChange;
import com.usac.jobseeker.cv.application.support.ProfileItemChanges;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileView;
import com.usac.jobseeker.cv.domain.event.ProfileUpdated;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El flujo de la colección
 * (validar, máximo, 404, versión, evento y métrica) es el de {@link ProfileItemChanges}, igual para
 * las cuatro (TD-013); aquí solo queda cómo se construye el elemento a partir del comando.
 */
public class ManageExperiencesService implements ManageExperiencesUseCase {

  private final ProfileItemChanges<Experience> changes;
  private final Clock clock;
  private final EmployerDirectoryPort employers;

  public ManageExperiencesService(ExperienceStorePort items, ProfileChange change, Clock clock) {
    this(items, change, clock, EmployerDirectoryPort.NONE);
  }

  public ManageExperiencesService(
      ExperienceStorePort items,
      ProfileChange change,
      Clock clock,
      EmployerDirectoryPort employers) {
    this.clock = clock;
    this.employers = employers;
    this.changes =
        new ProfileItemChanges<>(
            "manage_experiences", "experiences", ProfileUpdated.CHANGE_EXPERIENCE, items, change);
  }

  @Override
  @Transactional
  public ProfessionalProfileView add(AddExperienceCommand c) {
    return changes.add(
        c.accountId(),
        c.expectedVersion(),
        id ->
            built(
                Experience.of(
                    id,
                    c.company(),
                    c.title(),
                    c.startDate(),
                    c.endDate(),
                    c.description(),
                    c.clientCompany()),
                c.term(),
                c.details()));
  }

  @Override
  @Transactional
  public ProfessionalProfileView update(UpdateExperienceCommand c) {
    return changes.update(
        c.accountId(),
        c.expectedVersion(),
        c.itemId(),
        id ->
            built(
                Experience.of(
                    id,
                    c.company(),
                    c.title(),
                    c.startDate(),
                    c.endDate(),
                    c.description(),
                    c.clientCompany()),
                c.term(),
                c.details()));
  }

  // ADR-0035 D4: al guardar se enlaza el empleo (y la empresa cliente, D19) con las empresas
  // registradas por nombre exacto; el enlace lo calcula el sistema, nunca la persona.
  private Experience built(Experience declared, EmploymentTerm term, PositionDetails details) {
    Experience experience = declared.declaredOn(LocalDate.now(clock), term).described(details);
    return experience.linkedTo(
        employers.companyOf(experience.company()).orElse(null),
        experience.clientCompany() == null
            ? null
            : employers.companyOf(experience.clientCompany()).orElse(null));
  }

  @Override
  @Transactional
  public ProfessionalProfileView remove(RemoveExperienceCommand c) {
    return changes.remove(c.accountId(), c.expectedVersion(), c.itemId());
  }
}
