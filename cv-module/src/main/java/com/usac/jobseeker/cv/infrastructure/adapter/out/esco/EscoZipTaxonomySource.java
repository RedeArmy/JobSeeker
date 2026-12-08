package com.usac.jobseeker.cv.infrastructure.adapter.out.esco;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.TaxonomyFile;
import com.usac.jobseeker.cv.application.usecase.importskilltaxonomy.TaxonomySourcePort;
import com.usac.jobseeker.cv.domain.model.EscoConcept;
import com.usac.jobseeker.cv.domain.model.LocalSeed;
import com.usac.jobseeker.cv.domain.model.SkillLabelKind;
import com.usac.jobseeker.cv.domain.model.TaxonomyLabel;
import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.MappingIterator;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;

/**
 * Lee los zip de clasificación de ESCO y la semilla local (ADR-0019, `tdd/cv-module.md` §10.9). El
 * zip se trata como dato no confiable: solo se leen las entradas `skills_<idioma>.csv` de los
 * idiomas configurados, con un tope de tamaño descomprimido, y nada de él se ejecuta.
 */
public class EscoZipTaxonomySource implements TaxonomySourcePort {

  /** Tope por entrada descomprimida: `skills_es.csv` mide unos 20 MB; más es otra cosa. */
  static final long MAX_ENTRY_BYTES = 100L * 1024 * 1024;

  private static final String FILES = "files";
  private static final String LABEL = "label";
  private static final Pattern SKILLS_ENTRY = Pattern.compile("(?:^|/)skills_([a-z]{2})\\.csv$");
  private static final String RELEASED = "released";
  private static final CsvMapper CSV = CsvMapper.builder().build();

  private final Set<String> languages;
  private final String seedResource;
  private final long maxEntryBytes;

  /**
   * @param languages los idiomas que se importan (`es`, `en`)
   * @param seedResource la ruta en el classpath de la semilla local
   */
  public EscoZipTaxonomySource(Set<String> languages, String seedResource) {
    this(languages, seedResource, MAX_ENTRY_BYTES);
  }

  // Las pruebas bajan el tope para comprobar el corte sin escribir 100 MB.
  EscoZipTaxonomySource(Set<String> languages, String seedResource, long maxEntryBytes) {
    this.languages = Set.copyOf(languages);
    this.seedResource = seedResource;
    this.maxEntryBytes = maxEntryBytes;
  }

