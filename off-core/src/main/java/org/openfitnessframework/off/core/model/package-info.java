/**
 * The OFF object model: shared types (OFF 0.3 §4.3–§4.5), fitness report credentials (OFF 0.3
 * §6.1–§6.4), fitness profiles (§5), assertion definitions (§7.1), trust policies (§8.2),
 * evaluation requests (§9) and fitness decisions (§11), with the extension rules of §2.2.
 *
 * <p>Every type is an immutable record. Objects are read from a JSON tree (or bytes) with {@code
 * read}, built in code with {@code builder()} or {@code of(...)}, and converted back with {@code
 * toJson()}. Reading and building run exactly the same checks and return a {@link
 * org.openfitnessframework.off.core.Validation} with every violation, ordered by document position
 * and code; record constructors throw {@link IllegalArgumentException} for invalid components, so
 * an invalid model object cannot exist.
 *
 * <p>Interim behaviour for open specification issues is linked where it is implemented: unknown
 * members are rejected everywhere except in {@code parameters}, {@code details}, {@code
 * parameterSchema} and {@code classification} (<a
 * href="https://github.com/open-fitness-framework/off-specification/issues/10">off-specification#10</a>);
 * identifier formats, {@code result.reason}, {@code mediaType} syntax and the provisional mapping
 * of structural codes to {@code INVALID_VALUE} (<a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>).
 */
@NullMarked
package org.openfitnessframework.off.core.model;

import org.jspecify.annotations.NullMarked;
