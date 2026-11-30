package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * BR-ACCT-15 y 16: quien deja de poder respaldar se retira de todas las configuraciones, y a cada
 * titular se le avisa para que elija otro. Corre dentro de la transacción de quien la llama.
 */
public class BackupLinks {

  private final CompanyStorePort companies;
  private final NoticeStorePort notices;

  public BackupLinks(CompanyStorePort companies, NoticeStorePort notices) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.notices = Objects.requireNonNull(notices, "notices");
  }

  /** Devuelve cuántas configuraciones se retiraron. */
  public int retireAsBackup(AccountId leaving, Instant now) {
    List<RecruiterBackup> backing = companies.backing(leaving);
    for (RecruiterBackup link : backing) {
      companies.removeBackup(link.owner());
      notices.add(link.owner(), NoticeType.BACKUP_REMOVED, now);
    }
    return backing.size();
  }
}
