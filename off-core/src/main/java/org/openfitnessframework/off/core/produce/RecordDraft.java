package org.openfitnessframework.off.core.produce;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.model.Outcome;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.ResultReason;
import org.openfitnessframework.off.core.model.TestResult;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * An immutable draft of an {@link AssertionRecord} started with {@link Records} (OFF 0.3 §6.3).
 *
 * <p>Every method returns a new draft; a draft is never modified and can be shared between threads.
 * The short forms fill in the result of a {@code test} record ({@link #passed}, {@link #failed},
 * {@link #cantTell}, {@link #inapplicable}, {@link #untested}) or the status and value of a {@code
 * measurement} record ({@link #completed}, {@link #error}, {@link #inconclusive}, {@link
 * #notExecuted}, {@link #inapplicable}). A test short form clears {@code executionStatus} and
 * {@code value}; a measurement short form clears {@code result}.
 *
 * <p>{@link #build()} runs exactly the checks of {@link AssertionRecord.Builder#build()}; a short
 * form of the other kind, a missing result or an invalid {@code id} are reported there ({@code
 * RECORD_FORM_MISMATCH}, {@code MISSING_MEMBER}, {@code INVALID_LOCAL_ID}, …).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public final class RecordDraft {

  private final String id;
  private final RecordKind kind;
  private final ArtifactRef definition;
  private final JsonObject parameters;
  private final @Nullable String assertedBy;
  private final @Nullable TestResult result;
  private final @Nullable ExecutionStatus executionStatus;
  private final @Nullable TypedValue value;
  private final @Nullable JsonObject details;
  private final List<String> evidence;
  private final List<String> limitations;

  private RecordDraft(
      String id,
      RecordKind kind,
      ArtifactRef definition,
      JsonObject parameters,
      @Nullable String assertedBy,
      @Nullable TestResult result,
      @Nullable ExecutionStatus executionStatus,
      @Nullable TypedValue value,
      @Nullable JsonObject details,
      List<String> evidence,
      List<String> limitations) {
    this.id = id;
    this.kind = kind;
    this.definition = definition;
    this.parameters = parameters;
    this.assertedBy = assertedBy;
    this.result = result;
    this.executionStatus = executionStatus;
    this.value = value;
    this.details = details;
    this.evidence = evidence;
    this.limitations = limitations;
  }

  static RecordDraft of(String id, RecordKind kind, ArtifactRef definition, JsonObject parameters) {
    return new RecordDraft(
        id, kind, definition, parameters, null, null, null, null, null, List.of(), List.of());
  }

  /**
   * Returns the local record identifier.
   *
   * @return the id
   */
  public String id() {
    return id;
  }

  /**
   * Returns the record kind.
   *
   * @return the kind
   */
  public RecordKind kind() {
    return kind;
  }

  /**
   * Returns the copied {@code statement.definition}.
   *
   * @return the definition
   */
  public ArtifactRef definition() {
    return definition;
  }

  /**
   * Returns the copied {@code statement.parameters}.
   *
   * @return the parameters
   */
  public JsonObject parameters() {
    return parameters;
  }

  // ------------------------------------------------------------------ test short forms

  /**
   * Test result {@code earl:passed}.
   *
   * @return the new draft
   */
  public RecordDraft passed() {
    return test(new TestResult(Outcome.PASSED, null));
  }

  /**
   * Test result {@code earl:failed}.
   *
   * @return the new draft
   */
  public RecordDraft failed() {
    return test(new TestResult(Outcome.FAILED, null));
  }

  /**
   * Test result {@code earl:cantTell} without reason.
   *
   * @return the new draft
   */
  public RecordDraft cantTell() {
    return test(new TestResult(Outcome.CANT_TELL, null));
  }

  /**
   * Test result {@code earl:cantTell} with a reason ({@code EXECUTION_ERROR} or {@code
   * INCONCLUSIVE}).
   *
   * @param reason the reason
   * @return the new draft
   */
  public RecordDraft cantTell(ResultReason reason) {
    return test(new TestResult(Outcome.CANT_TELL, Objects.requireNonNull(reason, "reason")));
  }

  /**
   * Test result {@code earl:untested}.
   *
   * @return the new draft
   */
  public RecordDraft untested() {
    return test(new TestResult(Outcome.UNTESTED, null));
  }

  /**
   * Inapplicable: for a {@code test} draft the result {@code earl:inapplicable}, for a {@code
   * measurement} draft the status {@code inapplicable} without value.
   *
   * @return the new draft
   */
  public RecordDraft inapplicable() {
    return kind == RecordKind.TEST
        ? test(new TestResult(Outcome.INAPPLICABLE, null))
        : measurement(ExecutionStatus.INAPPLICABLE, null);
  }

  // ------------------------------------------------------------------ measurement short forms

  /**
   * Status {@code completed} with a typed value; {@code details} stay as they are.
   *
   * @param value the measured value
   * @return the new draft
   */
  public RecordDraft completed(TypedValue value) {
    return measurement(ExecutionStatus.COMPLETED, Objects.requireNonNull(value, "value"));
  }

  /**
   * Status {@code completed} with a typed value and definition-specific {@code details}.
   *
   * @param value the measured value
   * @param details the details
   * @return the new draft
   */
  public RecordDraft completed(TypedValue value, JsonObject details) {
    return completed(value).details(Objects.requireNonNull(details, "details"));
  }

  /**
   * Status {@code error} without value.
   *
   * @return the new draft
   */
  public RecordDraft error() {
    return measurement(ExecutionStatus.ERROR, null);
  }

  /**
   * Status {@code inconclusive} without value.
   *
   * @return the new draft
   */
  public RecordDraft inconclusive() {
    return measurement(ExecutionStatus.INCONCLUSIVE, null);
  }

  /**
   * Status {@code notExecuted} without value.
   *
   * @return the new draft
   */
  public RecordDraft notExecuted() {
    return measurement(ExecutionStatus.NOT_EXECUTED, null);
  }

  // ------------------------------------------------------------------ optional members

  /**
   * Sets the local evidence IDs.
   *
   * @param evidence the IDs, copied
   * @return the new draft
   */
  public RecordDraft evidence(List<String> evidence) {
    return new RecordDraft(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        result,
        executionStatus,
        value,
        details,
        List.copyOf(evidence),
        limitations);
  }

  /**
   * Sets the free-text limitations.
   *
   * @param limitations the lines, copied
   * @return the new draft
   */
  public RecordDraft limitations(List<String> limitations) {
    return new RecordDraft(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        result,
        executionStatus,
        value,
        details,
        evidence,
        List.copyOf(limitations));
  }

  /**
   * Sets the assertor.
   *
   * @param assertedBy an absolute URI, {@code null} for absent
   * @return the new draft
   */
  public RecordDraft assertedBy(@Nullable String assertedBy) {
    return new RecordDraft(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        result,
        executionStatus,
        value,
        details,
        evidence,
        limitations);
  }

  /**
   * Sets the definition-specific details.
   *
   * @param details the details, {@code null} for absent
   * @return the new draft
   */
  public RecordDraft details(@Nullable JsonObject details) {
    return new RecordDraft(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        result,
        executionStatus,
        value,
        details,
        evidence,
        limitations);
  }

  /**
   * Builds the record with the checks of {@link AssertionRecord.Builder#build()} (PROJ-4).
   *
   * @return the record or all violations
   */
  public Validation<AssertionRecord> build() {
    return AssertionRecord.builder()
        .id(id)
        .kind(kind)
        .definition(definition)
        .parameters(parameters)
        .assertedBy(assertedBy)
        .result(result)
        .executionStatus(executionStatus)
        .value(value)
        .details(details)
        .evidence(evidence)
        .limitations(limitations)
        .build();
  }

  private RecordDraft test(TestResult result) {
    return new RecordDraft(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        result,
        null,
        null,
        details,
        evidence,
        limitations);
  }

  private RecordDraft measurement(ExecutionStatus status, @Nullable TypedValue value) {
    return new RecordDraft(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        null,
        status,
        value,
        details,
        evidence,
        limitations);
  }
}
