package org.openfitnessframework.off.core.definition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.definition.internal.CompiledSchema;
import org.openfitnessframework.off.core.definition.internal.Pointers;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.ValueRange;
import org.openfitnessframework.off.core.resolve.Resolution;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.TypedValues;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * The explicitly declared set of assertion definitions an implementation supports, with the generic
 * checks of records (OFF 0.3 §6.3, §7.1) and requirements (§5.2, §7.1) against them.
 *
 * <p>A definition is supported only for an exact match of {@code id} and digest. Every other
 * definition, including another version or the same {@code id} with another digest, is unsupported.
 * The set is immutable and safe to use from several threads; each {@code parameterSchema} is
 * compiled once in {@link #build}.
 *
 * <p>Violation codes of {@link #build} and {@link #resolve}, at {@code /<entry index>} followed by
 * the pointer inside the definition document: {@code DIGEST_MISMATCH}, the codes of {@link
 * AssertionDefinition#read(byte[])}, {@code DEFINITION_ID_MISMATCH} (at {@code /<i>/id}), {@code
 * DUPLICATE_ENTRY}, {@code PLUGIN_MISMATCH}, {@code INVALID_VALUE} (neither or both of plug-in and
 * "generic only"), {@code UNRESOLVABLE_SCHEMA_REFERENCE}, {@code INVALID_SCHEMA}, {@code
 * RESOURCE_LIMIT}; {@link #resolve} adds {@code NOT_FOUND}. These are configuration errors of the
 * set without a spec reason code (except as documented by the code).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2, §6.3,
 *     §7.1</a>
 */
public final class SupportedDefinitions {

  /** Orders problems by pointer, then code, then message. */
  private static final Comparator<Violation> ORDER =
      Comparator.comparing(Violation::pointer)
          .thenComparing(v -> v.code().name())
          .thenComparing(Violation::message);

  private static final Set<ViolationCode> RECORD_CODES =
      Set.of(ViolationCode.INVALID_VALUE, ViolationCode.UNIT_MISMATCH, ViolationCode.INCONCLUSIVE);

  private static final Set<ViolationCode> REQUIREMENT_CODES =
      Set.of(ViolationCode.INVALID_VALUE, ViolationCode.UNIT_MISMATCH);

  private final Map<ArtifactRef, SupportedDefinition> byRef;
  private final List<SupportedDefinition> sorted;

  private SupportedDefinitions(Map<ArtifactRef, SupportedDefinition> byRef) {
    this.byRef = Map.copyOf(byRef);
    this.sorted =
        byRef.values().stream()
            .sorted(
                Comparator.comparing((SupportedDefinition d) -> d.ref().id())
                    .thenComparing(d -> d.ref().digest().value()))
            .toList();
  }

  /**
   * Builds the set from entries with verified definition bytes.
   *
   * <p>An empty list gives a valid, empty set.
   *
   * @param entries the entries
   * @return the set, or all violations of all entries in list order
   */
  public static Validation<SupportedDefinitions> build(List<DefinitionEntry> entries) {
    List<DefinitionEntry> copy = List.copyOf(entries);
    Builder builder = new Builder();
    for (int i = 0; i < copy.size(); i++) {
      DefinitionEntry entry = copy.get(i);
      builder.add(i, entry.ref(), entry.plugin().orElse(null), entry.isGenericOnly(), entry, null);
    }
    return builder.result();
  }

  /**
   * Builds the set by resolving each declaration with PROJ-5 verified resolution (OFF 0.3 §4.3).
   *
   * <p>Adds {@code NOT_FOUND}, {@code DIGEST_MISMATCH} or {@code RESOURCE_LIMIT} at {@code /<i>}
   * for a declaration that cannot be resolved; verified bytes are checked as in {@link #build}.
   *
   * @param resolution the verified resolution
   * @param declarations the declarations
   * @return the set, or all violations
   * @throws org.openfitnessframework.off.core.OffException if a resolver fails with an I/O error
   */
  public static Validation<SupportedDefinitions> resolve(
      VerifiedResolution resolution, List<DefinitionDeclaration> declarations) {
    Objects.requireNonNull(resolution, "resolution");
    List<DefinitionDeclaration> copy = List.copyOf(declarations);
    Builder builder = new Builder();
    for (int i = 0; i < copy.size(); i++) {
      DefinitionDeclaration declaration = copy.get(i);
      String pointer = JsonPointer.append("", i);
      DefinitionEntry entry = null;
      Violation problem =
          switch (resolution.resolve(declaration.ref())) {
            case Resolution.Verified verified -> {
              entry = declaration.withBytes(verified.bytes());
              yield null;
            }
            case Resolution.NotFound notFound ->
                new Violation(ViolationCode.NOT_FOUND, pointer, notFound.message());
            case Resolution.DigestMismatch mismatch ->
                new Violation(ViolationCode.DIGEST_MISMATCH, pointer, mismatch.message());
            case Resolution.ResourceLimit limit ->
                new Violation(ViolationCode.RESOURCE_LIMIT, pointer, limit.message());
          };
      builder.add(
          i,
          declaration.ref(),
          declaration.plugin().orElse(null),
          declaration.isGenericOnly(),
          entry,
          problem);
    }
    return builder.result();
  }

  /**
   * Tells whether a definition is supported: exact match of {@code id} and digest.
   *
   * @param ref the reference
   * @return {@code true} if supported
   */
  public boolean isSupported(ArtifactRef ref) {
    return byRef.containsKey(Objects.requireNonNull(ref, "ref"));
  }

  /**
   * Finds a supported definition by exact reference.
   *
   * @param ref the reference
   * @return the supported definition, or empty
   */
  public Optional<SupportedDefinition> find(ArtifactRef ref) {
    return Optional.ofNullable(byRef.get(Objects.requireNonNull(ref, "ref")));
  }

  /**
   * Lists the supported definitions, ordered by {@code id}, then digest value; each is marked
   * "plug-in" or "generic only" by {@link SupportedDefinition#isGenericOnly()}.
   *
   * @return the definitions
   */
  public List<SupportedDefinition> supported() {
    return sorted;
  }

  /**
   * Checks a record against its definition (OFF 0.3 §6.3, §7.1).
   *
   * <p>Unsupported definition: {@link RecordCheck.Unsupported}, nothing else runs. Otherwise all
   * generic problems are collected, with pointers relative to the record:
   *
   * <ul>
   *   <li>{@code KIND_MISMATCH} at {@code /kind};
   *   <li>{@code SCHEMA_VIOLATION} at {@code /parameters…} for every kind and status;
   *   <li>only for a completed measurement: {@code VALUE_TYPE_MISMATCH} or {@code UNIT_MISMATCH} at
   *       {@code /value}; if type and unit match, {@code OUT_OF_RANGE} at {@code /value} (inclusive
   *       bounds, exact comparison); {@code MISSING_REQUIRED_DETAIL} at {@code /details} (or {@code
   *       ""} without {@code details}) per missing member.
   * </ul>
   *
   * <p>Only if there is no generic problem and the definition has a plug-in, the plug-in's record
   * check runs (codes {@code INVALID_VALUE}, {@code UNIT_MISMATCH}, {@code INCONCLUSIVE}, or {@code
   * PLUGIN_FAILURE} at {@code ""}). Problems are ordered by pointer, then code. Never throws
   * because of the record or the plug-in.
   *
   * @param record the record
   * @param context read-only data of the record's report, passed to the plug-in
   * @return unsupported, consistent, or excluded with all problems
   */
  public RecordCheck checkRecord(AssertionRecord record, ReportContext context) {
    Objects.requireNonNull(record, "record");
    Objects.requireNonNull(context, "context");
    SupportedDefinition supported = byRef.get(record.definition());
    if (supported == null) {
      return new RecordCheck.Unsupported(record.definition());
    }
    AssertionDefinition definition = supported.definition();
    List<Violation> problems = new ArrayList<>();
    if (record.kind() != definition.kind()) {
      problems.add(
          new Violation(
              ViolationCode.KIND_MISMATCH,
              "/kind",
              "record kind "
                  + record.kind().specName()
                  + " differs from definition kind "
                  + definition.kind().specName()));
    }
    problems.addAll(supported.schema().validate(record.parameters(), "/parameters"));
    TypedValue value = record.value();
    if (record.kind() == RecordKind.MEASUREMENT
        && record.executionStatus() == ExecutionStatus.COMPLETED
        && value != null
        && definition.kind() == RecordKind.MEASUREMENT) {
      checkValue(value, definition, problems);
      checkDetails(record, definition, problems);
    }
    if (!problems.isEmpty()) {
      return excluded(problems);
    }
    DefinitionPlugin plugin = supported.pluginOrNull();
    if (plugin == null) {
      return new RecordCheck.Consistent();
    }
    List<Violation> pluginProblems =
        runPlugin(
            supported,
            RECORD_CODES,
            record.toJson(),
            "",
            () -> plugin.checkRecord(record, definition, context));
    return pluginProblems.isEmpty() ? new RecordCheck.Consistent() : excluded(pluginProblems);
  }

  /**
   * Checks the requirements of a profile against their supported definitions (OFF 0.3 §5.2, §7.1).
   *
   * <p>Requirements with an unsupported definition are listed in {@link
   * CheckedProfile#unsupported()}; they are not a violation. For every other requirement {@code i}:
   *
   * <ul>
   *   <li>{@code SCHEMA_VIOLATION} at {@code /requirements/<i>/statement/parameters…};
   *   <li>{@code VALUE_TYPE_MISMATCH} at {@code /requirements/<i>/condition/expected} if a {@code
   *       test} definition's {@code expected.type} is not {@code boolean}, or a {@code measurement}
   *       definition's {@code expected.type} differs from {@code valueType} (no coercion);
   *   <li>{@code UNIT_MISMATCH} at the same pointer for a numeric type with another unit;
   *   <li>then, if the definition has a plug-in and there was no problem, the plug-in's requirement
   *       check ({@code INVALID_VALUE}, {@code UNIT_MISMATCH}, or {@code PLUGIN_FAILURE} at {@code
   *       /requirements/<i>}).
   * </ul>
   *
   * <p>{@code expected} outside the definition's {@code range} is not a violation. Every violation
   * makes the profile invalid: spec reason code {@code INVALID_PROFILE} ({@link
   * DefinitionReasonCodes#forRequirement}); the fine-grained code is kept.
   *
   * @param profile the profile
   * @return the checked profile, or all violations over all requirements
   */
  public Validation<CheckedProfile> checkRequirements(FitnessProfile profile) {
    Objects.requireNonNull(profile, "profile");
    List<Requirement> unsupported = new ArrayList<>();
    List<Violation> violations = new ArrayList<>();
    for (int i = 0; i < profile.requirements().size(); i++) {
      Requirement requirement = profile.requirements().get(i);
      SupportedDefinition supported = byRef.get(requirement.statement().definition());
      if (supported == null) {
        unsupported.add(requirement);
        continue;
      }
      String base = JsonPointer.append("/requirements", i);
      List<Violation> problems =
          new ArrayList<>(
              supported
                  .schema()
                  .validate(requirement.statement().parameters(), base + "/statement/parameters"));
      checkExpected(requirement.condition().expected(), supported.definition(), base, problems);
      DefinitionPlugin plugin = supported.pluginOrNull();
      if (problems.isEmpty() && plugin != null) {
        for (Violation v :
            runPlugin(
                supported,
                REQUIREMENT_CODES,
                requirement.toJson(),
                base,
                () -> plugin.checkRequirement(requirement, supported.definition()))) {
          problems.add(v);
        }
      }
      problems.sort(ORDER);
      violations.addAll(problems);
    }
    return violations.isEmpty()
        ? Validation.valid(new CheckedProfile(profile, unsupported))
        : Validation.invalid(violations);
  }

  private static void checkValue(
      TypedValue value, AssertionDefinition definition, List<Violation> problems) {
    ValueType valueType = definition.valueType();
    if (valueType == null) {
      return;
    }
    if (value.type() != valueType) {
      problems.add(
          new Violation(
              ViolationCode.VALUE_TYPE_MISMATCH,
              "/value",
              "value type " + value.type().specName() + " differs from " + valueType.specName()));
      return;
    }
    if (valueType.isNumeric() && !Objects.equals(value.unit(), definition.unit())) {
      problems.add(
          new Violation(
              ViolationCode.UNIT_MISMATCH,
              "/value",
              "unit " + value.unit() + " differs from the definition's unit " + definition.unit()));
      return;
    }
    ValueRange range = definition.range();
    if (range == null) {
      return;
    }
    // the definition was read without violations, so the bounds fit its numeric type and unit
    String unit = Objects.requireNonNull(definition.unit());
    TypedValue minimum = range.minimum(valueType, unit);
    if (minimum != null && isFalse(TypedValues.compare(value, ComparisonOperator.GTE, minimum))) {
      problems.add(
          new Violation(
              ViolationCode.OUT_OF_RANGE,
              "/value",
              "value " + value.value() + " is below the minimum " + minimum.value()));
    }
    TypedValue maximum = range.maximum(valueType, unit);
    if (maximum != null && isFalse(TypedValues.compare(value, ComparisonOperator.LTE, maximum))) {
      problems.add(
          new Violation(
              ViolationCode.OUT_OF_RANGE,
              "/value",
              "value " + value.value() + " is above the maximum " + maximum.value()));
    }
  }

  private static boolean isFalse(Validation<Boolean> comparison) {
    return comparison.isValid() && !comparison.value();
  }

  private static void checkDetails(
      AssertionRecord record, AssertionDefinition definition, List<Violation> problems) {
    Map<String, String> required = definition.requiredDetails();
    if (required == null) {
      return;
    }
    var details = record.details();
    String pointer = details == null ? "" : "/details";
    for (String name : new TreeSet<>(required.keySet())) {
      if (details == null || !details.members().containsKey(name)) {
        problems.add(
            new Violation(
                ViolationCode.MISSING_REQUIRED_DETAIL,
                pointer,
                "details lack the required member " + name));
      }
    }
  }

  private static void checkExpected(
      TypedValue expected, AssertionDefinition definition, String base, List<Violation> problems) {
    ValueType wanted =
        definition.kind() == RecordKind.TEST ? ValueType.BOOLEAN : definition.valueType();
    if (wanted == null) {
      return;
    }
    String pointer = base + "/condition/expected";
    if (expected.type() != wanted) {
      problems.add(
          new Violation(
              ViolationCode.VALUE_TYPE_MISMATCH,
              pointer,
              "expected type "
                  + expected.type().specName()
                  + " differs from "
                  + wanted.specName()
                  + " required by the definition"));
    } else if (wanted.isNumeric() && !Objects.equals(expected.unit(), definition.unit())) {
      problems.add(
          new Violation(
              ViolationCode.UNIT_MISMATCH,
              pointer,
              "expected unit "
                  + expected.unit()
                  + " differs from the definition's unit "
                  + definition.unit()));
    }
  }

  private static RecordCheck excluded(List<Violation> problems) {
    List<Violation> copy = new ArrayList<>(problems);
    copy.sort(ORDER);
    return new RecordCheck.Excluded(copy);
  }

  /** A plug-in call. */
  @FunctionalInterface
  private interface PluginCall {
    @Nullable List<Violation> call();
  }

  /**
   * Runs a plug-in safely: the problems with {@code base} prefixed, or one {@code PLUGIN_FAILURE}
   * at {@code base}.
   */
  private static List<Violation> runPlugin(
      SupportedDefinition supported,
      Set<ViolationCode> allowed,
      JsonValue object,
      String base,
      PluginCall call) {
    List<Violation> result = new ArrayList<>();
    try {
      List<Violation> problems = call.call();
      if (problems == null) {
        return List.of(failure(supported, base, "returned null"));
      }
      for (Violation problem : problems) {
        if (problem == null) {
          return List.of(failure(supported, base, "returned a null problem"));
        }
        if (!allowed.contains(problem.code())) {
          return List.of(
              failure(
                  supported,
                  base,
                  "returned code "
                      + problem.code()
                      + " at \""
                      + problem.pointer()
                      + "\"; allowed codes: "
                      + new TreeSet<>(allowed.stream().map(Enum::name).toList())));
        }
        if (!Pointers.exists(object, problem.pointer())) {
          return List.of(
              failure(
                  supported,
                  base,
                  "returned pointer \"" + problem.pointer() + "\" outside its object"));
        }
        result.add(new Violation(problem.code(), base + problem.pointer(), problem.message()));
      }
    } catch (Throwable t) {
      if (t instanceof VirtualMachineError fatal && !(t instanceof StackOverflowError)) {
        throw fatal;
      }
      return List.of(failure(supported, base, "threw " + t.getClass().getName()));
    }
    return List.copyOf(result);
  }

  private static Violation failure(SupportedDefinition supported, String pointer, String what) {
    ArtifactRef ref = supported.ref();
    return new Violation(
        ViolationCode.PLUGIN_FAILURE,
        pointer,
        "plug-in for " + ref.id() + " (sha-256 " + ref.digest().value() + ") " + what);
  }

  /** Collects the entries and their violations. */
  private static final class Builder {
    private final Map<ArtifactRef, SupportedDefinition> byRef = new LinkedHashMap<>();
    private final Set<ArtifactRef> seen = new HashSet<>();
    private final List<Violation> violations = new ArrayList<>();

    void add(
        int index,
        ArtifactRef ref,
        @Nullable DefinitionPlugin plugin,
        boolean genericOnly,
        @Nullable DefinitionEntry entry,
        @Nullable Violation resolutionProblem) {
      String base = JsonPointer.append("", index);
      List<Violation> problems = new ArrayList<>();
      if (!seen.add(ref)) {
        problems.add(
            new Violation(
                ViolationCode.DUPLICATE_ENTRY,
                base,
                "definition " + ref.id() + " is listed more than once"));
      }
      if ((plugin != null) == genericOnly) {
        problems.add(
            new Violation(
                ViolationCode.INVALID_VALUE,
                base,
                "an entry needs either a plug-in or the \"generic only\" flag, not "
                    + (genericOnly ? "both" : "neither")));
      }
      if (plugin != null) {
        try {
          ArtifactRef declared = plugin.definition();
          if (!ref.equals(declared)) {
            problems.add(
                new Violation(
                    ViolationCode.PLUGIN_MISMATCH,
                    base,
                    "the plug-in declares " + declared + " instead of " + ref));
          }
        } catch (Throwable t) {
          if (t instanceof VirtualMachineError fatal && !(t instanceof StackOverflowError)) {
            throw fatal;
          }
          problems.add(
              new Violation(
                  ViolationCode.PLUGIN_MISMATCH,
                  base,
                  "the plug-in's definition() threw " + t.getClass().getName()));
        }
      }
      if (resolutionProblem != null) {
        problems.add(resolutionProblem);
      }
      AssertionDefinition definition = null;
      CompiledSchema schema = null;
      if (entry != null) {
        byte[] bytes = entry.bytes();
        Validation<byte[]> digest = Digests.verify(ref, bytes);
        if (!digest.isValid()) {
          problems.addAll(prefixed(base, digest.violations()));
        } else {
          Validation<AssertionDefinition> read = AssertionDefinition.read(bytes);
          if (!read.isValid()) {
            problems.addAll(prefixed(base, read.violations()));
          } else {
            definition = read.value();
            if (!definition.id().equals(ref.id())) {
              problems.add(
                  new Violation(
                      ViolationCode.DEFINITION_ID_MISMATCH,
                      base + "/id",
                      "definition id "
                          + definition.id()
                          + " differs from the ArtifactRef id "
                          + ref.id()));
            }
            Validation<CompiledSchema> compiled =
                CompiledSchema.compile(definition.parameterSchema(), base + "/parameterSchema");
            if (compiled.isValid()) {
              schema = compiled.value();
            } else {
              problems.addAll(compiled.violations());
            }
          }
        }
      }
      problems.sort(ORDER);
      violations.addAll(problems);
      if (problems.isEmpty() && definition != null && schema != null) {
        byRef.put(ref, new SupportedDefinition(ref, definition, plugin, schema));
      }
    }

    private static List<Violation> prefixed(String base, List<Violation> violations) {
      List<Violation> result = new ArrayList<>();
      for (Violation v : violations) {
        result.add(new Violation(v.code(), base + v.pointer(), v.message(), v.position()));
      }
      return result;
    }

    Validation<SupportedDefinitions> result() {
      return violations.isEmpty()
          ? Validation.valid(new SupportedDefinitions(byRef))
          : Validation.invalid(violations);
    }
  }
}
