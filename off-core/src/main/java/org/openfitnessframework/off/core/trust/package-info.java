/**
 * The semantics of the local trust policy as pure functions (OFF 0.3 §5.3, §8.2): the key lookup
 * for verification, definition authorization per issuer, the effective evidence constraints of
 * profile and policy combined, and the admission check of a record against them.
 *
 * <p>Entry point is {@link org.openfitnessframework.off.core.trust.TrustPolicies}. Every failed
 * check is a {@link org.openfitnessframework.off.core.trust.TrustReason} whose code is the
 * specification's reason code. Nothing here uses the network, files, the clock or global mutable
 * state; {@code evaluatedAt} is always passed in.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3, §8.2</a>
 */
@NullMarked
package org.openfitnessframework.off.core.trust;

import org.jspecify.annotations.NullMarked;
