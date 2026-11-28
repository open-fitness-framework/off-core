package org.openfitnessframework.off.core.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReport;

/** Definitions, records, profiles and report context for the PROJ-7 tests. */
final class DefinitionFixtures {

  static final String UNITLESS = "http://qudt.org/vocab/unit/UNITLESS";
  static final String KM = "http://qudt.org/vocab/unit/KiloM";
  static final String M = "http://qudt.org/vocab/unit/M";
  static final String COMPLETENESS_ID = "https://defs.example.org/off/attribute-completeness/1.0";
  static final String CONFORMITY_ID = "https://defs.example.org/off/schema-conformity/1.0";
  static final String LENGTH_ID = "https://defs.example.org/off/road-length/1.0";

  private DefinitionFixtures() {}

  /** Parses JSON text. */
  static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  static JsonObject obj(String text) {
    return (JsonObject) json(text);
  }

  /** The §7.3 example definition (height/attribute completeness), as an own fixture. */
  static JsonObject completeness() {
    return obj(
        "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\","
            + " \"id\": \""
            + COMPLETENESS_ID
            + "\", \"version\": \"1.0\", \"kind\": \"measurement\","
            + " \"name\": \"Attribute completeness\","
            + " \"assessedProperty\": \"Share of eligible records with a non-null attribute.\","
            + " \"parameterSchema\": {\"$schema\": \"https://json-schema.org/draft/2020-12/schema\","
            + " \"type\": \"object\", \"required\": [\"attribute\"],"
            + " \"properties\": {\"attribute\": {\"type\": \"string\", \"minLength\": 1}},"
            + " \"additionalProperties\": false},"
            + " \"interpretation\": \"presentRecords / eligibleRecords, truncated downward to 12"
            + " decimal places.\","
            + " \"indeterminateCases\": [\"No eligible records.\"],"
            + " \"valueType\": \"decimal\", \"unit\": \""
            + UNITLESS
            + "\","
            + " \"range\": {\"minimum\": {\"type\": \"decimal\", \"value\": \"0\", \"unit\": \""
            + UNITLESS
            + "\"}, \"maximum\": {\"type\": \"decimal\", \"value\": \"1\", \"unit\": \""
            + UNITLESS
            + "\"}},"
            + " \"requiredDetails\": {\"eligibleRecords\": \"Number of eligible records.\","
            + " \"presentRecords\": \"Number of records with the attribute.\"}}");
  }

  /** A test definition (schema conformity). */
  static JsonObject conformity() {
    return obj(
        "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\","
            + " \"id\": \""
            + CONFORMITY_ID
            + "\", \"version\": \"1.0\", \"kind\": \"test\","
            + " \"name\": \"Schema conformity\","
            + " \"assessedProperty\": \"The snapshot conforms to a schema.\","
            + " \"parameterSchema\": {\"type\": \"object\", \"required\": [\"schema\"],"
            + " \"properties\": {\"schema\": {\"$ref\": \"#/$defs/ref\"}},"
            + " \"$defs\": {\"ref\": {\"type\": \"object\", \"required\": [\"id\", \"digest\"]}}},"
            + " \"interpretation\": \"Passed if every feature validates.\","
            + " \"indeterminateCases\": []}");
  }

  /** An integer measurement definition with only a minimum. */
  static JsonObject length() {
    return obj(
        "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\","
            + " \"id\": \""
            + LENGTH_ID
            + "\", \"version\": \"1.0\", \"kind\": \"measurement\","
            + " \"name\": \"Road length\", \"assessedProperty\": \"Total road length.\","
            + " \"parameterSchema\": {\"type\": \"object\"},"
            + " \"interpretation\": \"Sum of segments.\", \"indeterminateCases\": [],"
            + " \"valueType\": \"integer\", \"unit\": \""
            + KM
            + "\", \"range\": {\"minimum\": {\"type\": \"integer\", \"value\": \"10\", \"unit\":"
            + " \""
            + KM
            + "\"}}}");
  }

  static byte[] bytes(JsonValue tree) {
    return Jcs.write(tree).value();
  }

  static ArtifactRef ref(JsonObject definition) {
    String id =
        ((org.openfitnessframework.off.core.json.JsonString)
                Objects.requireNonNull(definition.members().get("id")))
            .value();
    return new ArtifactRef(id, Digests.sha256(bytes(definition)));
  }

  static DefinitionEntry generic(JsonObject definition) {
    return DefinitionEntry.genericOnly(ref(definition), bytes(definition));
  }

  static DefinitionEntry plugged(JsonObject definition, DefinitionPlugin plugin) {
    return DefinitionEntry.withPlugin(ref(definition), bytes(definition), plugin);
  }

  static SupportedDefinitions set(DefinitionEntry... entries) {
    Validation<SupportedDefinitions> result = SupportedDefinitions.build(List.of(entries));
    if (!result.isValid()) {
      throw new AssertionError(result.violations().toString());
    }
    return result.value();
  }

  /** The completed height-completeness record of Appendix A.2, pinned to the fixture. */
  static JsonObject completenessRecord() {
    return (JsonObject)
        with(
            obj(
                "{\"id\": \"heightCompleteness\", \"kind\": \"measurement\","
                    + " \"definition\": {\"id\": \"x:y\", \"digest\": {\"algorithm\": \"sha-256\","
                    + " \"value\": \"0000000000000000000000000000000000000000000000000000000000000000\"}},"
                    + " \"parameters\": {\"attribute\": \"height\"},"
                    + " \"executionStatus\": \"completed\","
                    + " \"value\": {\"type\": \"decimal\", \"value\": \"0.987\", \"unit\": \""
                    + UNITLESS
                    + "\"},"
                    + " \"details\": {\"eligibleRecords\": \"1000\", \"presentRecords\": \"987\"},"
                    + " \"evidence\": [], \"limitations\": []}"),
            "/definition",
            ref(completeness()).toJson());
  }

