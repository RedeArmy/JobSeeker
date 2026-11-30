package com.usac.jobseeker.job.application.usecase.reassignownerpostings;

/** Puerto de entrada interno: lo disparan los eventos de `auth`. */
public interface ReassignOwnerPostingsUseCase {

  Result execute(ReassignOwnerPostingsCommand command);

  /** Cuántas vacantes se traspasaron, se devolvieron o se cerraron. */
  record Result(int transferred, int returned, int closed) {

    static final Result NOTHING = new Result(0, 0, 0);
  }
}
