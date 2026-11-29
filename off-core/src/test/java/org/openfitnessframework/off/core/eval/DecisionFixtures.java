package org.openfitnessframework.off.core.eval;

import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.DefinitionPlugin;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.RequirementResult;

/**
 * Fixtures of the decision tests (PROJ-10): A.1–A.4 with the A.6 definitions as own fixtures,
 * re-pinned to these fixtures' digests in profile, policy and report (the decision contains no
 * definition digest), the A.5 evaluator identity, and helpers to run an {@link Evaluator}.
 */
final class DecisionFixtures {

  static final String REQUEST_ID = "https://city.example/evaluations/2026-11-28-1.json";
  static final String DECISION_ID = "https://city.example/decisions/2026-11-28-1";
  static final Instant DECIDED_AT = Instant.parse("2026-11-28T12:00:03Z");
  static final Instant EVALUATED_AT = Instant.parse("2026-11-28T12:00:00Z");
  static final org.openfitnessframework.off.core.model.Evaluator IDENTITY =
      new org.openfitnessframework.off.core.model.Evaluator(
          "https://city.example/off-evaluator", "0.3.0");
  static final String UNITLESS = "http://qudt.org/vocab/unit/UNITLESS";
  static final String CONFORMITY_ID = "https://defs.example.org/off/schema-conformity/1.0";
  static final String COMPLETENESS_ID = "https://defs.example.org/off/attribute-completeness/1.0";
  static final String A1_CONFORMITY_DIGEST =
      "5be516a6a8c62a9050c1df907e0a77f6558cf4ffc28638014cb3568a15490440";
  static final String A1_COMPLETENESS_DIGEST =
      "9e340e47f8506722efb2eefaaa32318c642d6de205d78f2c06b2e82b14ff336a";
  static final String MEASUREMENT = "/credentialSubject/offReport/assertions/1";
  static final String TEST = "/credentialSubject/offReport/assertions/0";
  static final String SUBMITTED_ONLY = "Submitted-only evidence set; no discovery was performed.";
  static final String NO_REVOCATION = "No revocation channel was checked.";

  private DecisionFixtures() {}

  /** A.6 schema conformity (test), as an own fixture. */
  static JsonObject conformity() {
    return (JsonObject)
        json(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\", \"id\": \""
                + CONFORMITY_ID
                + "\", \"version\": \"1.0.0\", \"kind\": \"test\", \"name\": \"Schema"
                + " conformity\", \"assessedProperty\": \"The snapshot conforms to a schema.\","
                + " \"parameterSchema\": {\"type\": \"object\", \"required\": [\"schema\"],"
                + " \"additionalProperties\": false, \"properties\": {\"schema\": {\"type\":"
                + " \"object\", \"required\": [\"id\", \"digest\"]}}}, \"interpretation\":"
                + " \"Passed if every feature validates.\", \"indeterminateCases\": []}");
  }

  /** A.6 attribute completeness (measurement), as an own fixture. */
  static JsonObject completeness() {
    return (JsonObject)
        json(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\", \"id\": \""
                + COMPLETENESS_ID
                + "\", \"version\": \"1.0.0\", \"kind\": \"measurement\", \"name\": \"Attribute"
                + " completeness\", \"assessedProperty\": \"Share of eligible records.\","
                + " \"parameterSchema\": {\"type\": \"object\", \"required\": [\"attribute\"],"
                + " \"additionalProperties\": false, \"properties\": {\"attribute\": {\"type\":"
                + " \"string\", \"minLength\": 1}}}, \"interpretation\": \"present / eligible.\","
                + " \"indeterminateCases\": [], \"valueType\": \"decimal\", \"unit\": \""
                + UNITLESS
                + "\", \"range\": {\"minimum\": {\"type\": \"decimal\", \"value\": \"0\","
                + " \"unit\": \""
                + UNITLESS
                + "\"}, \"maximum\": {\"type\": \"decimal\", \"value\": \"1\", \"unit\": \""
                + UNITLESS
                + "\"}}, \"requiredDetails\": {\"eligibleRecords\": \"Eligible records.\","
                + " \"presentRecords\": \"Records with the attribute.\"}}");
  }

  static ArtifactRef conformityRef() {
    return new ArtifactRef(CONFORMITY_ID, Digests.sha256(jcs(conformity())));
  }

  static ArtifactRef completenessRef() {
    return new ArtifactRef(COMPLETENESS_ID, Digests.sha256(jcs(completeness())));
  }

  static DefinitionEntry conformityEntry() {
    return DefinitionEntry.genericOnly(conformityRef(), jcs(conformity()));
  }

  static DefinitionEntry completenessEntry() {
    return DefinitionEntry.genericOnly(completenessRef(), jcs(completeness()));
  }

  static DefinitionEntry completenessEntry(DefinitionPlugin plugin) {
    return DefinitionEntry.withPlugin(completenessRef(), jcs(completeness()), plugin);
  }

  static SupportedDefinitions supported(DefinitionEntry... entries) {
    Validation<SupportedDefinitions> set = SupportedDefinitions.build(List.of(entries));
    if (!set.isValid()) {
      throw new AssertionError(set.violations().toString());
    }
    return set.value();
  }

