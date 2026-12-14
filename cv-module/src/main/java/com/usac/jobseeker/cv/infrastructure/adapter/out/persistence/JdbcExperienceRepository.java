package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.cv.application.usecase.manageexperiences.ExperienceStorePort;
import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.PositionRelationship;
import com.usac.jobseeker.cv.domain.model.PositionSchedule;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileItemId;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de la escritura de las experiencias. Toda condición lleva el perfil dueño
 * (BR-ACCT-04).
 */
public class JdbcExperienceRepository implements ExperienceStorePort {

  private static final String TERM = "term";
  private static final String SCHEDULE_PARAM = "schedule";
  private static final String RELATIONSHIP_PARAM = "relationship";

  private final JdbcClient jdbc;

  public JdbcExperienceRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public int count(ProfessionalProfileId profileId) {
    return ProfileItemTables.count(jdbc, ProfileItemTables.EXPERIENCES, profileId);
  }

  @Override
  public void insert(ProfessionalProfileId profileId, Experience item) {
    jdbc.sql(
            "insert into experiences (id, professional_profile_id, company, title, start_date, end_date, description, term, client_company, company_id, client_company_id, schedule, relationship) values (:id, :profile, :company, :title, :start, :end, :description, :term, :clientCompany, :companyId, :clientCompanyId, :schedule, :relationship)")
        .param("id", item.id().value())
        .param("profile", profileId.value())
        .param("company", item.company())
        .param("title", item.title())
        .param("start", item.startDate())
        .param("end", item.endDate())
        .param("description", item.description())
        .param(TERM, code(item))
        .param("clientCompany", item.clientCompany())
        .param("companyId", item.companyId())
        .param("clientCompanyId", item.clientCompanyId())
        .param(SCHEDULE_PARAM, schedule(item))
        .param(RELATIONSHIP_PARAM, relationship(item))
        .update();
  }

  @Override
  public boolean update(ProfessionalProfileId profileId, Experience item) {
    return jdbc.sql(
                "update experiences set company = :company, title = :title, start_date = :start, end_date = :end, description = :description, term = :term, client_company = :clientCompany, company_id = :companyId, client_company_id = :clientCompanyId, schedule = :schedule, relationship = :relationship where id = :id and professional_profile_id = :profile")
            .param("id", item.id().value())
            .param("profile", profileId.value())
            .param("company", item.company())
            .param("title", item.title())
            .param("start", item.startDate())
            .param("end", item.endDate())
            .param("description", item.description())
            .param(TERM, code(item))
            .param("clientCompany", item.clientCompany())
            .param("companyId", item.companyId())
            .param("clientCompanyId", item.clientCompanyId())
            .param(SCHEDULE_PARAM, schedule(item))
            .param(RELATIONSHIP_PARAM, relationship(item))
            .update()
        == 1;
  }

  @Override
  public boolean delete(ProfessionalProfileId profileId, ProfileItemId itemId) {
    return ProfileItemTables.delete(jdbc, ProfileItemTables.EXPERIENCES, profileId, itemId);
  }

  private static String code(Experience item) {
    return item.term() == null ? null : item.term().name();
  }

  private static String schedule(Experience item) {
    PositionSchedule schedule = item.details().schedule();
    return schedule == null ? null : schedule.name();
  }

  private static String relationship(Experience item) {
    PositionRelationship relationship = item.details().relationship();
    return relationship == null ? null : relationship.name();
  }
}
