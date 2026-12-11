package com.usac.jobseeker.cv.application.usecase.generatemycv;

import java.util.Arrays;
import java.util.Objects;

/** Un CV ya generado: los bytes del PDF y el nombre sugerido para guardarlo o descargarlo. */
public record GeneratedCv(byte[] content, String fileName) {

  public GeneratedCv {
    Objects.requireNonNull(fileName, "fileName");
    content = Objects.requireNonNull(content, "content").clone();
  }

  @Override
  public byte[] content() {
    return content.clone();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof GeneratedCv(byte[] bytes, String name)
        && fileName.equals(name)
        && Arrays.equals(content, bytes);
  }

  @Override
  public int hashCode() {
    return Objects.hash(fileName, Arrays.hashCode(content));
  }

  @Override
  public String toString() {
    // Ni el nombre ni el contenido van a un log por accidente (BR-DATA-01).
    return "GeneratedCv[bytes=" + content.length + "]";
  }
}
