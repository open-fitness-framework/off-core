# Design: PROJ-14 Release to Maven Central

**Spec:** [spec.md](spec.md)

## A) Components
```
Repository
+-- pom.xml (off-parent)
|   +-- every JAR: META-INF/LICENSE (the repository's LICENSE) and a manifest with Implementation-Version
|   +-- profile "release" (only for releases and dry runs)
|       +-- sources JAR and javadoc JAR per module (both with LICENSE and Implementation-Version)
|       +-- CycloneDX SBOM per module (JSON + XML, classifier cyclonedx, compile + runtime scope only)
|       +-- GPG signatures (.asc) with whatever key the job's GPG home holds
|       +-- Central Portal bundle: checksums (.md5, .sha1) and one bundle; never uploaded by Maven
+-- off-conformance-adapter/pom.xml
|   +-- runnable JAR with all dependencies, classifier "all" (Main-Class, Implementation-Version, LICENSE)
+-- scripts/release/                     helpers, the same locally and in the workflow
|   +-- prepare <version>                sets the version in all POMs (+ reproducible timestamp), checks CHANGELOG.md
|   +-- check-version <version>          tag version = every POM version, no SNAPSHOT, CHANGELOG.md section
|   +-- set-version <version>            sets the version in all POMs (used by prepare, dry run, next-snapshot)
|   +-- changelog-section <version>      prints the version's CHANGELOG.md section (release notes)
|   +-- check-jars <version> <jar…>      LICENSE + Implementation-Version in every JAR; runs "info" of the all JAR
|   +-- throwaway-gpg                    creates a temporary GPG home with a fresh key for one run
|   +-- import-signing-key               imports GPG_PRIVATE_KEY, warns (with fingerprint) if it is not a subkey
|   +-- resolve-mode                     release or dry run, version, tag format, tag reachable from main
|   +-- build-bundle                     builds, signs and assembles the bundle (never uploads)
|   +-- check-bundle <bundle.zip>        checks the bundle against the Central rules
|   +-- upload-bundle <bundle.zip>       uploads exactly the checked bundle (automatic publishing), waits
|   +-- next-snapshot <version>          next patch -SNAPSHOT in all POMs + empty "Unreleased" section
|   +-- dry-run [<version>]              the whole dry run in a temporary copy of HEAD
|   +-- tests/                           unit tests of the scripts (new check "release-scripts")
+-- .github/workflows/release.yml        the release workflow (new, project-owned)
|   +-- job "prepare"   mode (release / dry run) and version; tag format; tag reachable from main
|   +-- job "checks"    matrix Java 21 + 25: version + changelog, ./mvnw -B verify, JAR checks, reproducibility (21)
|   +-- job "dry-run"   (dry runs only) throwaway key, bundle, bundle check, bundle kept as artifact
|   +-- job "publish"   (releases only) environment "release": approval, import subkey, sign, check, upload, wait
|   +-- job "github-release"  attestations, SHA256SUMS, GitHub Release with notes and the all JAR
|   +-- job "next-snapshot"   pull request to the next patch -SNAPSHOT
+-- CHANGELOG.md                         new, Keep a Changelog: "Unreleased" and "0.1.0"
+-- README.md                            coordinates, running the adapter, verifying a release
+-- docs/operations.md                   section 10 only: release runbook and dry run
```

## B) Data model
No stored data. What moves through a release:
- the **version**: from the tag (`vX.Y.Z`) or, in a dry run, from the input (default: the POM version without `-SNAPSHOT`);
- the **bundle** (`central-bundle.zip`): every published file with `.asc`, `.md5`, `.sha1`; in a dry run kept as workflow artifact for 14 days;
- the **release JARs** (main, sources, javadoc, all), passed from the publish job to the GitHub Release job as a short-lived workflow artifact, so that attestations and `SHA256SUMS` cover exactly the uploaded bytes.

