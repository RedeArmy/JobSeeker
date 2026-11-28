package com.usac.jobseeker.common.domain.error;

/**
 * Lo pedido existió y ya no existe, y no va a volver: por ejemplo, el CV de un candidato que
 * eliminó su cuenta (BR-DATA-05). Es distinto de {@link NotFoundException}: reintentar no sirve, y
 * quien tenía acceso sabe que existió. No lleva ningún dato.
 */
public final class GoneException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public GoneException() {
    super("El recurso ya no está disponible");
  }
}
