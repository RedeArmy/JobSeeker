package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-ELIG-11: el aviso al candidato invitado se entrega por el caso de uso de `auth`. */
class AuthCandidateNoticesTest {

  @Test
  void theNoticeReachesAuthUnchanged() {
    List<String> sent = new ArrayList<>();
    AccountId candidate = new AccountId(UUID.randomUUID());

    new AuthCandidateNotices((account, type) -> sent.add(account.value() + ":" + type))
        .notify(candidate, "ELIGIBILITY_INVITATION_GRANTED");

    assertThat(sent).containsExactly(candidate.value() + ":ELIGIBILITY_INVITATION_GRANTED");
  }
}
