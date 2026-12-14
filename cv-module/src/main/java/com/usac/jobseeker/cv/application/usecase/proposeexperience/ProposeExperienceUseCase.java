package com.usac.jobseeker.cv.application.usecase.proposeexperience;

import java.util.UUID;

/** Proponer o retirar la experiencia de una contratación; repetirlo no cambia nada. */
public interface ProposeExperienceUseCase {

  void propose(ProposeExperienceCommand command);

  void withdraw(UUID applicationId);
}
