/**
 * Steps 1–5 of the deterministic evaluation (OFF 0.3 §10.1, §10.2): validating and resolving the
 * request, profile and authorized trust policy, authenticating every submitted report, checking its
 * subject, scope and time, and accounting for duplicates and equivocation.
 *
 * <p>Entry point is {@link org.openfitnessframework.off.core.eval.EvaluationPreparation}. The
 * result is either an {@link org.openfitnessframework.off.core.eval.EvaluationError} or a {@link
 * org.openfitnessframework.off.core.eval.PreparedEvaluation} with a complete report inventory.
 * Nothing here uses the network, the clock or global mutable state; artifacts are read only through
 * the resolver passed in, and all limits come from {@link
 * org.openfitnessframework.off.core.eval.EvaluationLimits}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1,
 *     §10.2</a>
 */
@NullMarked
package org.openfitnessframework.off.core.eval;

import org.jspecify.annotations.NullMarked;
