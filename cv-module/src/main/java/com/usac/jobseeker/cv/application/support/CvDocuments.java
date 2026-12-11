package com.usac.jobseeker.cv.application.support;

import com.usac.jobseeker.cv.domain.model.CandidateCollections;
import com.usac.jobseeker.cv.domain.model.CandidateLanguage;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateSkill;
import com.usac.jobseeker.cv.domain.model.LanguageProficiency;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import java.util.Locale;
import java.util.Optional;

/**
 * Arma el contenido de un CV generado desde el perfil, sin alterarlo (BR-CVGEN-02). Es la única
 * regla de **qué** entra: nombre, titular, resumen, habilidades, idiomas, experiencia, formación,
 * certificaciones y proyectos; nunca la foto ni los datos de búsqueda de empleo (expectativa
 * salarial, disponibilidad, autorizaciones de trabajo, reubicación). El contacto solo si se pide.
 */
public final class CvDocuments {

  private static final Locale SPANISH = Locale.forLanguageTag("es");

  private CvDocuments() {}

  /**
   * @param candidate el perfil de candidato, si lo hay: aporta habilidades, idiomas y contacto
   * @param withContact si el CV lleva correo y teléfono (BR-CVGEN-04)
   */
  public static CvDocument of(
      ProfessionalProfile professional,
      ProfileCollections items,
      Optional<CandidateProfile> candidate,
      CandidateCollections candidateItems,
      boolean withContact) {
    var identity = professional.identity();
    String email = null;
    String phone = null;
    if (withContact && candidate.isPresent()) {
      email = candidate.get().details().contact().email();
      phone = candidate.get().details().contact().phone();
    }
    return new CvDocument(
        identity.fullName(),
        identity.headline(),
        email,
        phone,
        identity.bio(),
        candidateItems.skills().stream().map(CandidateSkill::name).toList(),
        candidateItems.languages().stream().map(CvDocuments::language).toList(),
        items.experiences().stream()
            .map(
                e ->
                    new CvDocument.Position(
                        e.company(), e.title(), e.startDate(), e.endDate(), e.description()))
            .toList(),
        items.education().stream()
            .map(
                e ->
                    new CvDocument.Study(
                        e.institution(), e.degree(), e.level().name(), e.completionDate()))
            .toList(),
        items.certifications().stream()
            .map(c -> new CvDocument.Certificate(c.name(), c.issuingOrganization(), c.issueDate()))
            .toList(),
        items.projects().stream()
            .map(p -> new CvDocument.Work(p.name(), p.role(), p.description()))
            .toList());
  }

  private static String language(CandidateLanguage language) {
    String name = Locale.forLanguageTag(language.language()).getDisplayLanguage(SPANISH);
    String shown = name.isBlank() ? language.language() : name;
    return shown + " (" + level(language.proficiency()) + ")";
  }

  private static String level(LanguageProficiency level) {
    return level == LanguageProficiency.NATIVE ? "nativo" : level.name();
  }
}
