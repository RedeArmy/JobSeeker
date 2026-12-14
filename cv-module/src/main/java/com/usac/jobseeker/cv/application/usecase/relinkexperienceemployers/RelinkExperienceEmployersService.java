package com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.EmployerDirectoryPort;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-enlaza una tanda con las mismas reglas que al guardar (ADR-0035 D4). No emite
 * `profile.updated`: el enlace es un dato derivado que no cambia ningún puntaje (el puntaje no usa
 * la empresa), así que no debe disparar recálculos. Cada nombre distinto se pregunta una sola vez
 * por tanda.
 */
public class RelinkExperienceEmployersService implements RelinkExperienceEmployersUseCase {

  private static final String USE_CASE = "relink_experience_employers";

  private final ExperienceEmployerLinksPort experiences;
  private final EmployerDirectoryPort directory;
  private final UseCaseMetricsPort metrics;

  public RelinkExperienceEmployersService(
      ExperienceEmployerLinksPort experiences,
      EmployerDirectoryPort directory,
      UseCaseMetricsPort metrics) {
    this.experiences = Objects.requireNonNull(experiences, "experiences");
    this.directory = Objects.requireNonNull(directory, "directory");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public RelinkedBatch execute(RelinkExperienceEmployersCommand command) {
    List<ExperienceEmployerLinksPort.Row> rows = experiences.page(command.after(), command.limit());
    if (rows.isEmpty()) {
      return new RelinkedBatch(null, 0, 0);
    }
    Map<String, Optional<UUID>> resolved = new HashMap<>();
    int changed =
        experiences.relink(
            rows.stream()
                .map(
                    r ->
                        new ExperienceEmployerLinksPort.Link(
                            r.id(),
                            r.company(),
                            r.clientCompany(),
                            resolve(resolved, r.company()),
                            resolve(resolved, r.clientCompany())))
                .toList());
    metrics.count(USE_CASE, changed > 0 ? "changed" : "unchanged");
    return new RelinkedBatch(rows.getLast().id(), rows.size(), changed);
  }

  private UUID resolve(Map<String, Optional<UUID>> cache, String name) {
    if (name == null) {
      return null;
    }
    return cache.computeIfAbsent(name, directory::companyOf).orElse(null);
  }
}
