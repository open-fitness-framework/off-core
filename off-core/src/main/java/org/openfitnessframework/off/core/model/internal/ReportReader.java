package org.openfitnessframework.off.core.model.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonNumbers;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Assessment;
import org.openfitnessframework.off.core.model.AssessmentMode;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.Coverage;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.Digest;
import org.openfitnessframework.off.core.model.DigestKind;
import org.openfitnessframework.off.core.model.EvidenceItem;
import org.openfitnessframework.off.core.model.EvidenceRole;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.Outcome;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.ResultReason;
import org.openfitnessframework.off.core.model.Scope;
import org.openfitnessframework.off.core.model.ScopeKind;
import org.openfitnessframework.off.core.model.TestResult;
import org.openfitnessframework.off.core.model.Tool;
import org.openfitnessframework.off.core.value.Durations;
import org.openfitnessframework.off.core.value.Identifiers;
import org.openfitnessframework.off.core.value.Timestamps;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.TypedValues;
import org.openfitnessframework.off.core.value.Uris;

/**
 * All structural checks of OFF shared types (§4.3–§4.5) and fitness reports (§6.1–§6.4, §2.2).
 *
 * <p>One instance reads one tree and collects every violation. In build mode it also creates the
 * model objects (only for parts without violations); in check mode it only collects violations,
 * which the record constructors use to refuse invalid components.
 *
 * <p>Unknown members are rejected (§4.1, decided in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/10">off-specification#10</a>).
 * Identifier formats (§4.4, §6.2), {@code result.reason} values (§6.3), {@code mediaType} syntax
 * (§6.4), the reason code mapping (§6.3) and non-empty {@code requiredExtensions} (§4.1) follow the
 * specification as decided in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>.
 */
public final class ReportReader {

  /** A check of one object type, as used by the record constructors. */
  @FunctionalInterface
  public interface Check<T> {
    /**
     * Reads one node.
     *
     * @param reader the reader
     * @param node the node
     * @param pointer its pointer
     * @return the model object, or {@code null}
     */
    @Nullable T read(ReportReader reader, JsonValue node, String pointer);
  }

  private static final String SHA_256 = "sha-256";
  static final List<String> NONE = List.of();

  final List<Violation> out = new ArrayList<>();
  private final boolean build;

  private ReportReader(boolean build) {
    this.build = build;
  }

  /**
   * Reads a tree into a model object, with all violations sorted by document position and code.
   *
   * @param root the tree
   * @param check the check of the root type
   * @param <T> the model type
   * @return the model object or the violations
   */
  public static <T> Validation<T> read(JsonValue root, Check<T> check) {
    ReportReader reader = new ReportReader(true);
    T value = check.read(reader, root, "");
    if (reader.out.isEmpty()) {
      return Validation.valid(Objects.requireNonNull(value));
    }
    DocumentOrder.sort(root, reader.out);
    return Validation.invalid(reader.out);
  }

  /**
   * Checks the JSON form of model components and throws if it is invalid.
   *
   * @param json the components written as JSON
   * @param check the check of the type
   * @param type the type name for the message
   * @throws IllegalArgumentException with the violations, if any
   */
  public static void require(JsonValue json, Check<?> check, String type) {
    ReportReader reader = new ReportReader(false);
    check.read(reader, json, "");
    if (!reader.out.isEmpty()) {
      DocumentOrder.sort(json, reader.out);
      throw new IllegalArgumentException("invalid " + type + ": " + reader.out);
    }
  }

  // ---------------------------------------------------------------- helpers

  void add(ViolationCode code, String pointer, String message) {
    out.add(new Violation(code, pointer, message));
  }

  void addAll(Validation<?> validation) {
    out.addAll(validation.violations());
  }

  /** Model objects are created only in build mode and only if nothing was found since start. */
  boolean ok(int start) {
    return build && out.size() == start;
  }

  @Nullable JsonObject object(JsonValue node, String pointer) {
    if (node instanceof JsonObject o) {
      return o;
    }
    wrongType(pointer, "an object", node);
    return null;
  }

  void wrongType(String pointer, String expected, JsonValue found) {
    add(
        ViolationCode.WRONG_JSON_TYPE,
        pointer,
        "expected " + expected + ", found " + found.jsonType());
  }

  /** Reports missing required members and members not in {@code required} or {@code optional}. */
  void members(JsonObject o, String pointer, List<String> required, List<String> optional) {
    for (String name : required) {
      if (!o.members().containsKey(name)) {
        add(ViolationCode.MISSING_MEMBER, pointer, "missing member " + name);
      }
    }
    for (String name : o.members().keySet()) {
      if (!required.contains(name) && !optional.contains(name)) {
        add(
            ViolationCode.UNKNOWN_MEMBER,
            JsonPointer.append(pointer, name),
            "unknown member " + name);
      }
    }
  }

  static String at(String pointer, String name) {
    return JsonPointer.append(pointer, name);
  }

