package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida: lo que `cv` sabe de un reclutador y puede mostrarse (BR-ACCT-08). `job` decide
 * quién lo ve —solo con una vacante publicada— y `cv` solo arma los datos, sin contacto,
 * certificaciones ni proyectos. `job` no nombra tipos de `cv`: los datos viajan en estos valores.
 */
public interface RecruiterCardPort {

  Optional<Card> byAccount(AccountId account);

  Optional<Card> byPublicId(UUID publicId);

  /** La foto de la cuenta, si tiene; el tipo MIME es el con que se guardó (`image/png|jpeg`). */
  Optional<Photo> photoOf(AccountId account);

  /** Una experiencia como se muestra; `end` nulo es «actual». */
  record Experience(
      String company, String title, LocalDate start, LocalDate end, String description) {}

  /** Una formación como se muestra. */
  record Education(String institution, String degree, String level, LocalDate completion) {}

  record Photo(byte[] content, String mediaType) {}

  /**
   * @param publicId el identificador del perfil profesional, nunca la cuenta
   * @param account solo para el llamador; no sale en ninguna respuesta
   */
  record Card(
      UUID publicId,
      AccountId account,
      String fullName,
      String headline,
      String bio,
      String company,
      List<String> specializations,
      List<Experience> experiences,
      List<Education> education,
      boolean hasPhoto) {

    public Card {
      specializations = List.copyOf(specializations);
      experiences = List.copyOf(experiences);
      education = List.copyOf(education);
    }
  }
}
