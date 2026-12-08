package com.usac.jobseeker.app.infrastructure.outbox;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Activa las tareas planificadas (sondeo de la bandeja, trabajadores y lotes) en el servidor. El
 * perfil `taxonomy-import` es un comando que importa ESCO y sale (`tdd/cv-module.md` §10.9): si
 * sondeara la bandeja, consumiría a medias el re-enlace que le toca al servidor.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!taxonomy-import")
@EnableScheduling
class SchedulingConfiguration {}
