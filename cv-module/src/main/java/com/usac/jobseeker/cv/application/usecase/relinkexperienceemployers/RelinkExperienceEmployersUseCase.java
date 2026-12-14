package com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers;

/** Vuelve a enlazar los empleos declarados cuando cambian los nombres de las empresas. */
public interface RelinkExperienceEmployersUseCase {

  RelinkedBatch execute(RelinkExperienceEmployersCommand command);
}
