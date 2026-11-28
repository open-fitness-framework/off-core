package org.openfitnessframework.off.core.definition;

import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.definition.internal.CompiledSchema;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;

/**
 * One definition of a {@link SupportedDefinitions} set: its exact reference, the parsed document
 * and how it is checked (plug-in or "generic only") (OFF 0.3 §7.1).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1</a>
 */
public final class SupportedDefinition {

  private final ArtifactRef ref;
  private final AssertionDefinition definition;
  private final @Nullable DefinitionPlugin plugin;
  private final CompiledSchema schema;

  SupportedDefinition(
      ArtifactRef ref,
      AssertionDefinition definition,
      @Nullable DefinitionPlugin plugin,
      CompiledSchema schema) {
    this.ref = ref;
    this.definition = definition;
    this.plugin = plugin;
    this.schema = schema;
  }

  /**
   * Returns the exact reference.
   *
   * @return the reference
   */
  public ArtifactRef ref() {
    return ref;
  }

  /**
   * Returns the definition document.
   *
   * @return the definition
   */
  public AssertionDefinition definition() {
    return definition;
  }

  /**
   * Returns the plug-in.
   *
   * @return the plug-in, or empty for "generic only"
   */
  public Optional<DefinitionPlugin> plugin() {
    return Optional.ofNullable(plugin);
  }

  /**
   * Tells whether only the generic checks run for this definition.
   *
   * @return {@code true} for "generic only", {@code false} for "plug-in"
   */
  public boolean isGenericOnly() {
    return plugin == null;
  }

  @Nullable DefinitionPlugin pluginOrNull() {
    return plugin;
  }

  CompiledSchema schema() {
    return schema;
  }

  @Override
  public String toString() {
    return "SupportedDefinition["
        + ref.id()
        + " sha-256 "
        + ref.digest().value()
        + ", "
        + (plugin == null ? "generic only" : "plug-in")
        + "]";
  }
}