  /** Replaces the A.1 definition digests with the digests of the fixtures. */
  static JsonValue repin(JsonValue tree) {
    String text = new String(jcs(tree), StandardCharsets.UTF_8);
    text =
        text.replace(A1_CONFORMITY_DIGEST, conformityRef().digest().value())
            .replace(A1_COMPLETENESS_DIGEST, completenessRef().digest().value());
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  /** A.2 re-pinned: records "conformity" (earl:passed) and "heightCompleteness" (0.987). */
  static JsonValue report() {
    return repin(a2());
  }

  /** A.2 re-pinned with another report id. */
  static JsonValue report(String id) {
    return with(report(), "/id", "\"" + id + "\"");
  }

  /** A.2 re-pinned with another id and the measured value replaced. */
  static JsonValue measured(String id, String value) {
    return with(report(id), MEASUREMENT + "/value/value", "\"" + value + "\"");
  }

  /** A.2 re-pinned with another id and the test result replaced (JSON text). */
  static JsonValue tested(String id, String result) {
    return with(report(id), TEST + "/result", result);
  }

  /** A.1 re-pinned. */
  static JsonValue profileTree() {
    return repin(EvalFixtures.profile());
  }

  /** A.3 (test key) re-pinned. */
  static JsonValue policyTree() {
    return repin(EvalFixtures.policy());
  }

  /** A case with A.1, A.3 and both A.6 definitions supported, no reports. */
  static Case decisionCase() {
    Case c = new Case().profile(profileTree()).policy(policyTree());
    c.definitions = supported(conformityEntry(), completenessEntry());
    return c;
  }

  static Evaluator evaluator(Case c) {
    return Evaluator.create(
        c.resolver(),
        c.authorized == null ? Set.of(c.policyRef()) : c.authorized,
        c.definitions,
        c.limits,
        IDENTITY);
  }

  /** Puts the request into the resolver and evaluates it. */
  static FitnessDecision decide(Case c) {
    return decide(c, DECIDED_AT);
  }

  /** Puts the request into the resolver and evaluates it with a decision time. */
  static FitnessDecision decide(Case c, Instant decidedAt) {
    byte[] request = c.requestBytes();
    ArtifactRef ref = pin(REQUEST_ID, request);
    c.add(REQUEST_ID, request);
    return evaluator(c).evaluate(ref, DECISION_ID, decidedAt);
  }

  static RequirementResult result(FitnessDecision decision, String id) {
    return decision.requirementResults().stream()
        .filter(r -> r.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no result " + id));
  }

  static byte[] bytes(FitnessDecision decision) {
    return jcs(decision.toJson());
  }

  static String text(FitnessDecision decision) {
    return new String(bytes(decision), StandardCharsets.UTF_8);
  }

  /** Appends an element to the array at a pointer. */
  static JsonValue append(JsonValue root, String pointer, String jsonText) {
    JsonValue array = root;
    for (String token : pointer.substring(1).split("/", -1)) {
      array =
          array instanceof JsonObject o
              ? Objects.requireNonNull(o.members().get(token))
              : ((JsonArray) array).elements().get(Integer.parseInt(token));
    }
    List<JsonValue> elements = new ArrayList<>(((JsonArray) array).elements());
    elements.add(json(jsonText));
    return with(root, pointer, new JsonArray(elements));
  }

  /** A completeness requirement (JSON text) on an attribute, compared with gte. */
  static String completenessRequirement(String id, String attribute, String minimum) {
    return "{\"id\": \""
        + id
        + "\", \"description\": \"Completeness of "
        + attribute
        + ".\", \"statement\": {\"definition\": "
        + new String(jcs(completenessRef().toJson()), StandardCharsets.UTF_8)
        + ", \"parameters\": {\"attribute\": \""
        + attribute
        + "\"}}, \"condition\": {\"operator\": \"gte\", \"expected\": {\"type\":"
        + " \"decimal\", \"value\": \""
        + minimum
        + "\", \"unit\": \""
        + UNITLESS
        + "\"}}}";
  }

  /** A measurement record (JSON text) of the completeness definition. */
  static String completenessRecord(String id, String attribute, String value) {
    return "{\"id\": \""
        + id
        + "\", \"kind\": \"measurement\", \"definition\": "
        + new String(jcs(completenessRef().toJson()), StandardCharsets.UTF_8)
        + ", \"parameters\": {\"attribute\": \""
        + attribute
        + "\"}, \"executionStatus\": \"completed\", \"value\": {\"type\": \"decimal\","
        + " \"value\": \""
        + value
        + "\", \"unit\": \""
        + UNITLESS
        + "\"}, \"details\": {\"eligibleRecords\": \"1000\", \"presentRecords\":"
        + " \"987\"}, \"evidence\": [\"log\"], \"limitations\": []}";
  }

  /** The profile with only the requirement height-completeness (§15.1: one requirement). */
  static JsonValue completenessOnly() {
    return without(profileTree(), "/requirements/0");
  }

  /** A report with only the heightCompleteness record, measured value replaced. */
  static JsonValue measurementOnly(String id, String value) {
    return without(measured(id, value), TEST);
  }

  /** A report with only the conformity record, result replaced (JSON text). */
  static JsonValue testOnly(String id, String result) {
    return without(tested(id, result), MEASUREMENT);
  }
}