  /** A passed test record pinned to the conformity fixture. */
  static JsonObject conformityRecord() {
    return (JsonObject)
        with(
            obj(
                "{\"id\": \"conformity\", \"kind\": \"test\","
                    + " \"definition\": {\"id\": \"x:y\", \"digest\": {\"algorithm\": \"sha-256\","
                    + " \"value\": \"0000000000000000000000000000000000000000000000000000000000000000\"}},"
                    + " \"parameters\": {\"schema\": {\"id\": \"https://schemas.example.org/b\","
                    + " \"digest\": {\"algorithm\": \"sha-256\", \"value\": \"00\"}}},"
                    + " \"result\": {\"outcome\": \"earl:passed\"},"
                    + " \"evidence\": [], \"limitations\": []}"),
            "/definition",
            ref(conformity()).toJson());
  }

  static AssertionRecord record(JsonValue json) {
    Validation<AssertionRecord> result = AssertionRecord.read(json);
    if (!result.isValid()) {
      throw new AssertionError(result.violations().toString());
    }
    return result.value();
  }

  /** A profile with one requirement per given definition (requirement JSON objects). */
  static FitnessProfile profile(JsonObject... requirements) {
    JsonObject base =
        obj(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"FitnessProfile\","
                + " \"id\": \"https://profiles.example.org/p\", \"version\": \"1\", \"name\": \"P\","
                + " \"purpose\": {\"id\": \"https://purposes.example.org/x\", \"description\":"
                + " \"X\"}, \"requirements\": []}");
    JsonValue profile = with(base, "/requirements", new JsonArray(List.of(requirements)));
    Validation<FitnessProfile> result = FitnessProfile.read(profile);
    if (!result.isValid()) {
      throw new AssertionError(result.violations().toString());
    }
    return result.value();
  }

  /** A requirement on a definition with the given parameters and condition. */
  static JsonObject requirement(
      String id, ArtifactRef definition, String parameters, String operator, String expected) {
    return obj(
        "{\"id\": \""
            + id
            + "\", \"description\": \"D\", \"statement\": {\"definition\": "
            + new String(bytes(definition.toJson()), StandardCharsets.UTF_8)
            + ", \"parameters\": "
            + parameters
            + "}, \"condition\": {\"operator\": \""
            + operator
            + "\", \"expected\": "
            + expected
            + "}}");
  }

  /** The report context of Appendix A.2. */
  static ReportContext context() {
    try (InputStream in =
        DefinitionFixtures.class.getResourceAsStream("/spec/a2-report-credential.json")) {
      byte[] bytes = Objects.requireNonNull(in, "a2").readAllBytes();
      JsonObject credential = (JsonObject) OffJson.parse(bytes).value();
      JsonValue subject =
          Objects.requireNonNull(credential.members().get("credentialSubject"), "subject");
      JsonValue body =
          Objects.requireNonNull(((JsonObject) subject).members().get("offReport"), "body");
      return ReportContext.of(FitnessReport.read(body).value());
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The (code pointer) pairs of violations, in order. */
  static List<String> codes(List<Violation> violations) {
    return violations.stream().map(v -> v.code() + " " + v.pointer()).toList();
  }

  static List<String> codes(Validation<?> result) {
    return codes(result.violations());
  }

  static List<String> codes(RecordCheck check) {
    return codes(check.problems());
  }

  /** Returns a copy with the value at the pointer replaced or added. */
  static JsonValue with(JsonValue root, String pointer, JsonValue value) {
    return update(root, tokens(pointer), 0, value);
  }

  static JsonValue with(JsonValue root, String pointer, String jsonText) {
    return with(root, pointer, json(jsonText));
  }

  static JsonValue without(JsonValue root, String pointer) {
    return update(root, tokens(pointer), 0, null);
  }

  private static JsonValue update(
      JsonValue node, List<String> tokens, int index, @Nullable JsonValue value) {
    String token = tokens.get(index);
    boolean last = index == tokens.size() - 1;
    if (node instanceof JsonObject o) {
      Map<String, JsonValue> members = new LinkedHashMap<>(o.members());
      if (last) {
        if (value == null) {
          members.remove(token);
        } else {
          members.put(token, value);
        }
      } else {
        members.put(
            token, update(Objects.requireNonNull(members.get(token)), tokens, index + 1, value));
      }
      return new JsonObject(members);
    }
    List<JsonValue> elements = new ArrayList<>(((JsonArray) node).elements());
    int i = Integer.parseInt(token);
    if (last) {
      if (value == null) {
        elements.remove(i);
      } else {
        elements.set(i, value);
      }
    } else {
      elements.set(i, update(elements.get(i), tokens, index + 1, value));
    }
    return new JsonArray(elements);
  }

  private static List<String> tokens(String pointer) {
    List<String> tokens = new ArrayList<>();
    for (String raw : pointer.substring(1).split("/", -1)) {
      tokens.add(raw.replace("~1", "/").replace("~0", "~"));
    }
    return tokens;
  }
}
