package com.usac.jobseeker.auth.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesCommand;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SurveyUnlinkConsumerTest {

  @Test
  void anAnonymizedAccountLosesTheLinkOfItsAnswers() {
    List<UnlinkSurveyResponsesCommand> asked = new ArrayList<>();
    var consumer = new SurveyUnlinkConsumer(asked::add);
    var account = new AccountId(UUID.randomUUID());

    assertThat(consumer.name()).isEqualTo("auth-survey-unlink");
    assertThat(consumer.handles(AccountAnonymized.EVENT_TYPE)).isTrue();
    assertThat(consumer.handles("account.other")).isFalse();
    consumer.consume(
        new OutboxEvent(
            UUID.randomUUID(),
            AccountAnonymized.AGGREGATE_TYPE,
            account.value(),
            1,
            AccountAnonymized.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            AccountAnonymized.payload(account),
            null));

    assertThat(asked).containsExactly(new UnlinkSurveyResponsesCommand(account));
  }
}
