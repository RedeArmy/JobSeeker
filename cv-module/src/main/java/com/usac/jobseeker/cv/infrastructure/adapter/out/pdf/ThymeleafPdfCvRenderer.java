package com.usac.jobseeker.cv.infrastructure.adapter.out.pdf;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.cv.application.support.CvBrand;
import com.usac.jobseeker.cv.application.support.CvDocument;
import com.usac.jobseeker.cv.application.support.CvPdfRendererPort;
import com.usac.jobseeker.cv.application.support.CvRenderException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Convierte un CV a PDF con una plantilla Thymeleaf en modo XML y openhtmltopdf (ADR-0006). Es el
 * único lugar que nombra ambas librerías.
 *
 * <p>Defensas: todo texto del usuario entra por `th:text` (escapa) y nunca como marcado; los
 * colores deben ser `#RRGGBB`; y el renderizador **no resuelve ninguna URL externa**, solo `data:`,
 * de modo que un texto con una dirección no provoca una petición (SSRF). Las fuentes son las
 * estándar del PDF (Helvetica): un carácter fuera de su juego se sustituye sin romper el documento.
 */
@SuppressWarnings(
    "PMD.ReplaceJavaUtilCalendar") // PDFBox solo acepta `Calendar` para las fechas del documento
public class ThymeleafPdfCvRenderer implements CvPdfRendererPort {

  private static final byte[] FIXED_ID = "jobseeker-cv-0001".getBytes(StandardCharsets.US_ASCII);
  private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

  private final TemplateEngine templates = newEngine();
  private final int maxBytes;

  public ThymeleafPdfCvRenderer(int maxBytes) {
    if (maxBytes <= 0) {
      throw new IllegalArgumentException("maxBytes debe ser positivo");
    }
    this.maxBytes = maxBytes;
  }

  // La fecha viene de `java.time`; PDFBox solo la recibe como `Calendar`.
  private static GregorianCalendar fixedDate() {
    return GregorianCalendar.from(Instant.EPOCH.atZone(ZoneOffset.UTC));
  }

  private static TemplateEngine newEngine() {
    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("pdf-templates/");
    resolver.setSuffix(".xhtml");
    resolver.setTemplateMode(TemplateMode.XML);
    resolver.setCharacterEncoding("UTF-8");
    resolver.setCacheable(true);
    TemplateEngine engine = new TemplateEngine();
    engine.setTemplateResolver(resolver);
    return engine;
  }

  @Override
  public byte[] render(CvDocument document, CvBrand brand) {
    requireColor(brand.primaryColor());
    requireColor(brand.secondaryColor());
    Context context = new Context(Locale.forLanguageTag("es"));
    context.setVariable("doc", document);
    context.setVariable("brand", brand);
    context.setVariable("logo", logoOf(brand));
    String xhtml = templates.process("cv", context);
    byte[] pdf = normalized(toPdf(xhtml));
    if (pdf.length > maxBytes) {
      throw new FileRejectedException(FileRejectedException.Reason.TOO_LARGE);
    }
    return pdf;
  }

  private static String logoOf(CvBrand brand) {
    if (!brand.hasLogo()) {
      return null;
    }
    byte[] logo = brand.logo();
    return "data:" + brand.logoMediaType() + ";base64," + Base64.getEncoder().encodeToString(logo);
  }

  private static void requireColor(String color) {
    if (color == null || !COLOR.matcher(color).matches()) {
      throw new CvRenderException("color de marca inválido");
    }
  }

  // `data:` es lo único que se resuelve: el logo viaja incrustado y nada más sale de este proceso.
  private static String onlyDataUris(String base, String uri) {
    return uri != null && uri.startsWith("data:") ? uri : null;
  }

  // Mismo contenido, mismos bytes: PDFBox escribe la fecha de creación y un identificador que
  // cambian en cada pasada, y `uploadcv` reconoce «la misma versión» por su hash (BR-CVGEN-05). Se
  // fijan a un valor constante; la fecha real de cada versión es la de su alta.
  private static byte[] normalized(byte[] pdf) {
    try (PDDocument document = Loader.loadPDF(pdf);
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PDDocumentInformation info = document.getDocumentInformation();
      var fixed = fixedDate();
      info.setCreationDate(fixed);
      info.setModificationDate(fixed);
      COSArray id = new COSArray();
      id.add(new COSString(FIXED_ID));
      id.add(new COSString(FIXED_ID));
      document.getDocument().getTrailer().setItem(COSName.ID, id);
      document.save(out);
      return out.toByteArray();
    } catch (IOException failure) {
      throw new CvRenderException("no se pudo normalizar el PDF del CV", failure);
    }
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  private byte[] toPdf(String xhtml) {
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PdfRendererBuilder builder = new PdfRendererBuilder().useFastMode();
      builder.useUriResolver(ThymeleafPdfCvRenderer::onlyDataUris);
      builder.withHtmlContent(xhtml, null);
      builder.toStream(out);
      builder.run();
      return out.toByteArray();
    } catch (IOException | RuntimeException failure) {
      throw new CvRenderException("no se pudo generar el PDF del CV", failure);
    }
  }
}
