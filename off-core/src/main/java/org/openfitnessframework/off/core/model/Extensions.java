package org.openfitnessframework.off.core.model;

/**
 * The provisional identifiers of the OFF optional extensions (OFF 0.3 §2.2): the OFF namespace
 * followed by {@code extensions/E1} … {@code extensions/E5}.
 *
 * <p>off-core supports none of them: every declared extension makes a report invalid with {@code
 * UNSUPPORTED_EXTENSION}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §2.2</a>
 */
public final class Extensions {

  /** The OFF namespace. */
  public static final String NAMESPACE = "https://www.open-fitness-framework.org/spec/0.3/";

  /** E1: selection scopes and sampled coverage (§4.5.1). */
  public static final String E1 = NAMESPACE + "extensions/E1";

  /** E2: required retrieval of supporting evidence (§5.3.1). */
  public static final String E2 = NAMESPACE + "extensions/E2";

  /** E3: alternative acceptance and advisory requirements (§5.4.1). */
  public static final String E3 = NAMESPACE + "extensions/E3";

  /** E4: credential status (§8.3). */
  public static final String E4 = NAMESPACE + "extensions/E4";

  /** E5: portable replay (§9.1). */
  public static final String E5 = NAMESPACE + "extensions/E5";

  private Extensions() {}
}