## C) Technical decisions
- **One `release` profile instead of a separate build:** normal builds and `factory-verify` stay as fast as today. Releases and dry runs add the profile. The runnable `all` JAR and the LICENSE/manifest entries are part of every build, so PROJ-13 (runnable artifact on `package`) and the JAR checks see the same artifact that is published.
- **Bundle by Sonatype's plugin, upload by a script:** Sonatype's Central Publishing plugin computes the checksums and builds the bundle in the Central Portal layout, in a release and in a dry run alike (it never uploads). A small script then uploads **exactly the bundle that was checked** through the portal's publisher API with publishing type "automatic" and polls its status until the portal has validated it (PUBLISHING/PUBLISHED) or rejected it (FAILED, with the portal's messages, nothing published). Letting the plugin upload would mean a second build after the check, so the uploaded bundle would not be the checked one.
- **Signing key from the environment, not from the build:** the GPG plugin signs with whatever key the job's GPG home holds. A release imports the subkey from `GPG_PRIVATE_KEY`; a dry run creates a fresh key in a temporary GPG home (no passphrase, deleted after the run). The release key never reaches a dry run, and the dry run needs no secret.
- **Secrets only in one job:** only the `publish` job references secrets, and it runs in the environment `release`, which needs the maintainer's approval and accepts only `v*` tags. The GitHub Release and the follow-up PR use the workflow's own token (`github.token`), not a secret. Without approval the `publish` job never starts, so nothing is signed with the release key or uploaded.
- **Checks before approval:** tag format and "reachable from `main`" are checked first, before any build. Then version/changelog, `verify` on Java 21 and 25, the JAR checks and the PROJ-2 reproducibility check. Only when all are green does the run wait for approval; the maintainer approves a release that is already proven.
- **Same scripts locally and in CI:** every step is a script under `scripts/release/` (Python 3 standard library or POSIX shell, both on every runner and in the factory image); the workflow only calls them. Their unit tests run as the new check `release-scripts` in `.factory/setup.json`, so CI and `factory-verify` run them. A local dry run (`scripts/release/dry-run`) runs the same steps in a temporary copy of the committed sources, so the working tree is never changed.
- **SBOM = runtime dependencies:** CycloneDX with compile and runtime scope only (no test, provided or system scope). The bundle check compares the SBOM's components with Maven's own list of runtime dependencies, so "exactly the runtime dependencies" is checked, not assumed.
- **`all` JAR:** Maven Shade. Signature files and module descriptors of the dependencies are dropped (the JAR runs on the class path), the dependencies' LICENSE files are replaced by ours (all runtime dependencies are Apache-2.0), their NOTICE files are merged.
- **Attestations after publication:** `actions/attest-build-provenance` signs the provenance of every published JAR and the all JAR in the GitHub Release job (permissions `id-token: write`, `attestations: write`), so `gh attestation verify` works for the files on Central and on the GitHub Release.
- **Re-running a release (EC-5):** the portal rejects an existing version, so the publish job fails and no later job runs. The GitHub Release job also refuses to run if a release for the tag already exists.
- **Not a subkey (EC-6):** after importing, the script checks whether the primary secret key is present; if so it logs a warning with the key's fingerprint and continues.
- **Follow-up PR:** the next-snapshot job pushes a branch `release/next-snapshot-<version>` and opens the PR with the workflow token. GitHub does not start CI for pushes made with that token; the runbook says how to start the checks (close and reopen the PR).
- **Changelog section in dry runs:** releases and manual dry runs with an explicit version fail without a section for the version. Dry runs on pull requests (and a local dry run without a version) warn instead and use the "Unreleased" section, because between releases `main` has no section for the next version yet.
- **AC-4 before PROJ-13:** the `info` command arrives with PROJ-13. `check-jars` always runs `java -jar …-all.jar info --out <file>` and checks the version. As long as the adapter is the skeleton (it answers "not implemented yet (PROJ-13)"), a dry run warns instead of failing; a real release always fails then.

## D) Dependencies
Build plugins only, nothing at runtime:
- `maven-source-plugin`: sources JARs
- `maven-gpg-plugin`: `.asc` signatures
- `cyclonedx-maven-plugin`: SBOMs
- `central-publishing-maven-plugin`: checksums and the bundle in the Central Portal layout (no upload)
- `maven-shade-plugin`: the runnable `all` JAR
- `maven-resources-plugin` (already used implicitly): LICENSE into the javadoc JAR

GitHub Actions (pinned to commit SHAs): `actions/checkout`, `actions/setup-java`, `actions/upload-artifact`, `actions/download-artifact`, `actions/attest-build-provenance`.

## E) Backend needed?
No. A Maven build profile, scripts and a GitHub Actions workflow.

## Decision Log
- **Plugin builds the bundle, script uploads it** | **Alternative:** let the plugin upload and wait (`autoPublish`, `waitUntil`) | **Trade-off:** the plugin's upload is maintained by Sonatype, but the bundle can only be checked before uploading if it is built twice; the script uploads the checked bytes and is tested against a fake portal. The dry run differs from the release only by the upload. (2026-11-29)
- **Release profile** | **Alternative:** sources, javadoc, SBOM and signing in every build | **Trade-off:** every `verify` would need a GPG key and get slower; the profile keeps normal builds as they are. (2026-11-29)
- **Scripts in `scripts/release/`, workflow only calls them** | **Alternative:** logic inline in the workflow | **Trade-off:** inline cannot be run locally; the scripts make the dry run identical locally and in CI. (2026-11-29)
- **GitHub Release and follow-up PR in separate jobs without secrets** | **Alternative:** everything in the publish job | **Trade-off:** one more artifact hand-over, but secrets stay in exactly one job (AC-17). (2026-11-29)
- **Info check warns while the adapter is the skeleton (dry run only)** | **Alternative:** fail always, or skip | **Trade-off:** failing would make every PR dry run red until PROJ-13 is merged; skipping would hide the check. A real release still fails. (2026-11-29)
