package org.openfitnessframework.off.core.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.InMemoryKeyLookup;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AssertionRecord;

/** The gate's report shapes follow PROJ-18 "Test sets" (checked quickly, without a fresh JVM). */
class GateSetsTest {

  private static SoftwareSigner signer() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    return SoftwareSigner.fromPkcs8(generator.generateKeyPair().getPrivate().getEncoded());
  }

  private static VerifiedReport verify(GateSets.Shape shape, SoftwareSigner signer) {
    byte[] jws = GateSets.report(shape, 3, signer);
    assertThat(jws.length).isBetween(GateSets.JWS_BYTES - 3, GateSets.JWS_BYTES);
    Validation<VerifiedReport> report =
        ReportVerifier.verify(
            jws,
            InMemoryKeyLookup.builder()
                .add(GateSets.ISSUER, GateSets.KID, signer.p256PublicKey())
                .build());
    assertThat(report.violations()).isEmpty();
    return report.value();
  }

  private static int size(JsonValue value) {
    return Jcs.write(value).value().length;
  }

  @Test
  @DisplayName("Shape L: 20 records, all used, details one array of objects of at most 100 bytes")
  void large() throws Exception {
    VerifiedReport report = verify(GateSets.Shape.L, signer());
    List<AssertionRecord> records = report.credential().offReport().assertions();
    assertThat(records).hasSize(20);
    for (int i = 0; i < records.size(); i++) {
      AssertionRecord r = records.get(i);
      assertThat(r.definition()).isEqualTo(GateSets.definitionRef(i % GateSets.REQUIREMENTS));
      JsonObject details = java.util.Objects.requireNonNull(r.details());
      assertThat(details.members()).hasSize(1);
      JsonArray items = (JsonArray) details.members().values().iterator().next();
      assertThat(items.elements()).hasSizeGreaterThan(1000);
      assertThat(items.elements())
          .allMatch(e -> size(e) <= 100 && e instanceof JsonObject o && o.members().size() == 2);
    }
  }

  @Test
  @DisplayName("Shape M: records of at most 1,100 bytes, every tenth used, about 11,000")
  void many() throws Exception {
    VerifiedReport report = verify(GateSets.Shape.M, signer());
    List<AssertionRecord> records = report.credential().offReport().assertions();
    assertThat(records.size()).isBetween(10_500, 12_000);
    for (int i = 0; i < records.size(); i++) {
      AssertionRecord r = records.get(i);
      assertThat(size(r.toJson())).isLessThanOrEqualTo(1_100);
      assertThat(size(r.parameters())).isLessThanOrEqualTo(100);
      assertThat(size(java.util.Objects.requireNonNull(r.details()))).isLessThanOrEqualTo(300);
      boolean used = r.definition().id().startsWith("https://defs.example.org/gate/d");
      assertThat(used).isEqualTo(i % 10 == 0);
    }
    assertThat(new String(report.payloadBytes(), StandardCharsets.UTF_8)).startsWith("{");
  }

  @Test
  @DisplayName("The plug-in reads every value of the details")
  void readerReadsDetails() throws Exception {
    VerifiedReport report = verify(GateSets.Shape.M, signer());
    GateSets.Reader reader = new GateSets.Reader(GateSets.definitionRef(0));
    AssertionRecord first = report.credential().offReport().assertions().getFirst();
    @SuppressWarnings("NullAway")
    List<?> problems = reader.checkRecord(first, null, null);
    assertThat(problems).isEmpty();
    assertThat(reader.seen()).isEqualTo(2);
    assertThat(GateSets.definitions().isSupported(GateSets.definitionRef(9))).isTrue();
  }
}
