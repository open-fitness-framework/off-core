/**
 * Values of OFF objects: absolute and HTTPS URIs, local identifiers and {@code specVersion} (OFF
 * 0.3 §4.1), typed values with exact, type- and unit-safe comparison, timestamps and durations (OFF
 * 0.3 §4.2).
 *
 * <p>Every check is a pure function that returns a {@link
 * org.openfitnessframework.off.core.Validation} and takes the JSON Pointer of the checked value, so
 * callers can report exact locations.
 */
@NullMarked
package org.openfitnessframework.off.core.value;

import org.jspecify.annotations.NullMarked;
