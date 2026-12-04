package com.usac.jobseeker.auth.application.usecase.getnotificationpreferences;

import java.util.List;

/** Todas las categorías, con lo que la persona eligió; sin elección, activas. */
public interface GetNotificationPreferencesUseCase {

  List<NotificationPreference> execute(GetNotificationPreferencesQuery query);
}
