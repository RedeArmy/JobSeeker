package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import com.usac.jobseeker.cv.domain.model.LocalSeed;

/** Lectura de lo que se importa: los zip de ESCO y la semilla local del repositorio. */
public interface TaxonomySourcePort {

  /** Lee un zip; un archivo que no tiene la forma esperada se rechaza sin leer el resto. */
  TaxonomyFile read(String location);

  LocalSeed localSeed();
}
