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

  /** La imagen, con el contenido copiado y comparado por sus bytes. */
  record Photo(byte[] content, String mediaType) {

    public Photo {
      content = content.clone();
    }

    @Override
    public byte[] content() {
      return content.clone();
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof Photo(byte[] bytes, String type)
          && mediaType.equals(type)
          && java.util.Arrays.equals(content, bytes);
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(mediaType, java.util.Arrays.hashCode(content));
    }

    @Override
    public String toString() {
      return "Photo[" + mediaType + ", bytes=" + content.length + "]";
    }
  }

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
