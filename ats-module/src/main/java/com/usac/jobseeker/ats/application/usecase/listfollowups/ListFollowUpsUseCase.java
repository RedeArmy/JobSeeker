package com.usac.jobseeker.ats.application.usecase.listfollowups;

import java.util.List;

/** Puerto de entrada: las solicitudes de información adicional de una postulación (BR-FUP-04). */
public interface ListFollowUpsUseCase {

  List<FollowUpView> execute(ListFollowUpsQuery query);
}
