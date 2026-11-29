/**
 * OFF Core: the shared foundation of the Open Fitness Framework (OFF) reference implementation.
 *
 * <p>Implements the OFF core of specification {@value
 * org.openfitnessframework.off.core.OffCore#SPEC_VERSION}.
 */
module org.openfitnessframework.off.core {
  requires static transitive org.jspecify;
  requires com.networknt.schema;
  requires tools.jackson.databind;

  exports org.openfitnessframework.off.core;
  exports org.openfitnessframework.off.core.json;
  exports org.openfitnessframework.off.core.value;
  exports org.openfitnessframework.off.core.model;
  exports org.openfitnessframework.off.core.canon;
  exports org.openfitnessframework.off.core.resolve;
  exports org.openfitnessframework.off.core.jose;
  exports org.openfitnessframework.off.core.definition;
  exports org.openfitnessframework.off.core.trust;
  exports org.openfitnessframework.off.core.eval;
  exports org.openfitnessframework.off.core.produce;
}
