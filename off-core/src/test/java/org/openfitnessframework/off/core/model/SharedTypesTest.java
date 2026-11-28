package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a2Body;
import static org.openfitnessframework.off.core.model.Fixtures.codes;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.json.JsonValue;

class SharedTypesTest {

  private static final String HEX =
      "94cb6a728b545adccb461ebb4f34088002a6dd57160f4e8203c07e1f11ad0df6";

  private static JsonValue binding() {
    return Fixtures.get(a2Body(), "/subject");
  }

  @Test
  @DisplayName("§4.3 AC-12: a sha-256 digest with 64 lowercase hex characters is valid")
  void digestValid() {
    Digest d = Digest.sha256(HEX).value();
    assertThat(d.algorithm()).isEqualTo("sha-256");
    assertThat(d.toJson())
        .isEqualTo(Fixtures.json("{\"algorithm\": \"sha-256\", \"value\": \"" + HEX + "\"}"));
    assertThat(Digest.read(d.toJson()).value()).isEqualTo(d);
  }

  @ParameterizedTest(name = "§4.3 AC-12: digest value {0} is INVALID_DIGEST")
  @ValueSource(
      strings = {
        "94CB6A728B545ADCCB461EBB4F34088002A6DD57160F4E8203C07E1F11AD0DF6",
        "94cb6a728b545adccb461ebb4f34088002a6dd57160f4e8203c07e1f11ad0df",
        "94cb6a728b545adccb461ebb4f34088002a6dd57160f4e8203c07e1f11ad0df60",
        "94cb6a728b545adccb461ebb4f34088002a6dd57160f4e8203c07e1f11ad0dfg",
        ""
      })
  void digestValueInvalid(String value) {
    assertThat(codes(Digest.sha256(value))).containsExactly(v(INVALID_DIGEST, "/value"));
  }

  @ParameterizedTest(name = "§4.3 AC-12: digest algorithm {0} is INVALID_DIGEST")
  @ValueSource(strings = {"SHA-256", "sha256", "sha-512", "sha-1"})
  void digestAlgorithmInvalid(String algorithm) {
    assertThat(codes(Digest.of(algorithm, HEX))).containsExactly(v(INVALID_DIGEST, "/algorithm"));
  }

