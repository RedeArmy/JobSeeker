package com.usac.jobseeker.cv.application.usecase.managerecruitertemplates;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileContentRules;
import com.usac.jobseeker.common.domain.rules.FileType;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.PhotoProcessorPort;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import com.usac.jobseeker.cv.domain.model.TemplateBranding;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Una plantilla ajena **no
 * existe** para quien no es su dueño (BR-CVGEN-01 y 03). El logo pasa por el mismo antivirus y el
 * mismo procesador de imágenes que la foto de perfil, pero se guarda en la fila: ya reducido y
 * re-codificado es pequeño y derivado, y no necesita objeto en el almacén. Ni el log ni la métrica
 * llevan nombres ni contenido (BR-DATA-01).
 */
public class ManageRecruiterTemplatesService implements ManageRecruiterTemplatesUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageRecruiterTemplatesService.class);
  private static final String USE_CASE = "manage_recruiter_templates";
  private static final Set<FileType> LOGO_TYPES = Set.of(FileType.PNG, FileType.JPEG);

  private final RecruiterTemplateStorePort templates;
  private final RecruiterCapabilityPort capabilities;
  private final MalwareScanPort scanner;
  private final PhotoProcessorPort processor;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;
  private final Stamp stamp;
  private final TransactionOperations transactions;
  private final long logoMaxInputBytes;

  @SuppressWarnings({
    "PMD.ExcessiveParameterList",
    "java:S107"
  }) // un puerto por colaborador, sin fachada propia
  public ManageRecruiterTemplatesService(
      RecruiterTemplateStorePort templates,
      RecruiterCapabilityPort capabilities,
      MalwareScanPort scanner,
      PhotoProcessorPort processor,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics,
      Stamp stamp,
      TransactionOperations transactions,
      long logoMaxInputBytes) {
    this.templates = Objects.requireNonNull(templates, "templates");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.scanner = Objects.requireNonNull(scanner, "scanner");
    this.processor = Objects.requireNonNull(processor, "processor");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.stamp = Objects.requireNonNull(stamp, "stamp");
    this.transactions = Objects.requireNonNull(transactions, "transactions");
    if (logoMaxInputBytes <= 0) {
      throw new IllegalArgumentException("logoMaxInputBytes debe ser positivo");
    }
    this.logoMaxInputBytes = logoMaxInputBytes;
  }

  // El antivirus y el procesador pueden tardar: el logo se prepara fuera de toda transacción
  // (TD-044) y solo el cambio de la fila, una sola sentencia, se escribe al final; el resto de las
  // acciones sí van en una (el tope exige el recuento y el alta bajo el mismo candado).
  @Override
  public List<RecruiterTemplateView> execute(ManageRecruiterTemplatesCommand command) {
    AccountId owner = command.owner();
    if (!capabilities.isRecruiter(owner)) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    // ADR-0033: mientras la función se valida, no existe para quien no la tiene.
    if (!flags.isEnabledFor(FeatureFlags.CV_GENERATOR, owner)) {
      metrics.count(USE_CASE, "disabled");
      throw new NotFoundException();
    }
    return switch (command) {
      case ManageRecruiterTemplatesCommand.Create c -> transactions.execute(s -> create(c));
      case ManageRecruiterTemplatesCommand.Update u -> transactions.execute(s -> update(u));
      case ManageRecruiterTemplatesCommand.Delete d -> transactions.execute(s -> delete(d));
      case ManageRecruiterTemplatesCommand.SetLogo l -> setLogo(l);
      case ManageRecruiterTemplatesCommand.RemoveLogo r -> transactions.execute(s -> removeLogo(r));
    };
  }

  private List<RecruiterTemplateView> create(ManageRecruiterTemplatesCommand.Create c) {
    TemplateBranding branding =
        branding(c.name(), c.displayName(), c.primaryColor(), c.secondaryColor(), c.footer());
    RecruiterTemplate template =
        RecruiterTemplate.create(stamp.ids().get(), c.owner(), branding, stamp.clock().instant());
    if (!templates.insertIfUnderLimit(template, RecruiterTemplate.MAX_PER_RECRUITER)) {
      metrics.count(USE_CASE, "limit");
      throw new ValidationFailedException(List.of(new FieldViolation("templates", "TOO_MANY")));
    }
    return done("created", c.owner());
  }

  private List<RecruiterTemplateView> update(ManageRecruiterTemplatesCommand.Update u) {
    RecruiterTemplate current = templates.findOwned(u.owner(), u.id()).orElseThrow(this::notFound);
    if (current.version() != u.expectedVersion()) {
      throw stale();
    }
    RecruiterTemplate edited =
        current.edit(
            branding(u.name(), u.displayName(), u.primaryColor(), u.secondaryColor(), u.footer()),
            stamp.clock().instant());
    if (!templates.updateIfVersion(edited, u.expectedVersion())) {
      throw stale();
    }
    return done("updated", u.owner());
  }

  private List<RecruiterTemplateView> delete(ManageRecruiterTemplatesCommand.Delete d) {
    if (!templates.delete(d.owner(), d.id())) {
      throw notFound();
    }
    return done("deleted", d.owner());
  }

  private List<RecruiterTemplateView> removeLogo(ManageRecruiterTemplatesCommand.RemoveLogo r) {
    if (!templates.replaceLogo(r.owner(), r.id(), null, null, stamp.clock().instant())) {
      throw notFound();
    }
    return done("logo_removed", r.owner());
  }

  private List<RecruiterTemplateView> setLogo(ManageRecruiterTemplatesCommand.SetLogo s) {
    // Existe y es suya antes de gastar un escaneo en un archivo para una plantilla ajena.
    templates.findOwned(s.owner(), s.id()).orElseThrow(this::notFound);
    byte[] content = s.content();
    if (content.length > logoMaxInputBytes) {
      throw rejected(Reason.TOO_LARGE, "logo_too_large");
    }
    FileType type =
        FileContentRules.detect(content)
            .filter(LOGO_TYPES::contains)
            .orElseThrow(() -> rejected(Reason.UNSUPPORTED_TYPE, "logo_unsupported"));
    if (scanner.scan(content) instanceof MalwareScanPort.ScanVerdict.Infected(String signature)) {
      LOG.warn(
          "event=template_logo_rejected outcome=malware signature={} Se rechazó un logo con malware",
          signature);
      throw rejected(Reason.MALWARE_DETECTED, "logo_malware");
    }
    PhotoProcessorPort.ProcessedPhoto processed = processor.process(content, type);
    if (processed.content().length > RecruiterTemplate.LOGO_MAX_BYTES) {
      throw rejected(Reason.TOO_LARGE, "logo_too_large");
    }
    String mediaType = processed.type() == FileType.PNG ? "image/png" : "image/jpeg";
    if (!templates.replaceLogo(
        s.owner(), s.id(), processed.content(), mediaType, stamp.clock().instant())) {
      throw notFound();
    }
    return done("logo_set", s.owner());
  }

  private TemplateBranding branding(
      String name, String displayName, String primary, String secondary, String footer) {
    try {
      return TemplateBranding.of(name, displayName, primary, secondary, footer);
    } catch (ValidationFailedException invalid) {
      metrics.count(USE_CASE, "invalid");
      throw invalid;
    }
  }

  private List<RecruiterTemplateView> done(String outcome, AccountId owner) {
    metrics.count(USE_CASE, outcome);
    LOG.info("event=recruiter_template_changed outcome={} Plantilla de marca modificada", outcome);
    return templates.findByOwner(owner).stream().map(RecruiterTemplateView::of).toList();
  }

  private FileRejectedException rejected(Reason reason, String outcome) {
    metrics.count(USE_CASE, outcome);
    return new FileRejectedException(reason);
  }

  private NotFoundException notFound() {
    metrics.count(USE_CASE, "not_found");
    return new NotFoundException();
  }

  private StaleStateException stale() {
    metrics.count(USE_CASE, "stale");
    return new StaleStateException();
  }
}
