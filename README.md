# off-core

off-core is the shared Java library of the [Open Fitness Framework (OFF)](https://github.com/open-fitness-framework/off-specification) reference implementation. Everything that must behave identically across the [off-engine](https://github.com/open-fitness-framework/off-engine), [off-catalogue](https://github.com/open-fitness-framework/off-catalogue) and [off-evaluator](https://github.com/open-fitness-framework/off-evaluator) lives here. Other tools and agents can embed it too.

off-core provides:

- **the data model:** immutable types for all OFF objects, with strict JSON parsing, typed values, exact decimal comparison and validation of every specification rule;
- **canonicalisation and digests:** RFC 8785 JCS for parameter equality, SHA-256 artifact digests, and an artifact resolver interface with in-memory and local-directory implementations;
- **signatures:** building report credentials (VC 2.0, ES256 JWS) through a pluggable signer, and strict verification with keys taken only from the trust policy;
- **trust and definitions:** trust policy matching, the combination of profile and policy evidence constraints, generic checks of assertion definitions, and a plug-in interface for definition-specific semantics;
- **deterministic evaluation:** the specification's evaluation procedure as a pure function, from an evaluation request to a fitness decision with complete traces;
- **producer helpers** that prevent invalid reports, requests and profiles;
- **a conformance adapter** that lets [off-conformance](https://github.com/open-fitness-framework/off-conformance) test the library.

off-core contains no network code and no domain-specific checks. The first version covers the OFF core; objects that declare an extension are rejected with UNSUPPORTED_EXTENSION.

**License:** [Apache License 2.0](LICENSE).

**Status:** the OFF core of specification `0.3-draft` is implemented; the first release is `0.1.0`. Changes are listed in the [changelog](CHANGELOG.md).

## Using off-core

off-core is published on Maven Central (Java 21 or newer). Replace `0.1.0` with the [latest version](https://central.sonatype.com/artifact/org.open-fitness-framework/off-core).

Maven:

```xml
<dependency>
  <groupId>org.open-fitness-framework</groupId>
  <artifactId>off-core</artifactId>
  <version>0.1.0</version>
</dependency>
```

Gradle (Kotlin DSL):

```kotlin
implementation("org.open-fitness-framework:off-core:0.1.0")
```

Gradle (Groovy DSL):

```groovy
implementation 'org.open-fitness-framework:off-core:0.1.0'
```

Every release comes with sources and javadoc JARs, GPG signatures and a CycloneDX SBOM (classifier `cyclonedx`).

## Running the conformance adapter

The adapter is published as a runnable JAR with all dependencies (classifier `all`), on Maven Central and on the [GitHub Release](https://github.com/open-fitness-framework/off-core/releases) of each version:

```sh
VERSION=0.1.0
curl -fLO "https://repo.maven.apache.org/maven2/org/open-fitness-framework/off-conformance-adapter/$VERSION/off-conformance-adapter-$VERSION-all.jar"
java -jar "off-conformance-adapter-$VERSION-all.jar" info --out info.json
```

Or with Maven: `mvn dependency:copy -Dartifact=org.open-fitness-framework:off-conformance-adapter:$VERSION:jar:all -DoutputDirectory=.`

The module `off-conformance-adapter` is the CLI that the [off-conformance](https://github.com/open-fitness-framework/off-conformance) suite runs (PROJ-13). Commands: `evaluate|verify|validate|sign --case <dir> --out <file>` and `info --out <file>`, each optionally with `--pretty`. The result is written only to `--out` (JCS JSON; `sign` writes the JWS); stdout stays empty. Exit codes: `0` result written, `2` usage error or invalid case content, `3` internal error. It implements version 1 of the off-conformance [adapter protocol](https://github.com/open-fitness-framework/off-conformance/blob/main/docs/adapter-protocol.md) and reports it as `protocolVersion` in `info`; details in [the design](features/PROJ-13-conformance-adapter/design.md).

CI runs a pinned release of the off-conformance suite against the adapter on every pull request (`.github/workflows/conformance.yml`). To run it locally after `./mvnw -B package`: `.github/scripts/run-conformance --report-dir target/conformance-report` (needs `gh`, `uv` and `java`; the version and how to bump it are in `docs/operations.md`).

To build it from source and run a sample case:

```sh
./mvnw -B package
off-conformance-adapter/bin/off-conformance-adapter info --out info.json
off-conformance-adapter/bin/off-conformance-adapter evaluate \
  --case off-conformance-adapter/src/test/resources/cases/evaluate-appendix-a --out decision.json --pretty
```

## Verifying a release

**GPG signature** (every file on Maven Central has a `.asc`). The release key is published on `keys.openpgp.org` and `keyserver.ubuntu.com`:

```sh
curl -fLO "https://repo.maven.apache.org/maven2/org/open-fitness-framework/off-core/$VERSION/off-core-$VERSION.jar"
curl -fLO "https://repo.maven.apache.org/maven2/org/open-fitness-framework/off-core/$VERSION/off-core-$VERSION.jar.asc"
gpg --keyserver hkps://keys.openpgp.org --auto-key-retrieve --verify "off-core-$VERSION.jar.asc" "off-core-$VERSION.jar"
```

The signature is made by the CI signing subkey of the off-core release key; `gpg` shows the primary key's fingerprint as the signer.

**Checksums:** each GitHub Release has a `SHA256SUMS` file covering the files attached to it (the runnable adapter JAR `off-conformance-adapter-$VERSION-all.jar`). JARs from Maven Central are verified with their GPG signature (above) and their build provenance (below); Central also serves `.sha1` and `.md5` files next to each of them.

```sh
gh release download "v$VERSION" --repo open-fitness-framework/off-core --pattern "off-conformance-adapter-*" --pattern SHA256SUMS
sha256sum --check SHA256SUMS
```

Up to 0.1.0, `SHA256SUMS` also listed the main, sources and javadoc JARs.

**Build provenance:** every JAR on Maven Central and the runnable adapter JAR have a GitHub artifact attestation. It proves that the file was built from this repository's tagged commit by its release workflow. Since 0.1.1 that workflow runs the shared release component of [factory-pipelines](https://github.com/thorsten-reitz/factory-pipelines), which signs the attestation, so name it as the signer:

```sh
gh attestation verify "off-core-$VERSION.jar" --repo open-fitness-framework/off-core \
  --signer-repo thorsten-reitz/factory-pipelines
```

For 0.1.0, leave out `--signer-repo`: it was attested by this repository's own workflow.

## Releasing

Maintainers: see the release runbook in [`docs/operations.md`](docs/operations.md) (section 10).
