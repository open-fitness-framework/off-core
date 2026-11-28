package org.openfitnessframework.off.core.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.definition.DefinitionFixtures.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;

class SupportedDefinitionsTest {

  /** A plug-in that declares a given reference and finds nothing. */
  static DefinitionPlugin declaring(ArtifactRef ref) {
    return new DefinitionPlugin() {
      @Override
      public ArtifactRef definition() {
        return ref;
      }

      @Override
      public List<Violation> checkRecord(
          AssertionRecord record, AssertionDefinition definition, ReportContext context) {
        return List.of();
      }
    };
  }

  @Test
  @DisplayName("§7.1 AC-1: entries with plug-in or generic only build an immutable set")
  void buildsSet() {
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(
            List.of(
                generic(conformity()),
                plugged(completeness(), new HeightCompletenessPlugin(ref(completeness())))));
    assertThat(result.isValid()).isTrue();
    SupportedDefinitions set = result.value();
    assertThat(set.supported()).hasSize(2);
    assertThat(set.find(ref(conformity())).orElseThrow().definition().name())
        .isEqualTo("Schema conformity");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> set.supported().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("EC-1: an empty list gives a valid, empty set; every definition is unsupported")
  void emptySet() {
    SupportedDefinitions set = SupportedDefinitions.build(List.of()).value();
    assertThat(set.supported()).isEmpty();
    assertThat(set.isSupported(ref(conformity()))).isFalse();
  }

  @Test
  @DisplayName(
      "§7.1 AC-2: definition id differing from the ArtifactRef id → DEFINITION_ID_MISMATCH")
  void idMismatch() {
    JsonObject definition = conformity();
    ArtifactRef other =
        new ArtifactRef("https://defs.example.org/other", Digests.sha256(bytes(definition)));
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(List.of(DefinitionEntry.genericOnly(other, bytes(definition))));
    assertThat(codes(result)).containsExactly("DEFINITION_ID_MISMATCH /0/id");
  }

  @Test
  @DisplayName("§4.3 AC-2: bytes not matching the ArtifactRef digest → DIGEST_MISMATCH")
  void digestMismatch() {
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(
            List.of(DefinitionEntry.genericOnly(ref(conformity()), bytes(completeness()))));
    assertThat(codes(result)).containsExactly("DIGEST_MISMATCH /0");
  }

  @Test
  @DisplayName("§7.1 AC-2: bytes that are not a valid AssertionDefinition → PROJ-15 violations")
  void invalidDefinition() {
    JsonObject broken = (JsonObject) without(conformity(), "/interpretation");
    byte[] notJson = "{".getBytes(StandardCharsets.UTF_8);
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(
            List.of(
                DefinitionEntry.genericOnly(
                    new ArtifactRef(CONFORMITY_ID, Digests.sha256(bytes(broken))), bytes(broken)),
                DefinitionEntry.genericOnly(
                    new ArtifactRef(CONFORMITY_ID, Digests.sha256(notJson)), notJson)));
    assertThat(codes(result)).containsExactly("MISSING_MEMBER /0", "JSON_SYNTAX /1");
    assertThat(result.violations().get(1).sourcePosition()).isPresent();
  }

  @Test
  @DisplayName("AC-3: the same ArtifactRef in two entries → DUPLICATE_ENTRY at the second")
  void duplicate() {
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(List.of(generic(conformity()), generic(conformity())));
    assertThat(codes(result)).containsExactly("DUPLICATE_ENTRY /1");
  }

  @Test
  @DisplayName("AC-3: a plug-in declaring another ArtifactRef → PLUGIN_MISMATCH")
  void pluginMismatch() {
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(List.of(plugged(conformity(), declaring(ref(completeness())))));
    assertThat(codes(result)).containsExactly("PLUGIN_MISMATCH /0");
  }

  @Test
  @DisplayName("AC-3: a plug-in whose definition() throws → PLUGIN_MISMATCH, nothing escapes")
  void pluginDefinitionThrows() {
    DefinitionPlugin plugin =
        new DefinitionPlugin() {
          @Override
          public ArtifactRef definition() {
            throw new IllegalStateException("boom");
          }

          @Override
          public List<Violation> checkRecord(
              AssertionRecord record, AssertionDefinition definition, ReportContext context) {
            return List.of();
          }
        };
    assertThat(codes(SupportedDefinitions.build(List.of(plugged(conformity(), plugin)))))
        .containsExactly("PLUGIN_MISMATCH /0");
  }

  @Test
  @DisplayName("AC-3: an entry with neither plug-in nor generic only, or with both → INVALID_VALUE")
  void neitherOrBoth() {
    ArtifactRef ref = ref(conformity());
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(
            List.of(
                DefinitionEntry.of(ref, bytes(conformity()), null, false),
                DefinitionEntry.of(
                    ref(length()), bytes(length()), declaring(ref(length())), true)));
    assertThat(codes(result)).containsExactly("INVALID_VALUE /0", "INVALID_VALUE /1");
  }

  @Test
  @DisplayName("§7.1 AC-4 / EC-6: a remote $ref in parameterSchema → UNRESOLVABLE_SCHEMA_REFERENCE")
  void remoteRef() {
    JsonObject definition =
        (JsonObject)
            with(
                conformity(),
                "/parameterSchema/properties/schema",
                "{\"$ref\": \"https://schemas.example.org/never-loaded.json\"}");
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(List.of(generic(definition)));
    assertThat(codes(result))
        .containsExactly("UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/schema/$ref");
  }

  @Test
  @DisplayName(
      "§7.1 AC-4: relative, urn, missing local pointer and unknown anchor are unresolvable")
  void otherUnresolvableRefs() {
    JsonObject definition =
        (JsonObject)
            with(
                conformity(),
                "/parameterSchema",
                "{\"$schema\": \"http://json-schema.org/draft-07/schema#\","
                    + " \"properties\": {\"a\": {\"$ref\": \"other.json\"},"
                    + " \"b\": {\"$ref\": \"urn:x:y\"}, \"c\": {\"$ref\": \"#/$defs/missing\"},"
                    + " \"d\": {\"$dynamicRef\": \"#nope\"}, \"e\": {\"$ref\": \"#%ZZ\"},"
                    + " \"f\": {\"$ref\": \"#%2\"}}}");
    assertThat(codes(SupportedDefinitions.build(List.of(generic(definition)))))
        .containsExactly(
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/$schema",
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/a/$ref",
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/b/$ref",
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/c/$ref",
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/d/$dynamicRef",
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/e/$ref",
            "UNRESOLVABLE_SCHEMA_REFERENCE /0/parameterSchema/properties/f/$ref");
  }

  @Test
  @DisplayName(
      "§7.1 EC-6: local $ref, anchors, percent-encoded pointers and data keywords are valid")
  void localRefs() {
    JsonObject definition =
        (JsonObject)
            with(
                conformity(),
                "/parameterSchema",
                "{\"$schema\": \"https://json-schema.org/draft/2020-12/schema\","
                    + " \"$defs\": {\"x\": {\"type\": \"string\"}, \"a b\": {\"$anchor\": \"ab\"},"
                    + " \"tree\": {\"$dynamicAnchor\": \"node\", \"type\": \"object\"}},"
                    + " \"properties\": {\"a\": {\"$ref\": \"#/$defs/x\"},"
                    + " \"b\": {\"$ref\": \"#ab\"}, \"c\": {\"$ref\": \"#/$defs/a%20b\"},"
                    + " \"d\": {\"$ref\": \"#\"}, \"e\": {\"$dynamicRef\": \"#node\"},"
                    + " \"f\": {\"allOf\": [{\"$ref\": \"#/$defs/x\"}], \"not\": {\"type\": \"null\"}},"
                    + " \"g\": {\"const\": {\"$ref\": \"https://data.example.org/not-a-ref\"},"
                    + " \"examples\": [{\"$ref\": \"https://x.example.org\"}]}}}");
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.build(List.of(generic(definition)));
    assertThat(result.violations()).isEmpty();
  }

  @Test
  @DisplayName("§7.1 AC-4: no remote resource is loaded when building or checking")
  void noRemoteLoading() {
    // a schema whose only $id is remote stays offline: its local refs resolve inside the document
    JsonObject definition =
        (JsonObject)
            with(
                conformity(),
                "/parameterSchema",
                "{\"$id\": \"https://unreachable.invalid/schema.json\", \"type\": \"object\","
                    + " \"properties\": {\"schema\": {\"$ref\": \"#/$defs/r\"}},"
                    + " \"$defs\": {\"r\": {\"type\": \"object\"}}}");
    SupportedDefinitions set = set(generic(definition));
    JsonObject record =
        (JsonObject) with(conformityRecord(), "/definition", ref(definition).toJson());
    assertThat(set.checkRecord(record(record), context()))
        .isInstanceOf(RecordCheck.Consistent.class);
    JsonObject bad = (JsonObject) with(record, "/parameters/schema", "\"text\"");
    assertThat(codes(set.checkRecord(record(bad), context())))
        .containsExactly("SCHEMA_VIOLATION /parameters/schema");
  }

  @Test
  @DisplayName("§4.3 AC-5: supported only for an exact id and digest match")
  void exactMatch() {
    SupportedDefinitions set = set(generic(conformity()));
    ArtifactRef ref = ref(conformity());
    assertThat(set.isSupported(ref)).isTrue();
    assertThat(set.isSupported(new ArtifactRef(ref.id(), Digests.sha256(new byte[] {1}))))
        .isFalse();
    assertThat(
            set.isSupported(
                new ArtifactRef(
                    "https://defs.example.org/off/schema-conformity/2.0", ref.digest())))
        .isFalse();
    assertThat(set.find(new ArtifactRef(ref.id(), Digests.sha256(new byte[] {1})))).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-6: supported definitions are listed by id, then digest, marked plug-in or generic")
  void listing() {
    JsonObject completeness2 = (JsonObject) with(completeness(), "/name", "\"Other bytes\"");
    SupportedDefinitions set =
        set(
            generic(length()),
            plugged(completeness(), new HeightCompletenessPlugin(ref(completeness()))),
            generic(conformity()),
            generic(completeness2));
    List<SupportedDefinition> listed = set.supported();
    assertThat(listed.stream().map(d -> d.ref().id()))
        .containsExactly(COMPLETENESS_ID, COMPLETENESS_ID, LENGTH_ID, CONFORMITY_ID);
    assertThat(listed.get(0).ref().digest().value())
        .isLessThan(listed.get(1).ref().digest().value());
    SupportedDefinition plugged = set.find(ref(completeness())).orElseThrow();
    assertThat(plugged.isGenericOnly()).isFalse();
    assertThat(plugged.plugin()).isPresent();
    assertThat(plugged.toString()).contains("plug-in");
    assertThat(set.find(ref(length())).orElseThrow().isGenericOnly()).isTrue();
    assertThat(set.find(ref(length())).orElseThrow().toString()).contains("generic only");
  }

  @Test
  @DisplayName("§4.3 AC-7: the resolver convenience builds the set from verified resolution")
  void resolves() {
    InMemoryResolver resolver =
        InMemoryResolver.builder()
            .add(CONFORMITY_ID, bytes(conformity()))
            .add(COMPLETENESS_ID, bytes(completeness()))
            .build();
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.resolve(
            VerifiedResolution.of(resolver),
            List.of(
                DefinitionDeclaration.genericOnly(ref(conformity())),
                DefinitionDeclaration.withPlugin(
                    ref(completeness()), new HeightCompletenessPlugin(ref(completeness())))));
    assertThat(result.isValid()).isTrue();
    assertThat(result.value().supported()).hasSize(2);
  }

  @Test
  @DisplayName("§4.3 AC-7: NOT_FOUND, DIGEST_MISMATCH and RESOURCE_LIMIT per entry")
  void resolveFailures() {
    ArtifactRef conformityRef = ref(conformity());
    ArtifactRef lengthRef = ref(length());
    ArtifactRef completenessRef = ref(completeness());
    ArtifactResolver resolver =
        ref -> {
          if (ref.equals(lengthRef)) {
            return ArtifactResolver.Lookup.found(new ByteArrayInputStream(bytes(conformity())));
          }
          if (ref.equals(completenessRef)) {
            return ArtifactResolver.Lookup.found(new ByteArrayInputStream(new byte[100_000]));
          }
          return ArtifactResolver.Lookup.missing("nothing here");
        };
    Validation<SupportedDefinitions> result =
        SupportedDefinitions.resolve(
            VerifiedResolution.of(resolver).withMaxBytes(50_000),
            List.of(
                DefinitionDeclaration.genericOnly(conformityRef),
                DefinitionDeclaration.genericOnly(lengthRef),
                DefinitionDeclaration.of(completenessRef, null, true)));
    assertThat(codes(result))
        .containsExactly("NOT_FOUND /0", "DIGEST_MISMATCH /1", "RESOURCE_LIMIT /2");
  }

  @Test
  @DisplayName("AC-1: entries and declarations expose their parts; bytes are copied")
  void entryAccessors() {
    byte[] raw = bytes(conformity());
    DefinitionEntry entry = DefinitionEntry.genericOnly(ref(conformity()), raw);
    raw[0] = 'x';
    assertThat(entry.bytes()[0]).isEqualTo((byte) '{');
    assertThat(entry.ref()).isEqualTo(ref(conformity()));
    assertThat(entry.plugin()).isEmpty();
    assertThat(entry.isGenericOnly()).isTrue();
    assertThat(entry.toString()).contains("genericOnly=true");
    DefinitionDeclaration declaration =
        DefinitionDeclaration.withPlugin(ref(length()), declaring(ref(length())));
    assertThat(declaration.ref()).isEqualTo(ref(length()));
    assertThat(declaration.plugin()).isPresent();
    assertThat(declaration.isGenericOnly()).isFalse();
  }
}