  /** Returns the string value of a member; reports {@code WRONG_JSON_TYPE} for a non-string. */
  @Nullable String string(JsonObject o, String pointer, String name) {
    JsonValue v = o.members().get(name);
    if (v == null) {
      return null;
    }
    if (v instanceof JsonString s) {
      return s.value();
    }
    wrongType(at(pointer, name), "a string", v);
    return null;
  }

  @Nullable String absoluteUri(JsonObject o, String pointer, String name) {
    String s = string(o, pointer, name);
    if (s == null) {
      return null;
    }
    Validation<String> v = Uris.checkAbsolute(s, at(pointer, name));
    addAll(v);
    return v.isValid() ? s : null;
  }

  @Nullable String httpsUri(JsonObject o, String pointer, String name, boolean fragmentAllowed) {
    String s = string(o, pointer, name);
    if (s == null) {
      return null;
    }
    Validation<String> v = Uris.checkHttps(s, at(pointer, name));
    addAll(v);
    boolean fragment = !fragmentAllowed && Uris.isAbsolute(s) && s.indexOf('#') >= 0;
    if (fragment) {
      add(
          ViolationCode.FRAGMENT_NOT_ALLOWED,
          at(pointer, name),
          "\"" + s + "\" must not contain a fragment");
    }
    return v.isValid() && !fragment ? s : null;
  }

  @Nullable Instant timestamp(JsonObject o, String pointer, String name) {
    String s = string(o, pointer, name);
    if (s == null) {
      return null;
    }
    Validation<Instant> v = Timestamps.parse(s, at(pointer, name));
    addAll(v);
    return v.isValid() ? v.value() : null;
  }

  @Nullable String localId(JsonObject o, String pointer, String name) {
    String s = string(o, pointer, name);
    if (s == null) {
      return null;
    }
    Validation<String> v = Identifiers.checkLocalId(s, at(pointer, name));
    addAll(v);
    return v.isValid() ? s : null;
  }

  <E> @Nullable E enumValue(
      JsonObject o,
      String pointer,
      String name,
      Function<String, Optional<E>> parse,
      String allowed) {
    String s = string(o, pointer, name);
    if (s == null) {
      return null;
    }
    Optional<E> e = parse.apply(s);
    if (e.isEmpty()) {
      add(
          ViolationCode.INVALID_ENUM_VALUE,
          at(pointer, name),
          name + " must be one of " + allowed + ", found \"" + s + "\"");
      return null;
    }
    return e.get();
  }

  @Nullable JsonArray array(JsonObject o, String pointer, String name) {
    JsonValue v = o.members().get(name);
    if (v == null) {
      return null;
    }
    if (v instanceof JsonArray a) {
      return a;
    }
    wrongType(at(pointer, name), "an array", v);
    return null;
  }

  /** A free JSON object ({@code parameters}, {@code details}) with the integer rule. */
  @Nullable JsonObject freeObject(JsonObject o, String pointer, String name) {
    JsonValue v = o.members().get(name);
    if (v == null) {
      return null;
    }
    if (!(v instanceof JsonObject free)) {
      wrongType(at(pointer, name), "an object", v);
      return null;
    }
    Validation<JsonValue> check = JsonNumbers.checkIntegerOnly(free, at(pointer, name));
    addAll(check);
    return check.isValid() ? free : null;
  }

  <T> @Nullable T child(JsonObject o, String pointer, String name, Check<T> check) {
    JsonValue v = o.members().get(name);
    return v == null ? null : check.read(this, v, at(pointer, name));
  }

  static @Nullable JsonValue path(@Nullable JsonValue node, String... names) {
    JsonValue current = node;
    for (String name : names) {
      if (!(current instanceof JsonObject o)) {
        return null;
      }
      current = o.members().get(name);
    }
    return current;
  }

  // ---------------------------------------------------------------- §4.3–§4.5

  /**
   * Reads a digest object (§4.3).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the digest, or {@code null}
   */
  public @Nullable Digest readDigest(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(o, pointer, List.of("algorithm", "value"), NONE);
    String algorithm = string(o, pointer, "algorithm");
    if (algorithm != null && !algorithm.equals(SHA_256)) {
      add(
          ViolationCode.INVALID_DIGEST,
          at(pointer, "algorithm"),
          "algorithm must be sha-256, found \"" + algorithm + "\"");
    }
    String value = string(o, pointer, "value");
    if (value != null && !isLowerHex64(value)) {
      add(
          ViolationCode.INVALID_DIGEST,
          at(pointer, "value"),
          "digest value must be 64 lowercase hexadecimal characters");
    }
    return ok(start)
        ? new Digest(Objects.requireNonNull(algorithm), Objects.requireNonNull(value))
        : null;
  }

