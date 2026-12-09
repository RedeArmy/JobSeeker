package com.usac.jobseeker.app.infrastructure.observability;

import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;

/**
 * Pasa todo texto del registro JSON (mensaje, traza de pila, contexto) por {@link LogScrubber}
 * antes de escribirlo (TD-069). Se activa con `logging.structured.json.customizer`; Spring la
 * instancia por nombre, por eso es pública y sin argumentos.
 */
public class ScrubbingJsonCustomizer implements StructuredLoggingJsonMembersCustomizer<Object> {

  @Override
  public void customize(JsonWriter.Members<Object> members) {
    members.applyingValueProcessor(JsonWriter.ValueProcessor.of(String.class, LogScrubber::scrub));
  }
}
