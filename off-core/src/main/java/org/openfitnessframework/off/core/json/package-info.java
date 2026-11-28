/**
 * Strict reading of OFF JSON (OFF 0.3 §4.1).
 *
 * <p>{@link org.openfitnessframework.off.core.json.OffJson} reads UTF-8 bytes into a {@link
 * org.openfitnessframework.off.core.json.JsonValue} tree that keeps the exact number text and the
 * exact code points of every string, and rejects everything §4.1 forbids: invalid UTF-8, byte order
 * marks, lone surrogates, duplicate member names, non-JSON syntax and documents above the {@link
 * org.openfitnessframework.off.core.json.JsonLimits}. {@link
 * org.openfitnessframework.off.core.json.JsonNumbers} checks integer-only subtrees ({@code
 * parameters}, {@code details}).
 */
@NullMarked
package org.openfitnessframework.off.core.json;

import org.jspecify.annotations.NullMarked;
