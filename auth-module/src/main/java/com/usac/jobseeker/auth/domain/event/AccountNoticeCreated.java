package com.usac.jobseeker.auth.domain.event;

import java.util.UUID;

/**
 * Se creó un aviso dentro de la aplicación y hay que decidir si va también por correo (ADR-0022).
 * El agregado es el propio aviso. La carga lleva solo identificadores: ni dirección, ni texto, ni
 * el tipo de aviso (BR-DATA-01); quien la consume lee el estado actual.
 */
public final class AccountNoticeCreated {

  public static final String AGGREGATE_TYPE = "account_notice";
  public static final String EVENT_TYPE = "account.notice_created";

  private AccountNoticeCreated() {}

  /** El JSON de la carga: solo UUID, que no llevan caracteres que escapar. */
  public static String payload(UUID noticeId, UUID accountId) {
    return "{\"noticeId\":\"" + noticeId + "\",\"accountId\":\"" + accountId + "\"}";
  }
}
