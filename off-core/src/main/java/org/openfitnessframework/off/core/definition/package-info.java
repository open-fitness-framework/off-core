/**
 * Supported assertion definitions, their generic checks and the plug-in SPI (OFF 0.3 §5.2, §6.3,
 * §7.1, §7.3).
 *
 * <p>An implementer declares exactly which definitions it understands with {@link
 * org.openfitnessframework.off.core.definition.SupportedDefinitions}: one entry per exact {@code
 * ArtifactRef}, with the verified definition bytes and either a {@link
 * org.openfitnessframework.off.core.definition.DefinitionPlugin} or an explicit "generic only"
 * choice. The set checks records against their definition ({@link
 * org.openfitnessframework.off.core.definition.RecordCheck}) and a profile's requirements against
 * theirs ({@link org.openfitnessframework.off.core.definition.CheckedProfile}). Plug-ins can only
 * report problems; they never set outcomes, condition results or decisions.
 *
 * <p>Nothing here uses the network, the file system, the clock or global mutable state. Parameter
 * schemas are compiled once when the set is built; remote {@code $ref}s are rejected, never loaded.
 * All types are immutable and safe to use from several threads.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2, §6.3,
 *     §7.1, §7.3</a>
 */
@NullMarked
package org.openfitnessframework.off.core.definition;

import org.jspecify.annotations.NullMarked;
