package com.usac.jobseeker.common.application.mail;

/**
 * El proveedor no aceptó el mensaje. Es transitorio hasta que se demuestre lo contrario: el
 * consumidor lo deja subir para que la bandeja reintente con retroceso (ADR-0016). El mensaje nunca
 * lleva la dirección del destinatario.
 */
public class EmailDeliveryException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public EmailDeliveryException(String reason, Throwable cause) {
    super(reason, cause);
  }

  public EmailDeliveryException(String reason) {
    super(reason);
  }
}
