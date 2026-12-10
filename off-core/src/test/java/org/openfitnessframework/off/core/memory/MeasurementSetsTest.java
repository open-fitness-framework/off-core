package org.openfitnessframework.off.core.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.openfitnessframework.off.core.jose.InMemoryKeyLookup;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.model.AssertionRecord;

/**
 * The seven sets of PROJ-20 in small size (200 kB per report instead of 16.6 MB), evaluated in this
 * JVM with the child's code ({@link MeasureMain#run}): each gives its expected decision. No extra
 * JVM is started (AC-11).
 */
class MeasurementSetsTest {

  private static final int SMALL = 200_000;

  @ParameterizedTest
  @EnumSource(MeasurementSet.class)
  @DisplayName("Every set gives its expected decision through the child's evaluation")
  void expectedDecision(MeasurementSet set, @TempDir Path dir) throws Exception {
    long total = GateSets.write(set, dir, SMALL);
    assertThat(total).isGreaterThan(16L * (SMALL - 3));
    assertThat(MeasureMain.combinedCall()).isNotNull();
    assertThat(MeasureMain.run(dir, set)).as("exit code of %s", set).isZero();
  }

  @org.junit.jupiter.api.Test
  @DisplayName("AC-3: another decision than the set's expected one is reported as unexpected")
  void unexpected(@TempDir Path dir) throws Exception {
    GateSets.write(MeasurementSet.L100, dir, SMALL);
    assertThat(MeasureMain.run(dir, MeasurementSet.EXCLUDED)).isEqualTo(2);
    assertThat(MeasureMain.run(dir, MeasurementSet.DUPLICATES)).isEqualTo(2);
  }

  @org.junit.jupiter.api.Test
  @DisplayName("Set content: L10 uses every tenth record, all requirements covered; M100 all used")
  void content() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    SoftwareSigner signer =
        SoftwareSigner.fromPkcs8(generator.generateKeyPair().getPrivate().getEncoded());
    Set<String> used = new HashSet<>();
    for (int n = 0; n < GateSets.REPORTS; n++) {
      var records = records(MeasurementSet.L10, n, signer);
      assertThat(records).hasSize(20);
      for (int r = 0; r < records.size(); r++) {
        boolean isUsed =
            records.get(r).definition().id().startsWith("https://defs.example.org/gate/d");
        assertThat(isUsed).isEqualTo(r % 10 == 0);
        if (isUsed) {
          used.add(records.get(r).definition().id());
        }
      }
    }
    assertThat(used).hasSize(GateSets.REQUIREMENTS);
    assertThat(records(MeasurementSet.M100, 1, signer))
        .allMatch(r -> r.definition().id().startsWith("https://defs.example.org/gate/d"));
  }

  private static java.util.List<AssertionRecord> records(
      MeasurementSet set, int n, SoftwareSigner signer) {
    byte[] jws = GateSets.report(set, n, signer, SMALL);
    VerifiedReport report =
        ReportVerifier.verify(
                jws,
                InMemoryKeyLookup.builder()
                    .add(GateSets.ISSUER, GateSets.KID, signer.p256PublicKey())
                    .build())
            .value();
    return report.credential().offReport().assertions();
  }
}
