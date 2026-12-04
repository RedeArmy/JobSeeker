package com.usac.jobseeker.matching.application.usecase.calculatecompatibilityscore;

import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.util.Collection;
import java.util.Map;

/**
 * Puerto de salida: el coseno de cada experiencia del perfil con la vacante (TD-038, §15.2), sobre
 * vectores ya guardados y **solo del mismo modelo** (ADR-0018). Lo que falta queda pendiente y
 * cuenta entero; nunca se llama al modelo para obtenerlo.
 */
public interface ExperienceAffinityPort {

  /** Ninguna afinidad: todas las experiencias cuentan enteras (lo de antes de TD-038). */
  ExperienceAffinityPort NONE =
      new ExperienceAffinityPort() {
        @Override
        public ExperienceAffinities forPair(CandidateProfileId profile, JobPostingId job) {
          return ExperienceAffinities.NONE;
        }

        @Override
        public Map<CandidateProfileId, ExperienceAffinities> forJob(
            JobPostingId job, Collection<CandidateProfileId> profiles) {
          return Map.of();
        }

        @Override
        public Map<JobPostingId, ExperienceAffinities> forProfile(
            CandidateProfileId profile, Collection<JobPostingId> jobs) {
          return Map.of();
        }
      };

  ExperienceAffinities forPair(CandidateProfileId profile, JobPostingId job);

  /**
   * Los perfiles pedidos contra una vacante, con una consulta; faltan los que no tienen ninguna.
   */
  Map<CandidateProfileId, ExperienceAffinities> forJob(
      JobPostingId job, Collection<CandidateProfileId> profiles);

  /** Un perfil contra las vacantes pedidas, con una consulta; faltan las que no tienen ninguna. */
  Map<JobPostingId, ExperienceAffinities> forProfile(
      CandidateProfileId profile, Collection<JobPostingId> jobs);
}