  @Override
  public TaxonomyFile read(String location) {
    Path path = Path.of(location);
    String hash = sha256(path);
    Map<String, Integer> rows = new LinkedHashMap<>();
    List<EscoConcept> concepts = new ArrayList<>();
    try (ZipFile zip = new ZipFile(path.toFile())) {
      for (ZipEntry entry : Collections.list(zip.entries())) {
        Matcher skills = SKILLS_ENTRY.matcher(entry.getName());
        if (entry.isDirectory() || !skills.find() || !languages.contains(skills.group(1))) {
          continue;
        }
        String language = skills.group(1);
        try (InputStream in = new Bounded(zip.getInputStream(entry), maxEntryBytes)) {
          rows.put(language, readSkills(in, language, concepts));
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException("no se pudo leer el archivo de ESCO", e);
    }
    if (rows.isEmpty()) {
      throw invalid("NO_SKILLS_FILE");
    }
    return new TaxonomyFile(path.getFileName().toString(), hash, rows, concepts);
  }

  private static int readSkills(InputStream in, String language, List<EscoConcept> out) {
    int count = 0;
    try (MappingIterator<Map<String, String>> rows = mapReader(in)) {
      while (rows.hasNextValue()) {
        Map<String, String> row = rows.nextValue();
        String uri = row.get("conceptUri");
        if (uri == null || row.get("preferredLabel") == null) {
          throw invalid("INVALID_CONTENT");
        }
        count++;
        // ESCO publica solo conceptos `released` en estos CSV; otro estado no se enlaza.
        if (!RELEASED.equals(row.get("status"))) {
          continue;
        }
        List<TaxonomyLabel> labels = new ArrayList<>();
        labels.add(
            new TaxonomyLabel(language, row.get("preferredLabel"), SkillLabelKind.PREFERRED));
        split(row.get("altLabels"), language, SkillLabelKind.ALTERNATIVE, labels);
        split(row.get("hiddenLabels"), language, SkillLabelKind.HIDDEN, labels);
        out.add(new EscoConcept(uri, labels));
      }
    } catch (IllegalArgumentException | JacksonException _) {
      throw invalid("INVALID_CONTENT");
    }
    return count;
  }

  // Las etiquetas alternativas y ocultas van en un solo campo, una por línea.
  private static void split(
      String field, String language, SkillLabelKind kind, List<TaxonomyLabel> labels) {
    if (field == null || field.isBlank()) {
      return;
    }
    for (String label : field.split("\n")) {
      if (!label.isBlank()) {
        labels.add(new TaxonomyLabel(language, label, kind));
      }
    }
  }

  // ---- semilla local ----

  @Override
  public LocalSeed localSeed() {
    byte[] bytes;
    try (InputStream in =
        Thread.currentThread().getContextClassLoader().getResourceAsStream(seedResource)) {
      if (in == null) {
        throw new IllegalStateException("falta la semilla local de la taxonomía: " + seedResource);
      }
      bytes = in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException("no se pudo leer la semilla local", e);
    }
    Map<String, List<TaxonomyLabel>> concepts = new LinkedHashMap<>();
    List<LocalSeed.Label> labels = new ArrayList<>();
    List<LocalSeed.Blocked> blocked = new ArrayList<>();
    try (MappingIterator<Map<String, String>> rows = mapReader(new ByteArrayInputStream(bytes))) {
      while (rows.hasNextValue()) {
        Map<String, String> row = rows.nextValue();
        String kind = row.getOrDefault("kind", "");
        switch (kind) {
          case "CONCEPT" ->
              concepts
                  .computeIfAbsent(row.get("key"), k -> new ArrayList<>())
                  .add(
                      new TaxonomyLabel(row.get("language"), row.get(LABEL), SkillLabelKind.LOCAL));
          case "LABEL" ->
              labels.add(
                  new LocalSeed.Label(
                      row.get("esco_uri"),
                      new TaxonomyLabel(
                          row.get("language"), row.get(LABEL), SkillLabelKind.LOCAL)));
          case "BLOCK" -> blocked.add(new LocalSeed.Blocked(row.get(LABEL), row.get("reason")));
          default -> throw new IllegalStateException("fila de la semilla local sin tipo válido");
        }
      }
    }
    List<LocalSeed.Concept> local = new ArrayList<>();
    concepts.forEach((key, list) -> local.add(new LocalSeed.Concept(key, list)));
    return new LocalSeed(hex(digest().digest(bytes)), local, labels, blocked);
  }

  // ---- utilidades ----

  // Cabecera obligatoria y comentarios con `#` al inicio de línea (solo los usa la semilla).
  private static MappingIterator<Map<String, String>> mapReader(InputStream in) {
    Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
    CsvSchema schema = CsvSchema.emptySchema().withHeader().withComments();
    return CSV.readerForMapOf(String.class).with(schema).readValues(reader);
  }

  private static String sha256(Path path) {
    MessageDigest digest = digest();
    byte[] buffer = new byte[64 * 1024];
    try (InputStream in = Files.newInputStream(path)) {
      for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
        digest.update(buffer, 0, n);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("no se pudo leer el archivo de ESCO", e);
    }
    return hex(digest.digest());
  }

  private static MessageDigest digest() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("la JVM no tiene SHA-256", e);
    }
  }

  private static String hex(byte[] bytes) {
    return HexFormat.of().formatHex(bytes);
  }

  private static ValidationFailedException invalid(String code) {
    return new ValidationFailedException(List.of(new FieldViolation(FILES, code)));
  }

  /** Corta la lectura al pasar del tope: una bomba de descompresión no agota la memoria. */
  private static final class Bounded extends FilterInputStream {

    private final long max;
    private long consumed;

    Bounded(InputStream in, long max) {
      super(in);
      this.max = max;
    }

    @Override
    public int read() throws IOException {
      int b = super.read();
      count(b < 0 ? 0 : 1);
      return b;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
      int n = super.read(buffer, offset, length);
      count(Math.max(n, 0));
      return n;
    }

    private void count(int n) {
      consumed += n;
      if (consumed > max) {
        throw invalid("TOO_LARGE");
      }
    }
  }
}
