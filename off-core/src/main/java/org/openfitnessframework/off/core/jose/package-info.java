/**
 * The JOSE binding of fitness report credentials (OFF 0.3 §6.1, §8.1): ES256 signing through the
 * {@link org.openfitnessframework.off.core.jose.Signer} SPI and strict verification against a
 * {@link org.openfitnessframework.off.core.jose.KeyLookup}.
 *
 * <p>{@link org.openfitnessframework.off.core.jose.ReportSigner} writes header and payload as JCS
 * and checks its own signature; {@link org.openfitnessframework.off.core.jose.ReportVerifier}
 * rejects every form §8.1 forbids and verifies the original bytes. Only the JDK's crypto is used;
 * nothing here uses the network, files, the clock or global mutable state.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.1, §8.1</a>
 */
@NullMarked
package org.openfitnessframework.off.core.jose;

import org.jspecify.annotations.NullMarked;
