package com.usac.jobseeker.ats.application.usecase.answerfile;

import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.ObjectPage;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Un almacén de objetos en memoria para las pruebas de los archivos de respuesta. */
final class FakeObjectStorage implements ObjectStoragePort {

  /** Clave y fecha de cada objeto guardado, en orden de clave como lo lista el almacén real. */
  final Map<String, Instant> objects = new LinkedHashMap<>();

  final List<StoredObjectKey> deleted = new ArrayList<>();
  boolean down;
  int presigned;

  @Override
  public StoredObjectKey put(FilePurpose purpose, byte[] content, FileType type) {
    check();
    StoredObjectKey key = StoredObjectKey.random(purpose);
    objects.put(key.value(), Instant.parse("2026-12-08T10:00:00Z"));
    return key;
  }

  @Override
  public URI presignDownload(StoredObjectKey key, String displayName, FileType type) {
    check();
    presigned++;
    return URI.create("https://almacen.test/" + key.value() + "?name=" + displayName);
  }

  @Override
  public Optional<byte[]> get(StoredObjectKey key) {
    throw new UnsupportedOperationException("los archivos de respuesta no se leen por la app");
  }

  @Override
  public void delete(StoredObjectKey key) {
    check();
    objects.remove(key.value());
    deleted.add(key);
  }

  @Override
  public boolean exists(StoredObjectKey key) {
    return objects.containsKey(key.value());
  }

  @Override
  public ObjectPage list(FilePurpose purpose, String startAfter, int maxKeys) {
    check();
    List<ObjectPage.Entry> page =
        objects.entrySet().stream()
            .filter(e -> e.getKey().startsWith(purpose.prefix() + "/"))
            .filter(e -> e.getKey().compareTo(startAfter) > 0)
            .sorted(Map.Entry.comparingByKey())
            .map(e -> new ObjectPage.Entry(e.getKey(), e.getValue()))
            .toList();
    boolean truncated = page.size() > maxKeys;
    return new ObjectPage(truncated ? page.subList(0, maxKeys) : page, truncated);
  }

  private void check() {
    if (down) {
      throw new UpstreamUnavailableException("object_storage", new IOException("caído"));
    }
  }
}
