/**
 * Producer helpers (OFF 0.3 §5.2, §6, §8.1, §9, §10, §11): workflow helpers on top of the model
 * builders for those who create reports and evaluation requests.
 *
 * <ul>
 *   <li>{@link org.openfitnessframework.off.core.produce.Records}: records started from a profile
 *       requirement, so that definition and parameters match exactly;
 *   <li>{@link org.openfitnessframework.off.core.produce.EvidenceItems}: evidence items whose
 *       {@code resource.digest} is computed from the artifact bytes;
 *   <li>{@link org.openfitnessframework.off.core.produce.ReportIssuer}: a report credential built,
 *       signed and pinned in one call;
 *   <li>{@link org.openfitnessframework.off.core.produce.RequestAssembler}: an evaluation request
 *       with all digests and an in-memory resolver;
 *   <li>{@link org.openfitnessframework.off.core.produce.Preflight}: a dry run of the real
 *       evaluation before publishing, optionally with a self-generated trust policy.
 * </ul>
 *
 * <p>The helpers add no rules of their own: every object is checked by the PROJ-4/PROJ-15 builders,
 * signing is PROJ-6 and the pre-flight check is the PROJ-10 {@link
 * org.openfitnessframework.off.core.eval.Evaluator}. They are stateless and thread-safe and use no
 * network, file system, clock or global mutable state; identifiers and times are always passed in,
 * except the documented pre-flight URNs.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6, §9,
 *     §10</a>
 */
@NullMarked
package org.openfitnessframework.off.core.produce;

import org.jspecify.annotations.NullMarked;
