/**
 * Canonical JSON (JCS, RFC 8785) and SHA-256 digests (OFF 0.3 §4.1, §4.3).
 *
 * <p>{@link org.openfitnessframework.off.core.canon.Jcs} writes any JSON tree or model object as
 * canonical bytes and compares {@code parameters}; {@link
 * org.openfitnessframework.off.core.canon.Digests} computes byte digests and verifies them against
 * an {@code ArtifactRef}. Nothing here uses the network, the clock, files or global mutable state.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1, §4.3</a>
 */
@NullMarked
package org.openfitnessframework.off.core.canon;

import org.jspecify.annotations.NullMarked;
