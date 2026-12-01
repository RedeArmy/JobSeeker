package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * NFR-OBS-06: toda ruta que cambia algo está en el catálogo de actividad, con categoría o excluida
 * a propósito. Una ruta nueva sin decidir rompe esta prueba.
 */
class ActivityCatalogCoverageTest extends SharedIssuerIntegrationTest {

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping mappings;

  private static boolean known(String pattern) throws ReflectiveOperationException {
    Class<?> catalog =
        Class.forName("com.usac.jobseeker.app.infrastructure.measurement.ActivityCatalog");
    Method knows = catalog.getDeclaredMethod("knows", String.class);
    knows.setAccessible(true);
    return (boolean) knows.invoke(null, pattern);
  }

  @Test
  void everyMutatingRouteHasADecision() throws ReflectiveOperationException {
    List<String> undecided = new ArrayList<>();
    int checked = 0;
    for (var entry : mappings.getHandlerMethods().entrySet()) {
      var info = entry.getKey();
      boolean mutating =
          info.getMethodsCondition().getMethods().stream()
              .anyMatch(m -> Set.of("POST", "PUT", "PATCH", "DELETE").contains(m.name()));
      if (!mutating || info.getPathPatternsCondition() == null) {
        continue;
      }
      for (String pattern : info.getPathPatternsCondition().getPatternValues()) {
        if (pattern.startsWith("/app/") || pattern.startsWith("/api/v1/")) {
          checked++;
          if (!known(pattern)) {
            undecided.add(pattern);
          }
        }
      }
    }
    assertThat(checked).isGreaterThan(30);
    assertThat(undecided).as("rutas sin categoría ni exclusión").isEmpty();
  }

  private static String categoryOf(String pattern) throws ReflectiveOperationException {
    Method category =
        Class.forName("com.usac.jobseeker.app.infrastructure.measurement.ActivityCatalog")
            .getDeclaredMethod("categoryOf", String.class);
    category.setAccessible(true);
    return category.invoke(null, pattern).toString();
  }

  // La misma acción cuenta igual desde la web y desde la API.
  @Test
  void theSameActionHasTheSameCategoryOnBothSurfaces() throws ReflectiveOperationException {
    for (String[] pair :
        new String[][] {
          {"/app/jobs/{id}/application", "/api/v1/ats/jobs/{id}/applications", "APPLICATION"},
          {
            "/app/applications/{id}/withdrawal",
            "/api/v1/ats/applications/{id}/withdrawal",
            "APPLICATION"
          },
          {
            "/app/pipeline/applications/{id}/stage",
            "/api/v1/ats/applications/{id}/stage",
            "PIPELINE"
          },
          {"/app/recontact", "/api/v1/ats/invitations", "INVITATION"},
          {
            "/app/invitations/{id}/acceptance",
            "/api/v1/tracker/invitations/{id}/acceptance",
            "INVITATION"
          },
          {"/app/candidate-cv", "/api/v1/me/candidate-profile/cv", "CV"},
          {"/app/jobs/{id}/transitions", "/api/v1/job/postings/{id}/transitions", "POSTING"}
        }) {
      assertThat(categoryOf(pair[0])).as(pair[0]).isEqualTo("Optional[" + pair[2] + "]");
      assertThat(categoryOf(pair[1])).as(pair[1]).isEqualTo("Optional[" + pair[2] + "]");
    }
  }
}
