package com.usac.jobseeker.cv.application.support;

import java.time.LocalDate;
import java.util.List;

/**
 * Lo que va en un CV generado, ya reducido a texto: el renderizador no conoce el dominio y el
 * dominio no conoce el PDF. Todo campo opcional vacío es `null` o lista vacía y la plantilla lo
 * omite; nada aquí es HTML.
 *
 * @param contactEmail solo si el CV debe llevar contacto (el propio, o el de marca si el reclutador
 *     lo pidió, BR-CVGEN-04)
 */
public record CvDocument(
    String fullName,
    String headline,
    String contactEmail,
    String contactPhone,
    String summary,
    List<String> skills,
    List<String> languages,
    List<Position> experience,
    List<Study> education,
    List<Certificate> certifications,
    List<Work> projects) {

  public CvDocument {
    skills = List.copyOf(skills);
    languages = List.copyOf(languages);
    experience = List.copyOf(experience);
    education = List.copyOf(education);
    certifications = List.copyOf(certifications);
    projects = List.copyOf(projects);
  }

  /** Una experiencia; `end` nulo se lee «actual». */
  public record Position(
      String company, String title, LocalDate start, LocalDate end, String description) {}

  public record Study(String institution, String degree, String level, LocalDate completion) {}

  public record Certificate(String name, String organization, LocalDate issued) {}

  public record Work(String name, String role, String description) {}
}
