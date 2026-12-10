package org.openfitnessframework.off.core.eval;

import java.util.Objects;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;

/**
 * All limits of one evaluation (OFF 0.3 §4.1, §10.1). Immutable.
 *
 * <p>Limits come only from this object, never from files, environment variables or system
 * properties. The defaults ({@link #DEFAULTS}) are:
 *
 * <ul>
 *   <li>{@code documentLimits}: {@link JsonLimits#DEFAULTS} (16 MiB per document, depth 64, …), for
 *       the request bytes, the profile, the policy and each report JWS;
 *   <li>{@code maxArtifactBytes}: {@value #DEFAULT_MAX_ARTIFACT_BYTES} (16 MiB) per resolved
 *       artifact;
 *   <li>{@code maxReportResources}: {@value #DEFAULT_MAX_REPORT_RESOURCES} entries of {@code
 *       reportResources};
 *   <li>{@code maxTotalResolvedBytes}: {@value #DEFAULT_MAX_TOTAL_RESOLVED_BYTES} (256 MiB) of
 *       verified bytes over all resolved artifacts (profile, policy, every distinct report).
 * </ul>
 *
 * <p><b>Memory per evaluation (measured, not a guarantee).</b> The heap an evaluation needs depends
 * on the shape of the reports. The PROJ-20 measurement run measured the smallest heap (in steps of
 * 32 MiB, plus 600 MiB) at which one evaluation of 253.3 MiB of resolved bytes completes in a fresh
 * JVM with the JDK's default garbage collector, the caller's copy of the resolved bytes in an
 * {@code InMemoryResolver} included, and states it as the ratio (smallest heap − resolved bytes) /
 * resolved bytes:
 *
 * <ul>
 *   <li>shape L, every record used (set L100): 16 reports of 20 records each, whose {@code details}
 *       hold one large array of small objects; smallest heap 600 MiB, ratio <b>1.37</b>;
 *   <li>shape M, every tenth record used (set M10): 16 reports of about 11,000 small records each
 *       (at most 1,100 bytes of JSON), the other nine of ten unused by the profile; smallest heap
 *       416 MiB, ratio <b>0.64</b>.
 * </ul>
 *
 * <p>These are measurements of off-core 0.3.0-SNAPSHOT on Java 21 (2026-12-10), not a bound that
 * off-core promises; other report shapes, JVMs or garbage collectors need other heaps. In
 * particular, reports made only of small used records (set M100) can need more: their trace entries
 * are kept for the decision. Size a container with headroom, and use the workflow "Memory
 * measurement" ({@code docs/operations.md}) for current numbers of all seven sets.
 *
 * @param documentLimits the PROJ-3 limits for reading each document
 * @param maxArtifactBytes the largest accepted artifact, 0 … {@link VerifiedResolution#MAX_LIMIT}
 * @param maxReportResources the largest accepted number of {@code reportResources}, at least 0
 * @param maxTotalResolvedBytes the largest accepted total of resolved bytes, at least 0
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1</a>
 */
public record EvaluationLimits(
    JsonLimits documentLimits,
    int maxArtifactBytes,
    int maxReportResources,
    long maxTotalResolvedBytes) {

  /** The default per-artifact limit: 16 MiB. */
  public static final int DEFAULT_MAX_ARTIFACT_BYTES = VerifiedResolution.DEFAULT_MAX_BYTES;

  /** The default maximum number of {@code reportResources}: 10,000. */
  public static final int DEFAULT_MAX_REPORT_RESOURCES = 10_000;

  /** The default maximum total of resolved bytes: 256 MiB. */
  public static final long DEFAULT_MAX_TOTAL_RESOLVED_BYTES = 256L * 1024 * 1024;

  /** The default limits. */
  public static final EvaluationLimits DEFAULTS =
      new EvaluationLimits(
          JsonLimits.DEFAULTS,
          DEFAULT_MAX_ARTIFACT_BYTES,
          DEFAULT_MAX_REPORT_RESOURCES,
          DEFAULT_MAX_TOTAL_RESOLVED_BYTES);

  /**
   * Creates limits.
   *
   * @throws IllegalArgumentException if a limit is out of range
   */
  public EvaluationLimits {
    Objects.requireNonNull(documentLimits, "documentLimits");
    if (maxArtifactBytes < 0 || maxArtifactBytes > VerifiedResolution.MAX_LIMIT) {
      throw new IllegalArgumentException(
          "maxArtifactBytes must be 0 … " + VerifiedResolution.MAX_LIMIT + ": " + maxArtifactBytes);
    }
    if (maxReportResources < 0) {
      throw new IllegalArgumentException("maxReportResources must be >= 0: " + maxReportResources);
    }
    if (maxTotalResolvedBytes < 0) {
      throw new IllegalArgumentException(
          "maxTotalResolvedBytes must be >= 0: " + maxTotalResolvedBytes);
    }
  }

  /**
   * Returns a copy with other document limits.
   *
   * @param value the new limits
   * @return the new evaluation limits
   */
  public EvaluationLimits withDocumentLimits(JsonLimits value) {
    return new EvaluationLimits(value, maxArtifactBytes, maxReportResources, maxTotalResolvedBytes);
  }

  /**
   * Returns a copy with another per-artifact limit.
   *
   * @param value the new limit
   * @return the new evaluation limits
   */
  public EvaluationLimits withMaxArtifactBytes(int value) {
    return new EvaluationLimits(documentLimits, value, maxReportResources, maxTotalResolvedBytes);
  }

  /**
   * Returns a copy with another maximum number of {@code reportResources}.
   *
   * @param value the new limit
   * @return the new evaluation limits
   */
  public EvaluationLimits withMaxReportResources(int value) {
    return new EvaluationLimits(documentLimits, maxArtifactBytes, value, maxTotalResolvedBytes);
  }

  /**
   * Returns a copy with another maximum total of resolved bytes.
   *
   * @param value the new limit
   * @return the new evaluation limits
   */
  public EvaluationLimits withMaxTotalResolvedBytes(long value) {
    return new EvaluationLimits(documentLimits, maxArtifactBytes, maxReportResources, value);
  }
}
