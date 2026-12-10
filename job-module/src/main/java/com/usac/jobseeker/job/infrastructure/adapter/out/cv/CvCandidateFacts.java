package com.usac.jobseeker.job.infrastructure.adapter.out.cv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.SkillNames;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotQuery;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotUseCase;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.ProfileSnapshot;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Traduce la lectura del perfil de `cv` a los datos que miran las reglas de elegibilidad: `job`
 * nunca lee las tablas de `cv` (ARCH-04, ADR-0027). Los años se cuentan sin repetir periodos que se
 * solapan y el nivel es el más alto **terminado**, igual que el score (ADR-0017): un estudio en
 * curso aún no acredita el título.
 *
 * <p>Se registra como componente porque es el único lugar donde `job` puede nombrar un tipo de
 * `cv`, como los adaptadores hacia `auth`.
 */
@Component
public class CvCandidateFacts implements CandidateFactsPort {

  private static final double DAYS_PER_YEAR = 365.25;

  private final GetProfileSnapshotUseCase snapshots;
  // El mismo reloj que el resto de `job` (JobConfiguration): UTC del sistema.
  private final Clock clock = Clock.systemUTC();

  public CvCandidateFacts(GetProfileSnapshotUseCase snapshots) {
    this.snapshots = snapshots;
  }

  @Override
  public CandidateFacts of(AccountId account) {
    return snapshots
        .execute(new GetProfileSnapshotQuery(account))
        .map(s -> facts(s, LocalDate.now(clock)))
        .orElse(CandidateFacts.NONE);
  }

  static CandidateFacts facts(ProfileSnapshot s, LocalDate today) {
    Map<String, LanguageProficiency> languages = new HashMap<>();
    for (ProfileSnapshot.Language language : s.languages()) {
      languages.put(language.language(), LanguageProficiency.valueOf(language.proficiency()));
    }
    ProfileSnapshot.Salary salary = s.salary();
    BigDecimal salaryMin = salary == null ? null : salaryFloor(salary);
    return new CandidateFacts(
        s.countryOfResidence(),
        Set.copyOf(s.workAuthorizations()),
        highestCompleted(s.education(), today),
        s.experiences().isEmpty() ? null : yearsOf(s.experiences(), today),
        s.desiredModality() == null ? null : WorkModality.valueOf(s.desiredModality()),
        s.preferredWorkSchedule() == null ? null : WorkSchedule.valueOf(s.preferredWorkSchedule()),
        languages,
        s.relocationWillingness(),
        salaryMin,
        salaryMin == null ? null : salary.currency(),
        salaryMin == null || salary.period() == null ? null : SalaryPeriod.valueOf(salary.period()),
        s.skills().stream()
            .map(skill -> SkillNames.key(skill.name()))
            .filter(key -> !key.isEmpty())
            .collect(Collectors.toSet()));
  }

  // Lo menos que acepta; si solo declaró un máximo, ese es su único dato comparable.
  private static BigDecimal salaryFloor(ProfileSnapshot.Salary salary) {
    return salary.min() != null ? salary.min() : salary.max();
  }

  private static EducationLevel highestCompleted(
      List<ProfileSnapshot.Education> education, LocalDate today) {
    return education.stream()
        .filter(e -> e.level() != null)
        .filter(e -> e.completionDate() != null && !e.completionDate().isAfter(today))
        .map(e -> EducationLevel.valueOf(e.level()))
        .max(Comparator.naturalOrder())
        .orElse(null);
  }

  static double yearsOf(List<ProfileSnapshot.Experience> experiences, LocalDate today) {
    List<LocalDate[]> spans = new ArrayList<>();
    for (ProfileSnapshot.Experience experience : experiences) {
      LocalDate start = experience.startDate();
      // Nunca más allá de hoy: un contrato con fin futuro solo suma el tiempo ya trabajado.
      LocalDate declared = experience.endDate();
      LocalDate end = declared == null || declared.isAfter(today) ? today : declared;
      if (start != null && !start.isAfter(end)) {
        spans.add(new LocalDate[] {start, end});
      }
    }
    spans.sort(Comparator.comparing(span -> span[0]));
    long days = 0;
    LocalDate cursor = null;
    for (LocalDate[] span : spans) {
      LocalDate from = cursor != null && cursor.isAfter(span[0]) ? cursor : span[0];
      if (span[1].isAfter(from)) {
        days += ChronoUnit.DAYS.between(from, span[1]);
        cursor = span[1];
      }
    }
    return days / DAYS_PER_YEAR;
  }
}
