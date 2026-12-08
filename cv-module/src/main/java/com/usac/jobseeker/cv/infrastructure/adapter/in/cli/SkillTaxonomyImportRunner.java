package com.usac.jobseeker.cv.infrastructure.adapter.in.cli;

import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.ImportSkillTaxonomyCommand;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.ImportSkillTaxonomyUseCase;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.ImportedTaxonomy;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * El comando de importación de ESCO por entorno (control D2, `tdd/cv-module.md` §10.9). Solo existe
 * si se pasan la versión y los archivos; importa y cierra la aplicación. Si la importación falla,
 * la excepción detiene el arranque y el proceso termina con un código distinto de cero.
 */
public class SkillTaxonomyImportRunner implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(SkillTaxonomyImportRunner.class);

  private final ImportSkillTaxonomyUseCase importer;
  private final ConfigurableApplicationContext context;
  private final String version;
  private final List<String> files;

  public SkillTaxonomyImportRunner(
      ImportSkillTaxonomyUseCase importer,
      ConfigurableApplicationContext context,
      String version,
      String files) {
    this.importer = importer;
    this.context = context;
    this.version = version;
    this.files =
        Arrays.stream(files.split(",")).map(String::strip).filter(f -> !f.isEmpty()).toList();
  }

  // Es un comando de un solo uso y no un servidor: el código de salida es lo que lee quien lo
  // lanza.
  @SuppressWarnings("PMD.DoNotTerminateVM")
  @Override
  public void run(ApplicationArguments args) {
    ImportedTaxonomy result = importer.execute(new ImportSkillTaxonomyCommand(version, files));
    LOG.info(
        "event=skill_taxonomy_import_done version={} applied={} concepts={} labels={}"
            + " Importación de la taxonomía terminada",
        result.version(),
        result.applied(),
        result.concepts(),
        result.labels());
    // Es un comando, no un servicio: al terminar se cierra el contexto y el proceso sale con 0.
    System.exit(SpringApplication.exit(context, () -> 0));
  }
}
