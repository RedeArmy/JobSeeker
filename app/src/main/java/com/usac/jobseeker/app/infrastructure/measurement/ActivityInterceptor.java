package com.usac.jobseeker.app.infrastructure.measurement;

import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityCommand;
import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityUseCase;
import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Anota la actividad después de una petición que cambió algo y terminó bien (REQ-P-07). Nunca rompe
 * la petición: la respuesta ya está decidida.
 */
class ActivityInterceptor implements HandlerInterceptor {

  private static final Logger LOG = LoggerFactory.getLogger(ActivityInterceptor.class);
  private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");
  private static final int FIRST_ERROR = 400;

  private final RecordActivityUseCase activity;

  ActivityInterceptor(RecordActivityUseCase activity) {
    this.activity = Objects.requireNonNull(activity, "activity");
  }

  @Override
  public void afterCompletion(
      HttpServletRequest request, HttpServletResponse response, Object handler, Exception failure) {
    Principal principal = request.getUserPrincipal();
    if (failure != null
        || principal == null
        || response.getStatus() >= FIRST_ERROR
        || !MUTATING.contains(request.getMethod())) {
      return;
    }
    category(request).ifPresent(category -> save(principal, category));
  }

  private static Optional<ActivityCategory> category(HttpServletRequest request) {
    Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
    return pattern == null ? Optional.empty() : ActivityCatalog.categoryOf(pattern.toString());
  }

  private void save(Principal principal, ActivityCategory category) {
    try {
      activity.execute(
          new RecordActivityCommand(new AccountId(UUID.fromString(principal.getName())), category));
    } catch (DataAccessException unavailable) {
      LOG.warn("event=activity_not_recorded No se pudo anotar la actividad", unavailable);
    }
  }
}
