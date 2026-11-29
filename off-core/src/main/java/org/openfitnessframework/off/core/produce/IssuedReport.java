package org.openfitnessframework.off.core.produce;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

/**
 * A signed report issued by {@link ReportIssuer} (OFF 0.3 §6.1, §8.1): the credential, the JWS
 * bytes to publish and the {@link ArtifactRef} that pins them.
 *
 * <p>Immutable; the JWS bytes are copied out.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
 */
public final class IssuedReport {

  private final FitnessReportCredential credential;
  private final byte[] jws;
  private final ArtifactRef ref;

  IssuedReport(FitnessReportCredential credential, byte[] jws, ArtifactRef ref) {
    this.credential = Objects.requireNonNull(credential, "credential");
    this.jws = jws.clone();
    this.ref = Objects.requireNonNull(ref, "ref");
  }

  /**
   * Returns the signed credential (the JWS payload).
   *
   * @return the credential
   */
  public FitnessReportCredential credential() {
    return credential;
  }

  /**
   * Returns a copy of the JWS Compact Serialization bytes (ASCII).
   *
   * @return the JWS bytes
   */
  public byte[] jws() {
    return jws.clone();
  }

  /**
   * Returns the reference to the JWS: the retrieval {@code id} and the SHA-256 of the JWS bytes.
   *
   * @return the reference
   */
  public ArtifactRef ref() {
    return ref;
  }

  /**
   * Returns the JWS bytes with their retrieval {@code id}, e.g. for {@link RequestAssembler}.
   *
   * @return the artifact bytes
   */
  public ArtifactBytes artifact() {
    return ArtifactBytes.of(ref.id(), jws);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof IssuedReport r
        && credential.equals(r.credential)
        && ref.equals(r.ref)
        && Arrays.equals(jws, r.jws);
  }

  @Override
  public int hashCode() {
    return Objects.hash(credential, ref, Arrays.hashCode(jws));
  }

  @Override
  public String toString() {
    return "IssuedReport[ref=" + ref + ", jws=" + new String(jws, StandardCharsets.US_ASCII) + "]";
  }
}
