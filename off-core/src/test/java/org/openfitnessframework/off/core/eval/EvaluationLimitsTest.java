package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;

/** {@link EvaluationLimits} (§10.1, AC-2). */
class EvaluationLimitsTest {

  @Test
  @DisplayName("§10.1 AC-2: the defaults are 16 MiB per artifact, 10,000 reports, 256 MiB total")
  void defaults() {
    EvaluationLimits d = EvaluationLimits.DEFAULTS;
    assertThat(d.documentLimits()).isEqualTo(JsonLimits.DEFAULTS);
    assertThat(d.maxArtifactBytes()).isEqualTo(16 * 1024 * 1024);
    assertThat(d.maxReportResources()).isEqualTo(10_000);
    assertThat(d.maxTotalResolvedBytes()).isEqualTo(256L * 1024 * 1024);
  }

  @Test
  @DisplayName("§10.1 AC-2: with-methods return copies; the defaults stay unchanged")
  void copies() {
    EvaluationLimits l =
        EvaluationLimits.DEFAULTS
            .withDocumentLimits(JsonLimits.DEFAULTS.withMaxDepth(5))
            .withMaxArtifactBytes(10)
            .withMaxReportResources(3)
            .withMaxTotalResolvedBytes(100);
    assertThat(l).isEqualTo(new EvaluationLimits(JsonLimits.DEFAULTS.withMaxDepth(5), 10, 3, 100));
    assertThat(EvaluationLimits.DEFAULTS.maxArtifactBytes()).isEqualTo(16 * 1024 * 1024);
    assertThat(EvaluationLimits.DEFAULTS.withMaxArtifactBytes(0).maxArtifactBytes()).isZero();
    assertThat(
            EvaluationLimits.DEFAULTS
                .withMaxArtifactBytes(VerifiedResolution.MAX_LIMIT)
                .maxArtifactBytes())
        .isEqualTo(VerifiedResolution.MAX_LIMIT);
  }

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName("§10.1 AC-2: limits out of range are programming errors")
  void outOfRange() {
    EvaluationLimits d = EvaluationLimits.DEFAULTS;
    assertThatThrownBy(() -> d.withMaxArtifactBytes(-1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> d.withMaxArtifactBytes(VerifiedResolution.MAX_LIMIT + 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> d.withMaxReportResources(-1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> d.withMaxTotalResolvedBytes(-1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new EvaluationLimits(null, 1, 1, 1))
        .isInstanceOf(NullPointerException.class);
  }
}
