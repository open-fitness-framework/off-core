/**
 * Artifact resolution with digest verification (OFF 0.3 §4.3).
 *
 * <p>An {@link org.openfitnessframework.off.core.resolve.ArtifactResolver} only finds bytes; {@link
 * org.openfitnessframework.off.core.resolve.VerifiedResolution} asks a chain of resolvers, enforces
 * a size limit and checks the digest, so callers never see unverified bytes. Three resolvers are
 * included: {@link org.openfitnessframework.off.core.resolve.InMemoryResolver}, {@link
 * org.openfitnessframework.off.core.resolve.LocalDirectoryResolver} (directory with {@code
 * artifacts.json}) and {@link org.openfitnessframework.off.core.resolve.ContentAddressedResolver}
 * (directory with {@code sha-256/<hex>} files).
 *
 * <p>Nothing here uses the network, the clock, a cache or global mutable state; only the two
 * directory resolvers access files. All types are safe to use from several threads.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
@NullMarked
package org.openfitnessframework.off.core.resolve;

import org.jspecify.annotations.NullMarked;
