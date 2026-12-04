package com.usac.jobseeker.common.application.mail;

/**
 * Puerto técnico compartido para enviar correo (ADR-0022, como el almacén de archivos de ADR-0021):
 * un adaptador por tecnología vive en `app` y ningún módulo conoce SMTP.
 */
public interface EmailSenderPort {

  /** Sin proveedor (otro módulo que use `auth` solo, o una prueba): nada se envía. */
  EmailSenderPort NONE =
      new EmailSenderPort() {
        @Override
        public boolean isAvailable() {
          return false;
        }

        @Override
        public void send(EmailMessage message) {
          throw new EmailDeliveryException("no hay proveedor de correo configurado");
        }
      };

  /** Si hay un proveedor configurado; sin él, el envío se omite en lugar de fallar. */
  boolean isAvailable();

  /**
   * Entrega el mensaje al proveedor.
   *
   * @throws EmailDeliveryException si el proveedor no lo acepta o no responde; quien llama decide
   *     reintentar
   */
  void send(EmailMessage message);
}
