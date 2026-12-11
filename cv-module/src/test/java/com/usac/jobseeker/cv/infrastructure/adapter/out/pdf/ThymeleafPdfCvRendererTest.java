package com.usac.jobseeker.cv.infrastructure.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.cv.application.support.CvBrand;
import com.usac.jobseeker.cv.application.support.CvDocument;
import com.usac.jobseeker.cv.application.support.CvPdfRendererPort.CvRenderException;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** El motor real: un PDF válido, con el texto escapado y sin salir a la red (ADR-0006). */
class ThymeleafPdfCvRendererTest {

  private final ThymeleafPdfCvRenderer renderer = new ThymeleafPdfCvRenderer(5_000_000);

  private static CvDocument sample(String name, String summary) {
    return new CvDocument(
        name,
        "Ingeniera de software",
        "ana@example.test",
        "+502 5555 0000",
        summary,
        List.of("Java", "SQL"),
        List.of("Español (nativo)"),
        List.of(
            new CvDocument.Position(
                "Acme", "Backend", LocalDate.of(2020, 1, 1), null, "Servicios en Java")),
        List.of(new CvDocument.Study("USAC", "Ingeniería", "BACHELOR", LocalDate.of(2019, 12, 1))),
        List.of(new CvDocument.Certificate("OCP", "Oracle", LocalDate.of(2022, 5, 1))),
        List.of(new CvDocument.Work("Plataforma", "Autora", "Un proyecto")));
  }

  private static String text(byte[] pdf) throws IOException {
    try (PDDocument document = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(document);
    }
  }

  @Test
  void aValidPdfIsProducedWithTheContentInIt() throws IOException {
    byte[] pdf = renderer.render(sample("Ana Pérez", "Ingeniera con ñ y acentos"), CvBrand.plain());

    assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.ISO_8859_1))
        .isEqualTo("%PDF-");
    assertThat(text(pdf))
        .contains("Ana Pérez", "Ingeniera de software", "ana@example.test", "Backend", "Acme")
        .contains("Java, SQL", "Ingeniería", "OCP", "Plataforma", "RESUMEN", "actual");
  }

  // Un texto con marcado o con una dirección es solo texto: no rompe el documento ni se interpreta.
  @Test
  void userTextIsEscapedAndNeverInterpreted() throws IOException {
    String hostile =
        "<script>alert(1)</script> & <img src=\"http://127.0.0.1:9/x.png\"/> ]]> &lt;b&gt;";

    byte[] pdf = renderer.render(sample("Ana", hostile), CvBrand.plain());

    assertThat(text(pdf)).contains("<script>alert(1)</script>").contains("&lt;b&gt;");
  }

  @Test
  void aCharacterOutsideTheStandardFontDoesNotBreakTheDocument() throws IOException {
    byte[] pdf = renderer.render(sample("Ana 😀 漢字", "Resumen"), CvBrand.plain());

    assertThat(text(pdf)).contains("Ana");
  }

  @Test
  void aBrandAddsItsNameFooterAndLogo() throws IOException {
    byte[] png =
        java.util.Base64.getDecoder()
            .decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");
    CvBrand brand =
        new CvBrand("Agencia Sol", "#112233", "#445566", "Confidencial", png, "image/png");

    byte[] pdf = renderer.render(sample("Ana", "Resumen"), brand);

    assertThat(text(pdf)).contains("Agencia Sol").contains("Confidencial");
  }

  @Test
  void aColorThatIsNotAHexTripletIsRefusedBeforeRendering() {
    CvBrand injected =
        new CvBrand(null, "red; background:url(http://x)", "#445566", null, null, null);

    assertThatThrownBy(() -> renderer.render(sample("Ana", "Resumen"), injected))
        .isInstanceOf(CvRenderException.class);
  }

  @Test
  void anOversizedResultIsRejected() {
    var tiny = new ThymeleafPdfCvRenderer(100);

    assertThatThrownBy(() -> tiny.render(sample("Ana", "Resumen"), CvBrand.plain()))
        .isInstanceOf(com.usac.jobseeker.common.domain.error.FileRejectedException.class)
        .hasMessageNotContaining("Ana");
  }

  // Lo que permite que `uploadcv` reconozca «la misma versión»: mismo contenido, mismos bytes.
  @Test
  void theSameContentGivesTheSameBytes() throws Exception {
    CvDocument doc = sample("Ana Pérez", "Resumen");
    byte[] first = renderer.render(doc, CvBrand.plain());
    Thread.sleep(1100);
    byte[] second = renderer.render(doc, CvBrand.plain());

    assertThat(second).isEqualTo(first);
  }

  @Test
  void theMaximumSizeMustBePositive() {
    assertThatThrownBy(() -> new ThymeleafPdfCvRenderer(0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVeryLongCvStaysWithinThePageFlow() throws IOException {
    List<CvDocument.Position> many =
        java.util.stream.IntStream.range(0, 50)
            .mapToObj(
                i ->
                    new CvDocument.Position(
                        "Empresa " + i,
                        "Cargo " + i,
                        LocalDate.of(2000, 1, 1),
                        null,
                        "x ".repeat(500)))
            .toList();
    CvDocument base = sample("Ana", "Resumen");
    CvDocument big =
        new CvDocument(
            base.fullName(),
            null,
            null,
            null,
            null,
            List.of(),
            List.of(),
            many,
            List.of(),
            List.of(),
            List.of());

    byte[] pdf = renderer.render(big, CvBrand.plain());

    try (PDDocument document = Loader.loadPDF(pdf)) {
      assertThat(document.getNumberOfPages()).isGreaterThan(1);
    }
  }
}
