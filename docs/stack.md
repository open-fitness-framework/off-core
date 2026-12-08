# Stack

> Decided with `/init` on 2026-11-28. The Software Factory reads this file before every architecture, build and QA phase and follows it.

- **Language / runtime:** Java, minimum version 21 (`maven.compiler.release=21`); CI tests on Java 21 and 25
- **Framework:** none (plain Java library); multi-module Maven build:
  - parent POM `off-parent`;
  - `off-core`: the library;
  - `off-conformance-adapter`: CLI for `off-conformance`.
- **UI:** none. The adapter is a non-interactive CLI (picocli).
- **Data storage:** none. Artifacts are resolved through the `ArtifactResolver` interface (in-memory, local directory with index, content-addressed directory).
- **Login:** none
- **Libraries (runtime, `off-core`):**
  - Jackson 3 (`tools.jackson.core:jackson-core`, `jackson-databind`). Jackson 3, because networknt `json-schema-validator` 3.x is built on it, and one Jackson generation keeps the dependency tree small;
  - `io.github.erdtman:java-json-canonicalization` (RFC 8785);
  - `com.networknt:json-schema-validator` (JSON Schema 2020-12, remote `$ref` loading off);
  - JSpecify (`@Nullable` annotations).
- **ES256 / JWS:** the JDK's own crypto (`SHA256withECDSAinP1363Format`) plus our own strict compact-JWS parser. No JOSE library at runtime.
- **Tests:** JUnit 5 + AssertJ. Nimbus JOSE+JWT in test scope only, as an independent cross-check of signing and verification. BouncyCastle (`bcprov`) in test scope only, to sign the specification's example reports with deterministic ECDSA (RFC 6979), which the JDK does not provide (PROJ-12).
- **Quality:**
  - Spotless with google-java-format;
  - Error Prone + NullAway;
  - `-Xlint:all -Werror`;
  - JaCoCo (`off-core`: ≥ 90 % line, ≥ 85 % branch coverage);
  - javadoc with doclint;
  - actionlint for workflows (pinned actionlint + shellcheck, checksum-verified, `.github/scripts/actionlint`);
  - reproducible `off-core` JAR (built twice and compared, `.github/scripts/check-reproducible`).
- **Package manager / build:** Maven 3.10 via the Maven Wrapper (`./mvnw`). Versions of all libraries and plugins are properties in the parent POM.
- **Build notes:** Error Prone needs the `--add-exports`/`--add-opens` lines in `.mvn/jvm.config` and `-XDaddTypeAnnotationsToSymbol=true`. google-java-format is pinned to 2.0.0 (1.37.0 failed under Spotless). Runtime libraries are only declared in `dependencyManagement` until the feature that uses them adds them to `off-core`. The off-core version constant (pre-flight evaluator identity, PROJ-11) is generated from `src/main/java-templates` by `templating-maven-plugin`; no resource is read at runtime. `.mvn/maven.config` makes Maven retry rate-limited or unavailable repository requests (HTTP 429, 502, 503, 504) up to 6 times, waiting 10 s × the attempt number unless the server sends `Retry-After` (resolver properties `aether.transport.http.retryHandler.count` / `.interval`). CI caches `~/.m2/repository` and `~/.m2/wrapper` with `actions/cache` and falls back to the previous cache when a `pom.xml` changed (`restore-keys`); `release.yml` runs the release component of factory-pipelines (PROJ-17), which caches the same way in its build stage; its publish stage builds nothing and signs the build stage's files.
- **Dependency updates:** Dependabot (Maven and GitHub Actions)
- **Hosting:** none. Published to Maven Central as `org.open-fitness-framework:off-core` and `org.open-fitness-framework:off-conformance-adapter` (PROJ-14).
- **License:** Apache License 2.0
- **Stack packs:** none (no Java pack exists in the factory). The key conventions are below.

## Conventions

**Coordinates and packages**
- groupId `org.open-fitness-framework`, artifactIds `off-core`, `off-conformance-adapter`. Version `0.1.0-SNAPSHOT` until the first release.
- Base package `org.openfitnessframework.off.core`, JPMS module `org.openfitnessframework.off.core` (`module-info.java` exports only API packages; implementation packages end in `.internal`).
- Subpackages by area:
  - `json`: strict parsing, JCS output;
  - `value`: typed values, timestamps;
  - `model`: OFF object types;
  - `canon`: JCS, digests, `ArtifactRef`;
  - `resolve`: `ArtifactResolver` and implementations;
  - `jose`: payload, signing, verification;
  - `trust`;
  - `definition`: generic checks, plug-in SPI;
  - `eval`;
  - `produce`: builders and producer helpers.
- Adapter: `org.openfitnessframework.off.conformance`.

**Layout**
```
pom.xml                         parent (off-parent): versions, plugins, quality gates
off-core/src/main/java/...      library
off-core/src/test/java/...      unit tests per package
off-core/src/test/resources/    fixtures: spec examples, guides, test keys (never real keys)
off-conformance-adapter/...     CLI
```

**API and code rules** (details in [`docs/design-system.md`](design-system.md))
- Model types are immutable `record`s with defensive copies; builders for types with many fields.
- Parse and validate collect every violation (`Validation<T>`). Evaluation never throws because of bad inputs, and every problem ends up in the `FitnessDecision`. Exceptions only for programming errors and resolver I/O.
- Names follow the specification exactly. Reason codes are the specification's codes. Public types carry Javadoc with the spec section (`§8.1`).
- No network, no clock (`Instant.now()` is forbidden in `off-core`), no global mutable state, no reflection-based plug-in discovery. Plug-ins are passed in explicitly.
- Numbers in OFF values are `BigDecimal`/`BigInteger`, never `double`.
- Everything the library writes is JCS bytes. Verification never re-serialises; it uses the original bytes.
- Every rejection rule of the specification has at least one test that names the spec section in its display name.
- Spec ambiguities: open an issue against `open-fitness-framework/off-specification`, link it in a code comment, do not decide silently.

**Commits:** `type(PROJ-X): description` in English.

## Commands

They are in `.factory/setup.json` (install, checks). `./mvnw -B verify` runs all Maven gates. CI (`.github/workflows/ci.yml`) runs every check from `.factory/setup.json` through `.github/scripts/run-checks` on Java 21 and 25.
