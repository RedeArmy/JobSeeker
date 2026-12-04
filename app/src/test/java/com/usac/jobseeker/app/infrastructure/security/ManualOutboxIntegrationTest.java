package com.usac.jobseeker.app.infrastructure.security;

import com.sun.net.httpserver.HttpServer;
import com.usac.jobseeker.app.infrastructure.outbox.WithoutOutboxScheduler;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Base de las pruebas que procesan la bandeja a mano (TD-017): sin el planificador real
 * (`@WithoutOutboxScheduler`), cada prueba decide cuándo y quién procesa, y un solo contexto sirve
 * a todas. Trae los servicios externos falsos que alguna necesita, inocuos para las demás: un
 * Mailpit real (ADR-0022), un Ollama falso que devuelve un vector fijo (ADR-0018) y el receptor de
 * webhooks con secreto vigente y anterior (ADR-0020). Los trabajadores programados de `matching`
 * quedan con una hora de intervalo: solo corren al arrancar, cuando aún no hay datos, y no reservan
 * antes que la llamada manual de una prueba (que los saltaría con `SKIP LOCKED`).
 */
@WithoutOutboxScheduler
public abstract class ManualOutboxIntegrationTest extends SharedIssuerIntegrationTest {

  /** La URL pública con que se arman los enlaces de los correos. */
  protected static final String BASE_URL = "https://jobseeker.example";

  protected static final String WEBHOOK_SECRET = "whsec-de-prueba-vigente";
  protected static final String WEBHOOK_PREVIOUS_SECRET = "whsec-de-prueba-anterior";

  /** Un solo Mailpit por JVM, como el emisor: lo usan contextos que viven en caché. */
  protected static final GenericContainer<?> MAILPIT = startMailpit();

  /** Lo que el Ollama falso recibió, y el estado con que responde (una prueba simula su caída). */
  protected static final AtomicInteger OLLAMA_CALLS = new AtomicInteger();

  protected static final List<String> OLLAMA_BODIES = new CopyOnWriteArrayList<>();
  protected static volatile int ollamaStatus = 200;
  private static final HttpServer OLLAMA = startOllama();

  /** El publicador real, espiado: una prueba del receptor comprueba que no publica nada. */
  @MockitoSpyBean protected DomainEventPublisherPort publisher;

  private static GenericContainer<?> startMailpit() {
    GenericContainer<?> mailpit =
        new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.34.0"))
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/readyz").forPort(8025));
    mailpit.start();
    return mailpit;
  }

  private static HttpServer startOllama() {
    try {
      HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
      server.createContext(
          "/api/embed",
          exchange -> {
            OLLAMA_BODIES.add(
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            OLLAMA_CALLS.incrementAndGet();
            String vector = "[" + String.join(",", Collections.nCopies(1024, "0.001")) + "]";
            byte[] answer = ("{\"embeddings\":[" + vector + "]}").getBytes(StandardCharsets.UTF_8);
            int status = ollamaStatus;
            exchange.sendResponseHeaders(status, status == 200 ? answer.length : -1);
            if (status == 200) {
              exchange.getResponseBody().write(answer);
            }
            exchange.close();
          });
      server.start();
      Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
      return server;
    } catch (IOException failure) {
      throw new IllegalStateException(failure);
    }
  }

  @DynamicPropertySource
  static void manualOutboxProperties(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.mail.host", MAILPIT::getHost);
    registry.add("jobseeker.mail.port", () -> MAILPIT.getMappedPort(1025));
    registry.add("jobseeker.mail.from", () -> "no-reply@jobseeker.test");
    registry.add("jobseeker.auth.notifications.base-url", () -> BASE_URL);
    registry.add("jobseeker.auth.notifications.unsubscribe-key", () -> "clave-de-prueba-larga");
    registry.add("jobseeker.auth.notifications.require-verified-email", () -> "true");
    registry.add("jobseeker.matching.embedding.host", () -> "localhost");
    registry.add("jobseeker.matching.embedding.port", () -> OLLAMA.getAddress().getPort());
    registry.add("jobseeker.matching.queue.window", () -> "0s");
    registry.add("jobseeker.outbox.poll-interval", () -> "1h");
    registry.add("jobseeker.matching.queue.poll-interval", () -> "1h");
    registry.add("jobseeker.matching.scoring.maintenance-interval", () -> "1h");
    registry.add("jobseeker.auth.webhook.secret", () -> WEBHOOK_SECRET);
    registry.add("jobseeker.auth.webhook.previous-secret", () -> WEBHOOK_PREVIOUS_SECRET);
    registry.add("jobseeker.auth.webhook.max-body-bytes", () -> "2048");
  }
}
