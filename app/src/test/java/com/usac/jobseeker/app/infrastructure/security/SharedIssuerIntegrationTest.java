package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Base de las pruebas que solo necesitan un Clavaris falso (TD-017). Spring reutiliza un contexto
 * cuando su configuración es la misma, pero un `@DynamicPropertySource` declarado en cada clase es
 * una clave distinta aunque registre lo mismo: cada prueba arrancaba su propio contexto (unos 10
 * s). Con el emisor, las claves y las propiedades declarados una sola vez aquí, todas las subclases
 * comparten uno.
 *
 * <p>Una subclase que declare propiedades propias vuelve a tener su contexto: lo que se añada aquí
 * debe ser inocuo para todas (por eso los operadores y los topes de publicación, que solo notan las
 * pruebas que los usan). Las configuraciones que de verdad cambian el comportamiento tienen su
 * propia base, una por grupo: {@link ApiChainIntegrationTest}, {@link RateLimitedIntegrationTest} y
 * {@link ManualOutboxIntegrationTest}. Es pública para que la extiendan pruebas de otros paquetes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InfrastructureTestConfiguration.class)
public abstract class SharedIssuerIntegrationTest {

  /** Un solo emisor por JVM: se cierra con ella, porque lo usan contextos que viven en caché. */
  protected static final StubIssuer ISSUER = startIssuer();

  protected static final TestTokens KEYS = TestTokens.withKey("kid-shared");

  /** La cuenta operadora de la plataforma en estas pruebas (`jobseeker.auth.operators`). */
  protected static final UUID OPERATOR = UUID.fromString("0f1e2d3c-4b5a-4968-8778-695a4b3c2d1e");

  private static StubIssuer startIssuer() {
    try {
      StubIssuer issuer = new StubIssuer();
      Runtime.getRuntime().addShutdownHook(new Thread(issuer::close));
      return issuer;
    } catch (IOException failure) {
      throw new IllegalStateException(failure);
    }
  }

  /**
   * La resolución real del actor, espiada para contar cuántas veces se consulta por petición
   * (TD-004). El espía delega en el *bean* real y es inocuo para las demás; declararlo aquí evita
   * que la prueba que lo usa arranque su propio contexto (TD-017).
   */
  @MockitoSpyBean(name = "resolveActorUseCase")
  protected com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase
      realResolution;

  @DynamicPropertySource
  static void sharedIssuerProperties(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.auth.clavaris.issuer-uri", ISSUER::issuerUri);
    registry.add("jobseeker.auth.clavaris.client-id", () -> TestTokens.CLIENT_ID);
    registry.add("jobseeker.auth.clavaris.client-secret", () -> "secreto-de-prueba");
    registry.add("jobseeker.auth.operators.account-ids", OPERATOR::toString);
    // La Secret Key de borrado contra el mismo servidor falso (BR-DATA-06).
    registry.add("jobseeker.auth.clavaris.admin.base-url", ISSUER::adminBaseUri);
    registry.add("jobseeker.auth.clavaris.admin.account-delete-key-id", () -> "sk_test_borrado");
    registry.add("jobseeker.auth.clavaris.admin.account-delete-key-secret", () -> "secreto");
    // Topes pequeños y distintos para que el de una cuenta verificada se alcance en la prueba de
    // publicar; las demás no publican vacantes.
    registry.add("jobseeker.job.publishing.unverified-max-published", () -> "2");
    registry.add("jobseeker.job.publishing.verified-max-published", () -> "3");
  }

  // El emisor es compartido: cada prueba parte de las claves publicadas y de un JWKS sano, deje lo
  // que deje la anterior.
  @BeforeEach
  void publishTheSharedKeys() {
    ISSUER.jwks = KEYS.jwks();
    ISSUER.jwksStatus = 200;
  }
}
