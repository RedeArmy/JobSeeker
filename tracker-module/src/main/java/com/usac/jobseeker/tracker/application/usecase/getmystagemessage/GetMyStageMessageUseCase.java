package com.usac.jobseeker.tracker.application.usecase.getmystagemessage;

import java.util.Optional;

public interface GetMyStageMessageUseCase {

  Optional<String> execute(GetMyStageMessageQuery query);
}