  @Test
  @DisplayName("§4.3 AC-7 AC-8 AC-9: digest members")
  void digestMembers() {
    assertThat(codes(Digest.of(null, HEX))).containsExactly(v(MISSING_MEMBER, ""));
    assertThat(codes(Digest.read(Fixtures.json("{\"algorithm\": \"sha-256\", \"value\": 1}"))))
        .containsExactly(v(WRONG_JSON_TYPE, "/value"));
    assertThat(
            codes(
                Digest.read(
                    Fixtures.json(
                        "{\"algorithm\": \"sha-256\", \"value\": \"" + HEX + "\", \"x\": 1}"))))
        .containsExactly(v(UNKNOWN_MEMBER, "/x"));
    assertThat(codes(Digest.read(Fixtures.json("[]")))).containsExactly(v(WRONG_JSON_TYPE, ""));
    assertThatThrownBy(() -> new Digest("sha-256", "00"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.3 AC-12: an ArtifactRef has exactly an absolute URI id and a digest")
  void artifactRef() {
    Digest d = Digest.sha256(HEX).value();
    ArtifactRef ref = ArtifactRef.of("https://defs.example.org/x", d).value();
    assertThat(ArtifactRef.read(ref.toJson()).value()).isEqualTo(ref);
    assertThat(codes(ArtifactRef.of("x", d))).containsExactly(v(INVALID_URI, "/id"));
    assertThat(codes(ArtifactRef.of("urn:x:1", null))).containsExactly(v(MISSING_MEMBER, ""));
    assertThat(codes(ArtifactRef.read(with(ref.toJson(), "/name", "\"n\""))))
        .containsExactly(v(UNKNOWN_MEMBER, "/name"));
    assertThat(codes(ArtifactRef.read(with(ref.toJson(), "/digest/value", "\"A\""))))
        .containsExactly(v(INVALID_DIGEST, "/digest/value"));
  }

  @Test
  @DisplayName("§4.4 AC-13: asset binding members")
  void assetBinding() {
    AssetBinding b = AssetBinding.read(binding()).value();
    assertThat(b.digestKind()).isEqualTo(DigestKind.CONTENT);
    assertThat(b.toJson()).isEqualTo(binding());
    assertThat(codes(AssetBinding.read(with(binding(), "/digestKind", "\"manifest\"")))).isEmpty();
    assertThat(codes(AssetBinding.read(with(binding(), "/digestKind", "\"Content\""))))
        .containsExactly(v(INVALID_ENUM_VALUE, "/digestKind"));
    assertThat(codes(AssetBinding.read(with(binding(), "/digestKind", "1"))))
        .containsExactly(v(WRONG_JSON_TYPE, "/digestKind"));
    for (String name : new String[] {"assetId", "representationId", "snapshotId"}) {
      assertThat(codes(AssetBinding.read(with(binding(), "/" + name, "\"latest\""))))
          .containsExactly(v(INVALID_URI, "/" + name));
      assertThat(codes(AssetBinding.read(without(binding(), "/" + name))))
          .containsExactly(v(MISSING_MEMBER, ""));
    }
    assertThat(codes(AssetBinding.read(with(binding(), "/version", "\"1\""))))
        .containsExactly(v(UNKNOWN_MEMBER, "/version"));
  }

  @Test
  @DisplayName("§4.4 AC-3: the asset binding builder runs the reading checks")
  void assetBindingBuilder() {
    AssetBinding b = AssetBinding.read(binding()).value();
    AssetBinding.Builder builder =
        AssetBinding.builder()
            .assetId(b.assetId())
            .representationId(b.representationId())
            .snapshotId(b.snapshotId())
            .digestKind(b.digestKind())
            .digest(b.digest());
    assertThat(builder.build().value()).isEqualTo(b);
    assertThat(codes(builder.snapshotId("v1").digest(null).build()))
        .containsExactly(v(MISSING_MEMBER, ""), v(INVALID_URI, "/snapshotId"));
  }

  @Test
  @DisplayName("§4.5 AC-14: whole scope and complete coverage; other members are UNKNOWN_MEMBER")
  void scopeAndCoverage() {
    assertThat(Scope.read(Fixtures.json("{\"kind\": \"whole\"}")).value()).isEqualTo(Scope.WHOLE);
    assertThat(Coverage.read(Fixtures.json("{\"kind\": \"complete\"}")).value())
        .isEqualTo(Coverage.COMPLETE);
    assertThat(Scope.WHOLE.toJson()).isEqualTo(Fixtures.json("{\"kind\": \"whole\"}"));
    assertThat(Coverage.COMPLETE.toJson()).isEqualTo(Fixtures.json("{\"kind\": \"complete\"}"));
    assertThat(codes(Scope.read(Fixtures.json("{\"kind\": \"whole\", \"selector\": {}}"))))
        .containsExactly(v(UNKNOWN_MEMBER, "/selector"));
    assertThat(codes(Coverage.read(Fixtures.json("{\"kind\": \"complete\", \"x\": 1}"))))
        .containsExactly(v(UNKNOWN_MEMBER, "/x"));
    assertThat(codes(Scope.read(Fixtures.json("{\"kind\": \"Whole\"}"))))
        .containsExactly(v(INVALID_ENUM_VALUE, "/kind"));
    assertThat(codes(Coverage.read(Fixtures.json("{\"kind\": \"partial\"}"))))
        .containsExactly(v(INVALID_ENUM_VALUE, "/kind"));
    assertThat(codes(Scope.read(Fixtures.json("{}")))).containsExactly(v(MISSING_MEMBER, ""));
    assertThat(codes(Coverage.read(Fixtures.json("{\"kind\": null}"))))
        .containsExactly(v(WRONG_JSON_TYPE, "/kind"));
    assertThat(codes(Scope.read(Fixtures.json("\"whole\""))))
        .containsExactly(v(WRONG_JSON_TYPE, ""));
    assertThat(codes(Scope.read(Fixtures.json("{\"kind\": \"selection\"}"))))
        .containsExactly(v(UNDECLARED_EXTENSION, "/kind"));
    assertThat(codes(Coverage.read(Fixtures.json("{\"kind\": \"sampled\"}"))))
        .containsExactly(v(UNDECLARED_EXTENSION, "/kind"));
  }

  @Test
  @DisplayName("§6.3 enums: specification names are exact")
  void enums() {
    assertThat(Outcome.fromSpecName("earl:cantTell")).contains(Outcome.CANT_TELL);
    assertThat(Outcome.fromSpecName("earl:canttell")).isEmpty();
    assertThat(ExecutionStatus.NOT_EXECUTED.specName()).isEqualTo("notExecuted");
    assertThat(AssessmentMode.SEMI_AUTO.specName()).isEqualTo("earl:semiAuto");
    assertThat(EvidenceRole.fromSpecName("method")).contains(EvidenceRole.METHOD);
    assertThat(ResultReason.fromSpecName("INCONCLUSIVE")).contains(ResultReason.INCONCLUSIVE);
    assertThat(ScopeKind.fromSpecName("whole")).contains(ScopeKind.WHOLE);
    assertThat(CoverageKind.fromSpecName("sampled")).isEmpty();
    assertThat(DigestKind.fromSpecName("manifest")).contains(DigestKind.MANIFEST);
    assertThat(RecordKind.fromSpecName("test")).contains(RecordKind.TEST);
    assertThat(Extensions.E3)
        .isEqualTo("https://www.open-fitness-framework.org/spec/0.3/extensions/E3");
    assertThat(Extensions.E5).endsWith("/extensions/E5");
  }
}
