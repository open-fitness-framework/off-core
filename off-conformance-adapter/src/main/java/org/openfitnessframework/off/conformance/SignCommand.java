package org.openfitnessframework.off.conformance;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.produce.IssuedReport;
import org.openfitnessframework.off.core.produce.ReportIssuer;
import org.openfitnessframework.off.core.value.Timestamps;

/**
 * {@code sign} (class core-issuer): issues a report credential with the PROJ-11 {@link
 * ReportIssuer} and the PROJ-6 software signer, and returns the JWS bytes (AC-15, AC-16).
 *
 * <p>An issuer case gives valid inputs, so every invalid input (report body, credential fields,
 * timestamps, a private key that is not a P-256 JWK) is a case error.
 */
final class SignCommand {

  private SignCommand() {}

  static byte[] run(CaseDirectory caseDir) {
    var bodyRef = caseDir.ref("reportBody");
    var keyRef = caseDir.ref("privateKey");
    String id = caseDir.string("id");
    String issuer = caseDir.string("issuer");
    Instant validFrom = time(caseDir.string("validFrom"), "validFrom");
    String until = caseDir.optionalString("validUntil");
    Instant validUntil = until == null ? null : time(until, "validUntil");
    String kid = caseDir.string("kid");

    Validation<FitnessReport> body =
        FitnessReport.read(caseDir.bytes(bodyRef, CaseDirectory.pointer("reportBody")));
    if (!body.isValid()) {
      throw CaseException.of(
          CaseDirectory.pointer("reportBody") + " is not a valid report body", body.violations());
    }
    SoftwareSigner signer;
    try {
      signer =
          SoftwareSigner.fromJwk(
              new String(
                  caseDir.bytes(keyRef, CaseDirectory.pointer("privateKey")),
                  StandardCharsets.UTF_8));
    } catch (IllegalArgumentException e) {
      throw new CaseException(
          CaseDirectory.pointer("privateKey") + " is not a private P-256 JWK: " + e.getMessage());
    }
    Validation<IssuedReport> issued;
    try {
      issued = ReportIssuer.issue(body.value(), id, issuer, validFrom, validUntil, signer, kid, id);
    } catch (IllegalArgumentException e) {
      throw new CaseException("the credential cannot be signed: " + e.getMessage());
    }
    if (!issued.isValid()) {
      throw CaseException.of("the credential fields are invalid", issued.violations());
    }
    return issued.value().jws();
  }

  private static Instant time(String text, String name) {
    Validation<Instant> time = Timestamps.parse(text, CaseDirectory.pointer(name));
    if (!time.isValid()) {
      throw CaseException.of(
          CaseDirectory.pointer(name) + " is not a timestamp", time.violations());
    }
    return time.value();
  }
}
