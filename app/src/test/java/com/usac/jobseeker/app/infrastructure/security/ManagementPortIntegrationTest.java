package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * TD-067, con servidores reales: salud y métricas salen solo por el puerto de gestión. Quien llega
 * al puerto de la aplicación (el que publica un proxy) no puede leerlas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(InfrastructureTestConfiguration.class)
class ManagementPortIntegrationTest {

  private static final HttpClient HTTP =
      HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

  // Las pruebas apagan el puerto aparte (MockMvc); aquí se enciende como en producción.
  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.server.port", () -> "0");
    registry.add("management.server.address", () -> "127.0.0.1");
  }

  @LocalServerPort private int appPort;
  @LocalManagementPort private int managementPort;

  private HttpResponse<String> get(int port, String path) throws Exception {
    return HTTP.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build(),
        HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void healthAndMetricsAreServedOnTheManagementPort() throws Exception {
    assertThat(managementPort).isNotEqualTo(appPort);
    assertThat(get(managementPort, "/actuator/health/readiness").statusCode()).isEqualTo(200);
    HttpResponse<String> metrics = get(managementPort, "/actuator/prometheus");
    assertThat(metrics.statusCode()).isEqualTo(200);
    assertThat(metrics.body()).contains("jvm_memory_used_bytes");
  }

  @Test
  void theApplicationPortDoesNotServeActuator() throws Exception {
    for (String path :
        new String[] {"/actuator/prometheus", "/actuator/health", "/actuator/info"}) {
      int status = get(appPort, path).statusCode();
      assertThat(status).as(path).isEqualTo(404);
    }
  }
}
