package org.openfitnessframework.off.core.model.internal;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Condition;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.EvidenceAccess;
import org.openfitnessframework.off.core.model.EvidenceConstraints;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.Purpose;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.Statement;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * Structural checks of fitness profiles (§5), including the evidence constraints of §5.3 that the
 * trust policy (§8.2) shares.
 *
 * <p>Interim behaviour: unknown members are rejected except inside {@code parameters} and {@code
 * classification} (<a
 * href="https://github.com/open-fitness-framework/off-specification/issues/10">off-specification#10</a>);
 * {@code classification} accepts any JSON object, and {@code requiredExtensions: []} is rejected in
 * profiles (§5.1) although reports accept it (<a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>).
 */
public final class ProfileReader {

  private static final String SAMPLED = "sampled";
  private static final String RETRIEVABLE = "retrievable";
  private static final List<String> CONSTRAINTS =
      List.of(
          "allowedIssuers",
          "allowedMethods",
          "maxAssessmentAgeSeconds",
          "allowedCoverage",
          "evidenceAccess");

  private ProfileReader() {}

  /**
   * Reads a fitness profile (§5.1).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the profile, or {@code null}
   */
  public static @Nullable FitnessProfile readProfile(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o,
        pointer,
        List.of("specVersion", "type", "id", "version", "name", "purpose", "requirements"),
        List.of("requiredExtensions", "classification", "acceptance", "advisory"));
    Set<String> declared = ReportReader.declared(o);
    r.header(o, pointer, "FitnessProfile");
    String id = r.absoluteUri(o, pointer, "id");
    String version = r.nonEmptyString(o, pointer, "version");
    String name = r.nonEmptyString(o, pointer, "name");
    Purpose purpose = r.child(o, pointer, "purpose", ProfileReader::readPurpose);

    Set<String> ids = new HashSet<>();
    List<Requirement> requirements =
        r.list(
            o,
            pointer,
            "requirements",
            true,
            false,
            (reader, e, p) -> {
              if (e instanceof JsonObject req
                  && req.members().get("id") instanceof JsonString s
                  && !ids.add(s.value())) {
                reader.add(
                    ViolationCode.DUPLICATE_LOCAL_ID,
                    ReportReader.at(p, "id"),
                    "requirement ID \"" + s.value() + "\" occurs twice in the profile");
              }
              return readRequirement(reader, e, p, declared);
            });
    List<String> requiredExtensions = r.extensionDeclarations(o, pointer, true);
    JsonObject classification = r.freeObject(o, pointer, "classification");
    for (String member : List.of("acceptance", "advisory")) {
      // §5.4.1: extension E3 fields are not validated further
      if (o.members().containsKey(member) && !declared.contains(Extensions.E3)) {
        r.undeclared(ReportReader.at(pointer, member), member, Extensions.E3);
      }
    }
    return r.ok(start)
        ? new FitnessProfile(
            Objects.requireNonNull(id),
            Objects.requireNonNull(version),
            Objects.requireNonNull(name),
            Objects.requireNonNull(purpose),
            Objects.requireNonNull(requirements),
            requiredExtensions,
            classification)
        : null;
  }

  /**
   * Reads a profile purpose (§5.1).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the purpose, or {@code null}
   */
  public static @Nullable Purpose readPurpose(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("id", "description"), ReportReader.NONE);
    String id = r.absoluteUri(o, pointer, "id");
    String description = r.string(o, pointer, "description");
    return r.ok(start)
        ? new Purpose(Objects.requireNonNull(id), Objects.requireNonNull(description))
        : null;
  }

  /**
   * Reads a requirement on its own (§5.2); extension values count as undeclared.
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the requirement, or {@code null}
   */
  public static @Nullable Requirement readRequirement(
      ReportReader r, JsonValue node, String pointer) {
    return readRequirement(r, node, pointer, Set.of());
  }

  private static @Nullable Requirement readRequirement(
      ReportReader r, JsonValue node, String pointer, Set<String> declared) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o, pointer, List.of("id", "description", "statement", "condition"), List.of("evidence"));
    String id = r.localId(o, pointer, "id");
    String description = r.string(o, pointer, "description");
    Statement statement = r.child(o, pointer, "statement", ProfileReader::readStatement);
    Condition condition = r.child(o, pointer, "condition", ProfileReader::readCondition);
    EvidenceConstraints evidence =
        r.child(o, pointer, "evidence", (reader, n, p) -> readEvidence(reader, n, p, declared));
    return r.ok(start)
        ? new Requirement(
            Objects.requireNonNull(id),
            Objects.requireNonNull(description),
            Objects.requireNonNull(statement),
            Objects.requireNonNull(condition),
            evidence)
        : null;
  }

  /**
   * Reads a requirement statement (§5.2).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the statement, or {@code null}
   */
  public static @Nullable Statement readStatement(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("definition", "parameters"), ReportReader.NONE);
    ArtifactRef definition = r.child(o, pointer, "definition", ReportReader::readArtifactRef);
    JsonObject parameters = r.freeObject(o, pointer, "parameters");
    return r.ok(start)
        ? new Statement(Objects.requireNonNull(definition), Objects.requireNonNull(parameters))
        : null;
  }

  /**
   * Reads a requirement condition (§5.2); an operator not allowed for the expected type is {@code
   * OPERATOR_NOT_ALLOWED}.
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the condition, or {@code null}
   */
  public static @Nullable Condition readCondition(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("operator", "expected"), ReportReader.NONE);
    ComparisonOperator operator =
        r.enumValue(
            o, pointer, "operator", ComparisonOperator::fromSpecName, "eq, ne, lt, lte, gt, gte");
    TypedValue expected = r.typedValue(o, pointer, "expected");
    if (operator != null && expected != null && !expected.type().allows(operator)) {
      // §5.2: an operator invalid for the expected type makes the profile invalid
      r.add(
          ViolationCode.OPERATOR_NOT_ALLOWED,
          ReportReader.at(pointer, "operator"),
          "operator "
              + operator.specName()
              + " is not allowed for type "
              + expected.type().specName());
    }
    return r.ok(start)
        ? new Condition(Objects.requireNonNull(operator), Objects.requireNonNull(expected))
        : null;
  }

  /**
   * Reads evidence constraints on their own (§5.3); {@code sampled} and {@code retrievable} count
   * as undeclared.
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the constraints, or {@code null}
   */
  public static @Nullable EvidenceConstraints readEvidence(
      ReportReader r, JsonValue node, String pointer) {
    return readEvidence(r, node, pointer, Set.of());
  }

  private static @Nullable EvidenceConstraints readEvidence(
      ReportReader r, JsonValue node, String pointer, Set<String> declared) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, ReportReader.NONE, CONSTRAINTS);
    List<String> allowedIssuers =
        r.list(o, pointer, "allowedIssuers", true, true, ReportReader::httpsElement);
    Constraints c = constraints(r, o, pointer, declared);
    return r.ok(start)
        ? new EvidenceConstraints(
            allowedIssuers,
            c.allowedMethods,
            c.maxAssessmentAgeSeconds,
            c.allowedCoverage,
            c.evidenceAccess)
        : null;
  }

  /** The constraint members shared by requirements (§5.3) and trust policies (§8.2). */
  record Constraints(
      @Nullable List<ArtifactRef> allowedMethods,
      @Nullable Long maxAssessmentAgeSeconds,
      @Nullable List<CoverageKind> allowedCoverage,
      @Nullable EvidenceAccess evidenceAccess) {}

  /**
   * Reads {@code allowedMethods}, {@code maxAssessmentAgeSeconds}, {@code allowedCoverage} and
   * {@code evidenceAccess} of an object (§5.3); {@code sampled} needs E1, {@code retrievable} E2.
   */
  static Constraints constraints(
      ReportReader r, JsonObject o, String pointer, Set<String> declared) {
    List<ArtifactRef> allowedMethods =
        r.list(o, pointer, "allowedMethods", true, true, ReportReader::readArtifactRef);
    Long maxAge = r.duration(o, pointer, "maxAssessmentAgeSeconds");
    List<CoverageKind> allowedCoverage =
        r.list(
            o,
            pointer,
            "allowedCoverage",
            false,
            true,
            (reader, e, p) -> {
              String s = reader.stringElement(e, p);
              if (s == null) {
                return null;
              }
              if (s.equals(SAMPLED)) {
                // §4.5.1: sampled coverage needs extension E1 and is not validated further
                if (!declared.contains(Extensions.E1)) {
                  reader.undeclared(p, "coverage kind sampled", Extensions.E1);
                }
                return null;
              }
              CoverageKind kind = CoverageKind.fromSpecName(s).orElse(null);
              if (kind == null) {
                reader.add(
                    ViolationCode.INVALID_ENUM_VALUE,
                    p,
                    "coverage kind must be complete, found \"" + s + "\"");
              }
              return kind;
            });
    EvidenceAccess access = null;
    JsonValue accessNode = o.members().get("evidenceAccess");
    if (accessNode instanceof JsonString s && s.value().equals(RETRIEVABLE)) {
      // §5.3.1: retrievable evidence needs extension E2
      if (!declared.contains(Extensions.E2)) {
        r.undeclared(
            ReportReader.at(pointer, "evidenceAccess"),
            "evidenceAccess retrievable",
            Extensions.E2);
      }
    } else {
      access = r.enumValue(o, pointer, "evidenceAccess", EvidenceAccess::fromSpecName, "summary");
    }
    return new Constraints(allowedMethods, maxAge, allowedCoverage, access);
  }
}
