/**
 * Entry points, implementation facts and the shared result model of OFF Core.
 *
 * <p>{@link org.openfitnessframework.off.core.Validation}, {@link
 * org.openfitnessframework.off.core.Violation} and {@link
 * org.openfitnessframework.off.core.ViolationCode} are the error model of every check in off-core
 * (OFF 0.3 §4.1). Subpackages per area: {@code json} (strict JSON, §4.1), {@code value} (typed
 * values, identifiers, timestamps, §4.1/§4.2); further areas are added by the features in {@code
 * features/INDEX.md}.
 */
@NullMarked
package org.openfitnessframework.off.core;

import org.jspecify.annotations.NullMarked;