  private static boolean isLowerHex64(String s) {
    if (s.length() != 64) {
      return false;
    }
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
        return false;
      }
    }
    return true;
  }

  /**
   * Reads an {@code ArtifactRef} (§4.3).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the reference, or {@code null}
   */
  public @Nullable ArtifactRef readArtifactRef(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(o, pointer, List.of("id", "digest"), NONE);
    String id = absoluteUri(o, pointer, "id");
    Digest digest = child(o, pointer, "digest", ReportReader::readDigest);
    return ok(start)
        ? new ArtifactRef(Objects.requireNonNull(id), Objects.requireNonNull(digest))
        : null;
  }

  /**
   * Reads an asset binding (§4.4).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the binding, or {@code null}
   */
  public @Nullable AssetBinding readAssetBinding(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(
        o,
        pointer,
        List.of("assetId", "representationId", "snapshotId", "digestKind", "digest"),
        NONE);
    String assetId = absoluteUri(o, pointer, "assetId");
    String representationId = absoluteUri(o, pointer, "representationId");
    String snapshotId = absoluteUri(o, pointer, "snapshotId");
    DigestKind digestKind =
        enumValue(o, pointer, "digestKind", DigestKind::fromSpecName, "content, manifest");
    Digest digest = child(o, pointer, "digest", ReportReader::readDigest);
    return ok(start)
        ? new AssetBinding(
            Objects.requireNonNull(assetId),
            Objects.requireNonNull(representationId),
            Objects.requireNonNull(snapshotId),
            Objects.requireNonNull(digestKind),
            Objects.requireNonNull(digest))
        : null;
  }

  /**
   * Reads a scope object on its own (§4.5); extension E1 counts as undeclared.
   *
   * @param node the node
   * @param pointer its pointer
   * @return the scope, or {@code null}
   */
  public @Nullable Scope readScope(JsonValue node, String pointer) {
    return readScope(node, pointer, Set.of());
  }

  @Nullable Scope readScope(JsonValue node, String pointer, Set<String> declared) {
    int start = out.size();
    String kind = kindOf(node, pointer, "selection", declared);
    if (kind == null) {
      return null;
    }
    if (!kind.equals(ScopeKind.WHOLE.specName())) {
      add(
          ViolationCode.INVALID_ENUM_VALUE,
          at(pointer, "kind"),
          "scope kind must be whole, found \"" + kind + "\"");
    }
    return ok(start) ? new Scope(ScopeKind.WHOLE) : null;
  }

  /**
   * Reads a coverage object on its own (§4.5); extension E1 counts as undeclared.
   *
   * @param node the node
   * @param pointer its pointer
   * @return the coverage, or {@code null}
   */
  public @Nullable Coverage readCoverage(JsonValue node, String pointer) {
    return readCoverage(node, pointer, Set.of());
  }

  private @Nullable Coverage readCoverage(JsonValue node, String pointer, Set<String> declared) {
    int start = out.size();
    String kind = kindOf(node, pointer, "sampled", declared);
    if (kind == null) {
      return null;
    }
    if (!kind.equals(CoverageKind.COMPLETE.specName())) {
      add(
          ViolationCode.INVALID_ENUM_VALUE,
          at(pointer, "kind"),
          "coverage kind must be complete, found \"" + kind + "\"");
    }
    return ok(start) ? new Coverage(CoverageKind.COMPLETE) : null;
  }

  /**
   * Checks the members of a scope or coverage object and returns its kind for the core check, or
   * {@code null} if there is nothing more to check (wrong type, missing kind, or extension kind).
   */
  private @Nullable String kindOf(
      JsonValue node, String pointer, String extensionKind, Set<String> declared) {
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    JsonValue kindNode = o.members().get("kind");
    if (kindNode instanceof JsonString s && s.value().equals(extensionKind)) {
      // §2.2 / §4.5.1: extension E1 fields are not validated further
      if (!declared.contains(Extensions.E1)) {
        add(
            ViolationCode.UNDECLARED_EXTENSION,
            at(pointer, "kind"),
            "kind "
                + extensionKind
                + " needs extension "
                + Extensions.E1
                + " in requiredExtensions");
      }
      return null;
    }
    members(o, pointer, List.of("kind"), NONE);
    return string(o, pointer, "kind");
  }

  // ---------------------------------------------------------------- §6.2

  /**
   * Reads a tool entry (§6.2).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the tool, or {@code null}
   */
  public @Nullable Tool readTool(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(o, pointer, List.of("id", "version"), NONE);
    String id = absoluteUri(o, pointer, "id");
    String version = string(o, pointer, "version");
    if (version != null && version.isEmpty()) {
      add(ViolationCode.INVALID_VALUE, at(pointer, "version"), "tool version must not be empty");
    }
    return ok(start) ? new Tool(Objects.requireNonNull(id), Objects.requireNonNull(version)) : null;
  }

  /**
   * Reads an assessment object (§6.2).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the assessment, or {@code null}
   */
  public @Nullable Assessment readAssessment(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(
        o,
        pointer,
        List.of("id", "operator", "mode", "method", "endedAt", "tools"),
        List.of("startedAt", "configuration"));
    String id = absoluteUri(o, pointer, "id");
    String operator = absoluteUri(o, pointer, "operator");
    AssessmentMode mode =
        enumValue(
            o,
            pointer,
            "mode",
            AssessmentMode::fromSpecName,
            "earl:automatic, earl:manual, earl:semiAuto, earl:undisclosed, earl:unknownMode");
    ArtifactRef method = child(o, pointer, "method", ReportReader::readArtifactRef);
    Instant endedAt = timestamp(o, pointer, "endedAt");
    JsonArray toolsNode = array(o, pointer, "tools");
    List<Tool> tools = new ArrayList<>();
    if (toolsNode != null) {
      String toolsPointer = at(pointer, "tools");
      for (int i = 0; i < toolsNode.elements().size(); i++) {
        Tool tool = readTool(toolsNode.elements().get(i), JsonPointer.append(toolsPointer, i));
        if (tool != null) {
          tools.add(tool);
        }
      }
      if (toolsNode.elements().isEmpty()
          && (mode == AssessmentMode.AUTOMATIC || mode == AssessmentMode.SEMI_AUTO)) {
        add(
            ViolationCode.TOOL_REQUIRED,
            toolsPointer,
            "mode " + mode.specName() + " needs at least one tool");
      }
    }
    Instant startedAt = timestamp(o, pointer, "startedAt");
    if (startedAt != null && endedAt != null && startedAt.isAfter(endedAt)) {
      // §6.2 (off-specification#33): a rule of the report body, not only of admission
      add(
          ViolationCode.VALIDITY_ORDER,
          at(pointer, "startedAt"),
          "startedAt must not be later than endedAt");
    }
    ArtifactRef configuration = child(o, pointer, "configuration", ReportReader::readArtifactRef);
    return ok(start)
        ? new Assessment(
            Objects.requireNonNull(id),
            Objects.requireNonNull(operator),
            Objects.requireNonNull(mode),
            Objects.requireNonNull(method),
            startedAt,
            Objects.requireNonNull(endedAt),
            tools,
            configuration)
        : null;
  }

  // ---------------------------------------------------------------- §6.3

  /**
   * Reads a test result (§6.3).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the result, or {@code null}
   */
  public @Nullable TestResult readTestResult(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(o, pointer, List.of("outcome"), List.of("reason"));
    Outcome outcome =
        enumValue(
            o,
            pointer,
            "outcome",
            Outcome::fromSpecName,
            "earl:passed, earl:failed, earl:cantTell, earl:inapplicable, earl:untested");
    String reasonText = string(o, pointer, "reason");
    ResultReason reason = null;
    if (reasonText != null) {
      reason = ResultReason.fromSpecName(reasonText).orElse(null);
      if (reason == null) {
        add(
            ViolationCode.INVALID_VALUE,
            at(pointer, "reason"),
            "reason must be EXECUTION_ERROR or INCONCLUSIVE, found \"" + reasonText + "\"");
      } else if (outcome != null && outcome != Outcome.CANT_TELL) {
        add(
            ViolationCode.INVALID_VALUE,
            at(pointer, "reason"),
            "reason is only allowed with earl:cantTell, not with " + outcome.specName());
      }
    }
    return ok(start) ? new TestResult(Objects.requireNonNull(outcome), reason) : null;
  }

  /**
   * Reads an assertion record on its own (§6.3); evidence references are not resolved.
   *
   * @param node the node
   * @param pointer its pointer
   * @return the record, or {@code null}
   */
  public @Nullable AssertionRecord readAssertionRecord(JsonValue node, String pointer) {
    return readAssertionRecord(node, pointer, null);
  }

  private @Nullable AssertionRecord readAssertionRecord(
      JsonValue node, String pointer, @Nullable Set<String> evidenceIds) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(
        o,
        pointer,
        List.of("id", "kind", "definition", "parameters", "evidence", "limitations"),
        List.of("assertedBy", "result", "executionStatus", "value", "details"));
    String id = localId(o, pointer, "id");
    RecordKind kind = enumValue(o, pointer, "kind", RecordKind::fromSpecName, "test, measurement");
    ArtifactRef definition = child(o, pointer, "definition", ReportReader::readArtifactRef);
    JsonObject parameters = freeObject(o, pointer, "parameters");
    String assertedBy = absoluteUri(o, pointer, "assertedBy");
    JsonObject details = freeObject(o, pointer, "details");

    boolean hasResult = o.members().containsKey("result");
    boolean hasStatus = o.members().containsKey("executionStatus");
    boolean hasValue = o.members().containsKey("value");
    boolean checkResult = hasResult;
    boolean checkStatus = hasStatus;
    boolean checkValue = hasValue;
    if (kind == RecordKind.TEST) {
      if (!hasResult) {
        formMismatch(pointer, "a test record needs result");
      }
      if (hasStatus) {
        formMismatch(at(pointer, "executionStatus"), "a test record has no executionStatus");
        checkStatus = false;
      }
      if (hasValue) {
        formMismatch(at(pointer, "value"), "a test record has no value");
        checkValue = false;
      }
    } else if (kind == RecordKind.MEASUREMENT) {
      if (!hasStatus) {
        formMismatch(pointer, "a measurement record needs executionStatus");
      }
      if (hasResult) {
        formMismatch(at(pointer, "result"), "a measurement record has no result");
        checkResult = false;
      }
    }
    TestResult result =
        checkResult ? child(o, pointer, "result", ReportReader::readTestResult) : null;
    ExecutionStatus status =
        checkStatus
            ? enumValue(
                o,
                pointer,
                "executionStatus",
                ExecutionStatus::fromSpecName,
                "completed, error, inconclusive, notExecuted, inapplicable")
            : null;
    if (kind == RecordKind.MEASUREMENT && status != null) {
      if (status == ExecutionStatus.COMPLETED && !hasValue) {
        formMismatch(pointer, "a completed measurement needs value");
      } else if (status != ExecutionStatus.COMPLETED && hasValue) {
        formMismatch(
            at(pointer, "value"),
            "a measurement with status " + status.specName() + " has no value");
        checkValue = false;
      }
    }
    TypedValue value = null;
    JsonValue valueNode = o.members().get("value");
    if (checkValue && valueNode != null) {
      if (valueNode instanceof JsonObject) {
        Validation<TypedValue> v = TypedValues.parse(valueNode, at(pointer, "value"));
        addAll(v);
        value = v.isValid() ? v.value() : null;
      } else {
        // AC-9: the JSON type comes first, also for null
        wrongType(at(pointer, "value"), "a typed value object", valueNode);
      }
    }

    List<String> evidence = new ArrayList<>();
    JsonArray evidenceNode = array(o, pointer, "evidence");
    if (evidenceNode != null) {
      Set<String> seen = new HashSet<>();
      String evidencePointer = at(pointer, "evidence");
      for (int i = 0; i < evidenceNode.elements().size(); i++) {
        JsonValue entry = evidenceNode.elements().get(i);
        String entryPointer = JsonPointer.append(evidencePointer, i);
        if (!(entry instanceof JsonString s)) {
          wrongType(entryPointer, "a local evidence ID string", entry);
          continue;
        }
        addAll(Identifiers.checkLocalId(s.value(), entryPointer));
        if (!seen.add(s.value())) {
          add(
              ViolationCode.DUPLICATE_LOCAL_ID,
              entryPointer,
              "evidence ID \"" + s.value() + "\" is listed twice");
        }
        if (evidenceIds != null && !evidenceIds.contains(s.value())) {
          add(
              ViolationCode.UNRESOLVED_EVIDENCE_REF,
              entryPointer,
              "no evidence item with ID \"" + s.value() + "\" in the report");
        }
        evidence.add(s.value());
      }
    }
    List<String> limitations = stringArray(o, pointer, "limitations");

    return ok(start)
        ? new AssertionRecord(
            Objects.requireNonNull(id),
            Objects.requireNonNull(kind),
            Objects.requireNonNull(definition),
            Objects.requireNonNull(parameters),
            assertedBy,
            result,
            status,
            value,
            details,
            evidence,
            Objects.requireNonNull(limitations))
        : null;
  }

  private void formMismatch(String pointer, String message) {
    add(ViolationCode.RECORD_FORM_MISMATCH, pointer, message);
  }

  @Nullable List<String> stringArray(JsonObject o, String pointer, String name) {
    JsonArray a = array(o, pointer, name);
    if (a == null) {
      return null;
    }
    List<String> strings = new ArrayList<>();
    for (int i = 0; i < a.elements().size(); i++) {
      JsonValue e = a.elements().get(i);
      if (e instanceof JsonString s) {
        strings.add(s.value());
      } else {
        wrongType(JsonPointer.append(at(pointer, name), i), "a string", e);
      }
    }
    return strings;
  }

  // ---------------------------------------------------------------- §6.4

  /**
   * Reads an evidence item (§6.4).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the item, or {@code null}
   */
  public @Nullable EvidenceItem readEvidenceItem(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(
        o, pointer, List.of("id", "resource", "href", "mediaType", "role"), List.of("description"));
    String id = localId(o, pointer, "id");
    ArtifactRef resource = child(o, pointer, "resource", ReportReader::readArtifactRef);
    String href = httpsUri(o, pointer, "href", true);
    String mediaType = string(o, pointer, "mediaType");
    if (mediaType != null && !MediaTypes.isValid(mediaType)) {
      add(
          ViolationCode.INVALID_MEDIA_TYPE,
          at(pointer, "mediaType"),
          "\"" + mediaType + "\" is not a media type type/subtype[;parameters]");
    }
    EvidenceRole role =
        enumValue(
            o,
            pointer,
            "role",
            EvidenceRole::fromSpecName,
            "log, result, reference, method, other");
    String description = string(o, pointer, "description");
    return ok(start)
        ? new EvidenceItem(
            Objects.requireNonNull(id),
            Objects.requireNonNull(resource),
            Objects.requireNonNull(href),
            Objects.requireNonNull(mediaType),
            Objects.requireNonNull(role),
            description)
        : null;
  }

  // ---------------------------------------------------------------- §6.2 body, §2.2

  /**
   * Reads a report body {@code offReport} (§6.2).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the report, or {@code null}
   */
  public @Nullable FitnessReport readReport(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(
        o,
        pointer,
        List.of(
            "specVersion",
            "subject",
            "scope",
            "coverage",
            "issuedAt",
            "assessment",
            "assertions",
            "evidence"),
        List.of("requiredExtensions", "corrects"));
    Set<String> declared = declaredExtensions(o);

    String specVersion = string(o, pointer, "specVersion");
    if (specVersion != null) {
      addAll(Identifiers.checkSpecVersion(specVersion, at(pointer, "specVersion")));
    }
    AssetBinding subject = child(o, pointer, "subject", ReportReader::readAssetBinding);
    Scope scope = child(o, pointer, "scope", (r, n, p) -> r.readScope(n, p, declared));
    Coverage coverage = child(o, pointer, "coverage", (r, n, p) -> r.readCoverage(n, p, declared));
    Instant issuedAt = timestamp(o, pointer, "issuedAt");
    Assessment assessment = child(o, pointer, "assessment", ReportReader::readAssessment);
    if (issuedAt != null && assessment != null && assessment.endedAt().isAfter(issuedAt)) {
      // §6.2 (off-specification#33): a rule of the report body, not only of admission
      add(
          ViolationCode.VALIDITY_ORDER,
          at(at(pointer, "assessment"), "endedAt"),
          "assessment.endedAt must not be later than issuedAt");
    }

    // evidence first: records resolve their references against these IDs
    // without an evidence array, references cannot be resolved (the array is reported instead)
    List<EvidenceItem> evidence = new ArrayList<>();
    JsonArray evidenceNode = array(o, pointer, "evidence");
    Set<String> evidenceIds = evidenceNode == null ? null : new HashSet<>();
    if (evidenceNode != null && evidenceIds != null) {
      String evidencePointer = at(pointer, "evidence");
      for (int i = 0; i < evidenceNode.elements().size(); i++) {
        JsonValue item = evidenceNode.elements().get(i);
        String itemPointer = JsonPointer.append(evidencePointer, i);
        uniqueId(item, itemPointer, evidenceIds, "evidence");
        EvidenceItem e = readEvidenceItem(item, itemPointer);
        if (e != null) {
          evidence.add(e);
        }
      }
    }

    List<AssertionRecord> assertions = new ArrayList<>();
    JsonArray assertionsNode = array(o, pointer, "assertions");
    if (assertionsNode != null) {
      String assertionsPointer = at(pointer, "assertions");
      if (assertionsNode.elements().isEmpty()) {
        add(ViolationCode.EMPTY_ARRAY, assertionsPointer, "assertions must not be empty");
      }
      Set<String> recordIds = new HashSet<>();
      for (int i = 0; i < assertionsNode.elements().size(); i++) {
        JsonValue element = assertionsNode.elements().get(i);
        String elementPointer = JsonPointer.append(assertionsPointer, i);
        uniqueId(element, elementPointer, recordIds, "record");
        AssertionRecord r = readAssertionRecord(element, elementPointer, evidenceIds);
        if (r != null) {
          assertions.add(r);
        }
      }
    }

    List<String> requiredExtensions = readRequiredExtensions(o, pointer);
    String corrects = httpsUri(o, pointer, "corrects", false);

    return ok(start)
        ? new FitnessReport(
            Objects.requireNonNull(subject),
            Objects.requireNonNull(scope),
            Objects.requireNonNull(coverage),
            Objects.requireNonNull(issuedAt),
            Objects.requireNonNull(assessment),
            assertions,
            evidence,
            requiredExtensions,
            corrects)
        : null;
  }

  /** Records the string {@code id} of an element and reports a repeated one at its pointer. */
  void uniqueId(JsonValue element, String pointer, Set<String> seen, String what) {
    if (element instanceof JsonObject o
        && o.members().get("id") instanceof JsonString id
        && !seen.add(id.value())) {
      add(
          ViolationCode.DUPLICATE_LOCAL_ID,
          at(pointer, "id"),
          what + " ID \"" + id.value() + "\" occurs twice in the report");
    }
  }

  /** The string entries of {@code requiredExtensions}, without reporting anything. */
  static Set<String> declaredExtensions(@Nullable JsonValue body) {
    Set<String> declared = new LinkedHashSet<>();
    if (path(body, "requiredExtensions") instanceof JsonArray a) {
      for (JsonValue e : a.elements()) {
        if (e instanceof JsonString s) {
          declared.add(s.value());
        }
      }
    }
    return declared;
  }

  private @Nullable List<String> readRequiredExtensions(JsonObject o, String pointer) {
    JsonArray a = array(o, pointer, "requiredExtensions");
    if (a == null) {
      return null;
    }
    String arrayPointer = at(pointer, "requiredExtensions");
    if (a.elements().isEmpty()) {
      // §4.1, decided in off-specification#11: omitted when not needed, otherwise non-empty
      add(ViolationCode.EMPTY_ARRAY, arrayPointer, "requiredExtensions must not be empty");
    }
    Set<String> seen = new HashSet<>();
    List<String> entries = new ArrayList<>();
    for (int i = 0; i < a.elements().size(); i++) {
      JsonValue e = a.elements().get(i);
      String entryPointer = JsonPointer.append(arrayPointer, i);
      // §2.2: off-core supports no extension
      add(
          ViolationCode.UNSUPPORTED_EXTENSION,
          entryPointer,
          "off-core supports no extension, found " + describe(e));
      if (!(e instanceof JsonString s)) {
        wrongType(entryPointer, "an extension URI string", e);
        continue;
      }
      addAll(Uris.checkAbsolute(s.value(), entryPointer));
      if (!seen.add(s.value())) {
        add(
            ViolationCode.DUPLICATE_EXTENSION,
            entryPointer,
            "extension \"" + s.value() + "\" is declared twice");
      }
      entries.add(s.value());
    }
    return entries;
  }

  static String describe(JsonValue v) {
    return v instanceof JsonString s ? "\"" + s.value() + "\"" : v.jsonType();
  }

  // ---------------------------------------------------------------- §6.1

  /**
   * Reads a report credential payload (§6.1).
   *
   * @param node the node
   * @param pointer its pointer
   * @return the credential, or {@code null}
   */
  public @Nullable FitnessReportCredential readCredential(JsonValue node, String pointer) {
    int start = out.size();
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(
        o,
        pointer,
        List.of("@context", "id", "type", "issuer", "validFrom", "credentialSubject"),
        List.of("validUntil", "credentialStatus"));
    JsonValue context = o.members().get("@context");
    if (context != null && !context.equals(ReportWriter.CONTEXT)) {
      add(
          ViolationCode.INVALID_CONTEXT,
          at(pointer, "@context"),
          "@context must be the VC v2 context followed by the inline context of §6.1");
    }
    String id = httpsUri(o, pointer, "id", false);
    JsonValue type = o.members().get("type");
    if (type != null && !type.equals(ReportWriter.CREDENTIAL_TYPE)) {
      add(
          ViolationCode.INVALID_CREDENTIAL_TYPE,
          at(pointer, "type"),
          "type must be [\"VerifiableCredential\", \"OffFitnessReportCredential\"]");
    }
    String issuer = httpsUri(o, pointer, "issuer", true);
    Instant validFrom = timestamp(o, pointer, "validFrom");
    Instant validUntil = timestamp(o, pointer, "validUntil");
    if (validFrom != null && validUntil != null && !validUntil.isAfter(validFrom)) {
      add(
          ViolationCode.VALIDITY_ORDER,
          at(pointer, "validUntil"),
          "validUntil must be later than validFrom");
    }
    FitnessReport report = child(o, pointer, "credentialSubject", ReportReader::readSubject);
    if (o.members().containsKey("credentialStatus")
        && !declaredExtensions(path(o, "credentialSubject", "offReport")).contains(Extensions.E4)) {
      // §8.3: credentialStatus needs extension E4; its content is not validated
      add(
          ViolationCode.UNDECLARED_EXTENSION,
          at(pointer, "credentialStatus"),
          "credentialStatus needs extension " + Extensions.E4 + " in requiredExtensions");
    }
    return ok(start)
        ? new FitnessReportCredential(
            Objects.requireNonNull(id),
            Objects.requireNonNull(issuer),
            Objects.requireNonNull(validFrom),
            validUntil,
            Objects.requireNonNull(report))
        : null;
  }

  private @Nullable FitnessReport readSubject(JsonValue node, String pointer) {
    JsonObject o = object(node, pointer);
    if (o == null) {
      return null;
    }
    members(o, pointer, List.of("id", "type", "offReport"), NONE);
    String id = string(o, pointer, "id");
    String type = string(o, pointer, "type");
    if (type != null && !type.equals(ReportWriter.SUBJECT_TYPE)) {
      add(
          ViolationCode.INVALID_ENUM_VALUE,
          at(pointer, "type"),
          "credentialSubject type must be OffAssetSnapshot, found \"" + type + "\"");
    }
    if (id != null
        && path(o, "offReport", "subject", "snapshotId") instanceof JsonString snapshotId
        && !id.equals(snapshotId.value())) {
      add(
          ViolationCode.SUBJECT_ID_MISMATCH,
          at(pointer, "id"),
          "credentialSubject id \""
              + id
              + "\" differs from subject.snapshotId \""
              + snapshotId.value()
              + "\"");
    }
    return child(o, pointer, "offReport", ReportReader::readReport);
  }

  // ---------------------------------------------------------------- shared by PROJ-15 readers

  /** A non-empty string member; an empty string is {@code INVALID_VALUE}. */
  @Nullable String nonEmptyString(JsonObject o, String pointer, String name) {
    String s = string(o, pointer, name);
    if (s != null && s.isEmpty()) {
      add(ViolationCode.INVALID_VALUE, at(pointer, name), name + " must not be empty");
      return null;
    }
    return s;
  }

  /** Checks {@code specVersion} and the fixed {@code type} of a top-level object. */
  void header(JsonObject o, String pointer, String type) {
    String specVersion = string(o, pointer, "specVersion");
    if (specVersion != null) {
      addAll(Identifiers.checkSpecVersion(specVersion, at(pointer, "specVersion")));
    }
    String actual = string(o, pointer, "type");
    if (actual != null && !actual.equals(type)) {
      add(
          ViolationCode.INVALID_ENUM_VALUE,
          at(pointer, "type"),
          "type must be " + type + ", found \"" + actual + "\"");
    }
  }

  /** A duration member (§4.2); a non-number is {@code WRONG_JSON_TYPE}. */
  @Nullable Long duration(JsonObject o, String pointer, String name) {
    JsonValue v = o.members().get(name);
    if (v == null) {
      return null;
    }
    if (!(v instanceof JsonNumber)) {
      wrongType(at(pointer, name), "a number", v);
      return null;
    }
    Validation<Long> d = Durations.parse(v, at(pointer, name));
    addAll(d);
    return d.isValid() ? d.value() : null;
  }

  /** A typed value member (§4.2); a non-object is {@code WRONG_JSON_TYPE}. */
  @Nullable TypedValue typedValue(JsonObject o, String pointer, String name) {
    JsonValue v = o.members().get(name);
    if (v == null) {
      return null;
    }
    if (!(v instanceof JsonObject)) {
      wrongType(at(pointer, name), "a typed value object", v);
      return null;
    }
    Validation<TypedValue> t = TypedValues.parse(v, at(pointer, name));
    addAll(t);
    return t.isValid() ? t.value() : null;
  }

  /**
   * An array member whose elements are read with {@code element}.
   *
   * @param nonEmpty report {@code EMPTY_ARRAY} for {@code []}
   * @param unique report {@code DUPLICATE_ENTRY} at the second of two equal JSON elements
   * @return the elements read without violations, or {@code null} if the member is absent or not an
   *     array
   */
  <T> @Nullable List<T> list(
      JsonObject o,
      String pointer,
      String name,
      boolean nonEmpty,
      boolean unique,
      Check<T> element) {
    JsonArray a = array(o, pointer, name);
    if (a == null) {
      return null;
    }
    String arrayPointer = at(pointer, name);
    if (nonEmpty && a.elements().isEmpty()) {
      add(ViolationCode.EMPTY_ARRAY, arrayPointer, name + " must not be empty");
    }
    Set<JsonValue> seen = new HashSet<>();
    List<T> values = new ArrayList<>();
    for (int i = 0; i < a.elements().size(); i++) {
      JsonValue e = a.elements().get(i);
      String elementPointer = JsonPointer.append(arrayPointer, i);
      if (unique && !seen.add(e)) {
        add(
            ViolationCode.DUPLICATE_ENTRY,
            elementPointer,
            name + " contains this entry twice: " + describe(e));
      }
      T value = element.read(this, e, elementPointer);
      if (value != null) {
        values.add(value);
      }
    }
    return values;
  }

  /** An element that must be a string; returns it or reports {@code WRONG_JSON_TYPE}. */
  @Nullable String stringElement(JsonValue e, String pointer) {
    if (e instanceof JsonString s) {
      return s.value();
    }
    wrongType(pointer, "a string", e);
    return null;
  }

  /** An element that must be an HTTPS URI string (fragment allowed). */
  @Nullable String httpsElement(JsonValue e, String pointer) {
    String s = stringElement(e, pointer);
    if (s == null) {
      return null;
    }
    Validation<String> v = Uris.checkHttps(s, pointer);
    addAll(v);
    return v.isValid() ? s : null;
  }

  /**
   * {@code requiredExtensions} of a profile, policy or request (§2.2, §4.1): when present it is
   * non-empty ({@code EMPTY_ARRAY}, §4.1 decided in off-specification#11); each entry is {@code
   * UNSUPPORTED_EXTENSION}, must be an absolute URI string and unique ({@code DUPLICATE_ENTRY}).
   */
  @Nullable List<String> extensionDeclarations(JsonObject o, String pointer) {
    return list(
        o,
        pointer,
        "requiredExtensions",
        true,
        true,
        (r, e, p) -> {
          // §2.2: off-core supports no extension
          r.add(
              ViolationCode.UNSUPPORTED_EXTENSION,
              p,
              "off-core supports no extension, found " + describe(e));
          String s = r.stringElement(e, p);
          if (s == null) {
            return null;
          }
          Validation<String> v = Uris.checkAbsolute(s, p);
          r.addAll(v);
          return v.isValid() ? s : null;
        });
  }

  /** The string entries of {@code requiredExtensions} of an object, without reporting anything. */
  static Set<String> declared(JsonObject o) {
    return declaredExtensions(o);
  }

  /** Reports an extension field used without its declaration (§2.2). */
  void undeclared(String pointer, String what, String extension) {
    add(
        ViolationCode.UNDECLARED_EXTENSION,
        pointer,
        what + " needs extension " + extension + " in requiredExtensions");
  }
}
