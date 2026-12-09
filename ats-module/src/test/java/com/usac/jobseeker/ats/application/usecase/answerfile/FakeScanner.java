package com.usac.jobseeker.ats.application.usecase.answerfile;

import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import java.io.IOException;

/** Un antivirus que se puede poner a detectar malware o a no responder. */
final class FakeScanner implements MalwareScanPort {

  ScanVerdict verdict = new ScanVerdict.Clean();
  boolean down;
  int scanned;

  @Override
  public ScanVerdict scan(byte[] content) {
    if (down) {
      throw new UpstreamUnavailableException("malware_scan", new IOException("caído"));
    }
    scanned++;
    return verdict;
  }
}
