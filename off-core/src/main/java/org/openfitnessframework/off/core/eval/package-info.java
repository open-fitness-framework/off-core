/**
 * The deterministic evaluation (OFF 0.3 §10, §11): validating and resolving the request, profile
 * and authorized trust policy, authenticating every submitted report, checking its subject, scope
 * and time, accounting for duplicates and equivocation (steps 1–5), then matching, admission and
 * aggregation into a fitness decision (steps 6–8).
 *
 * <p>{@link org.openfitnessframework.off.core.eval.Evaluator} turns a pinned request into a
 * decision; its combined call {@link
 * org.openfitnessframework.off.core.eval.Evaluator#evaluateWithInventory} returns the decision
 * together with the report inventory of the same run ({@link
 * org.openfitnessframework.off.core.eval.EvaluationResult}), so every artifact is resolved once.
 * {@link org.openfitnessframework.off.core.eval.EvaluationPreparation} runs steps 1–5 alone; its
 * result is either an {@link org.openfitnessframework.off.core.eval.EvaluationError} or a {@link
 * org.openfitnessframework.off.core.eval.PreparedEvaluation} with a complete report inventory.
 *
 * <p>Each {@link org.openfitnessframework.off.core.eval.InventoryEntry} of an authenticated report
 * exposes a {@link org.openfitnessframework.off.core.eval.ReportSummary} (its {@code id} and {@code
 * issuer}), never the payload bytes, the credential or its records: an evaluation keeps at most one
 * parsed report at a time, and the inventory keeps none. Nothing here uses the network, the clock
 * or global mutable state; artifacts are read only through the resolver passed in, and all limits
 * come from {@link org.openfitnessframework.off.core.eval.EvaluationLimits}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1,
 *     §10.2</a>
 */
@NullMarked
package org.openfitnessframework.off.core.eval;

import org.jspecify.annotations.NullMarked;
