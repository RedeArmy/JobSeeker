package com.usac.jobseeker.ats.application.usecase.listsubstages;

public interface ListSubstagesUseCase {

  /** Por columna y orden; vacío si la vacante aún no tiene ninguno. */
  SubstageBoard execute(ListSubstagesQuery query);
}
