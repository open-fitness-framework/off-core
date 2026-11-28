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
 * <p>The decided specification rules are linked where they are implemented: unknown members are
 * rejected everywhere except in {@code parameters}, {@code details}, {@code parameterSchema} and
 * {@code classification} (§4.1, decided in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/10">off-specification#10</a>);
 * identifier formats (§4.4, §6.2), {@code result.reason} (§6.3), {@code mediaType} syntax (§6.4),
 * the mapping of structural codes to {@code INVALID_VALUE} (§6.3), {@code classification} as a free
 * JSON object (§5.1), extension members in decisions (§11) and non-empty {@code requiredExtensions}
 * in every object (§4.1), all decided in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>.
 */
@NullMarked
package org.openfitnessframework.off.core.model;

import org.jspecify.annotations.NullMarked;
