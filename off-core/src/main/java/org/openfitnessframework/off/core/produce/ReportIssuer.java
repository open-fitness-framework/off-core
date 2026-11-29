package org.openfitnessframework.off.core.produce;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.jose.ReportSigner;
import org.openfitnessframework.off.core.jose.Signer;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.value.Uris;

/**
 * Issues a signed fitness report in one call (OFF 0.3 §6.1, §8.1): builds the credential (PROJ-4),
 * signs it as ES256 JWS (PROJ-6, JCS header and payload) and pins the JWS bytes with SHA-256
 * (PROJ-5).
 *
 * <p>Stateless; thread-safe if the {@link Signer} is.
 *
 * @see ReportSigner
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.1, §8.1</a>
 */
public final class ReportIssuer {

  private ReportIssuer() {}

  /**
   * Builds, signs and pins a report credential.
   *
   * <p>If the credential cannot be built, its violations are returned (pointers relative to the
   * credential, codes of {@link FitnessReportCredential.Builder#build()}, e.g. {@code
   * HTTPS_REQUIRED}, {@code VALIDITY_ORDER}, {@code INVALID_TIMESTAMP}) and the signer is not
   * called.
   *
   * @param body the report body ({@code credentialSubject.offReport})
   * @param id the report {@code id}, an HTTPS URI without fragment
   * @param issuer the issuer, an HTTPS URI
   * @param validFrom the inclusive start of validity
   * @param validUntil the optional exclusive end of validity, {@code null} for absent
   * @param signer the signer
   * @param kid the key ID for the protected header, an HTTPS URI
   * @param retrievalId the {@code id} under which the JWS is published, an absolute URI
   * @return the issued report, or the violations of building the credential
   * @throws IllegalArgumentException if {@code retrievalId} is not an absolute URI or {@code kid}
   *     is not an HTTPS URI (the signer is not called)
   * @throws IllegalStateException if the signer fails the PROJ-6 self-check (no P-256 key, or a
   *     signature that does not verify with its own key)
   */
  public static Validation<IssuedReport> issue(
      FitnessReport body,
      String id,
      String issuer,
      Instant validFrom,
      @Nullable Instant validUntil,
      Signer signer,
      String kid,
      String retrievalId) {
    Objects.requireNonNull(body, "body");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(issuer, "issuer");
    Objects.requireNonNull(validFrom, "validFrom");
    Objects.requireNonNull(signer, "signer");
    Objects.requireNonNull(kid, "kid");
    Objects.requireNonNull(retrievalId, "retrievalId");
    if (!Uris.isAbsolute(retrievalId)) {
      throw new IllegalArgumentException("retrievalId is not an absolute URI: " + retrievalId);
    }
    Validation<FitnessReportCredential> credential =
        FitnessReportCredential.builder()
            .id(id)
            .issuer(issuer)
            .validFrom(validFrom)
            .validUntil(validUntil)
            .offReport(body)
            .build();
    if (!credential.isValid()) {
      return Validation.invalid(credential.violations());
    }
    byte[] jws = ReportSigner.sign(credential.value(), kid, signer);
    ArtifactRef ref = new ArtifactRef(retrievalId, Digests.sha256(jws));
    return Validation.valid(new IssuedReport(credential.value(), jws, ref));
  }
}
