# Design: PROJ-2 CI (Maven, Java 21 and 25)

**Spec:** [spec.md](spec.md)

## A) Components
```
Repository
+-- .github/workflows/ci.yml          the CI workflow (new, project-owned)
|   +-- job "checks" (matrix: Temurin 21, Temurin 25)
|       +-- check out the commit (no stored credentials)
|       +-- set up Java (Temurin, Maven cache)
|       +-- run all checks from .factory/setup.json, one summary line per check
|       +-- upload the JaCoCo report as an artifact (also when a check failed)
+-- .github/dependabot.yml            weekly update PRs: Maven (reactor from the parent POM) and GitHub Actions
+-- .github/scripts/
|   +-- run-checks                    runs every check from .factory/setup.json, never stops at the first red one,
|   |                                 names the failing quality gate, writes the job summary
|   +-- actionlint                    downloads pinned actionlint + shellcheck once, verifies SHA-256, caches, lints all workflows
|   +-- check-reproducible            builds the committed off-core sources twice in two fresh copies and compares the JARs
+-- .factory/setup.json               gains the checks "workflows" (actionlint) and "reproducible"
+-- .mvn/wrapper/maven-wrapper.properties   gains the SHA-256 of the Maven distribution (open item from docs/operations.md)
```

The org-managed workflows `tf-*.yml` stay untouched; actionlint checks them as well (they pass with shellcheck today).

## B) Data model
No stored data. The only "data" are:
- the check list in `.factory/setup.json` (name → command). CI reads it, so the factory and CI always run the same list;
- the JaCoCo HTML/XML report, kept as a workflow artifact per Java version;
- a small tool cache for actionlint/shellcheck in the user's cache directory (outside the repo).

## C) Technical decisions
- **One check list for factory and CI:** CI does not repeat the commands; it reads `.factory/setup.json`. Green in the factory and green in CI therefore mean the same thing, and a new check only has to be added in one place.
- **Every check runs, every result is shown:** the check runner keeps going after a red check and writes a table (check, command, result, failing gate) into the GitHub job summary. The job fails at the end if any check failed.
- **Naming the failing gate:** Maven reports which plugin failed. The runner translates that into the gate a human understands: Formatting (Spotless), Error Prone / NullAway / javac lint (compiler), Tests, Coverage (JaCoCo with the violated limit), Javadoc, Enforcer. The relevant error lines are shown in a collapsible block.
- **Full matrix on both Java versions:** all checks run on 21 and on 25, so a problem that only appears on 25 is visible (EC-1). `fail-fast` is off so one red version does not hide the other.
- **Reproducibility as a check:** the committed sources are exported twice into two separate temporary folders and `off-core` is packaged in each. The two JARs must have the same SHA-256. Different folders make the test stricter than building twice in place. Because it is in `.factory/setup.json`, the factory proves it on every feature, and CI shows it in the summary.
- **actionlint without an installer:** neither the job image nor the runner reliably ship actionlint. A small script downloads pinned versions of actionlint and shellcheck from their GitHub releases, verifies the SHA-256 against values written in the script, caches them, and lints all workflows with exactly that shellcheck. Same tool versions locally and in CI.
- **Least privilege:** the workflow only has `contents: read`, checkout does not keep the token, every third-party action is pinned to a full commit SHA with the version as a comment, and nothing is published (no deploy, no package upload; the only upload is the coverage artifact).
- **Concurrency:** one group per workflow and branch; a newer push to a PR cancels the older run, runs on `main` are never cancelled.
- **Dependabot:** weekly for `maven` (directory `/`; Dependabot follows the `<modules>` of the parent POM, and all versions are properties there) and `github-actions`. Commit messages use the prefixes `build(deps)` and `ci(deps)` so they pass the org's conventional-commit check. Dependabot PRs go through the same CI and are never merged automatically (EC-3).

## D) Dependencies
- No new Maven dependencies or plugins.
- Build-time tools only, pinned with checksum: actionlint 1.7.12, shellcheck 0.11.0.
- GitHub Actions: `actions/checkout`, `actions/setup-java`, `actions/upload-artifact` (official, SHA-pinned).

## E) Backend needed?
No. This is build and CI configuration for a library.

## Decision Log
- **CI reads `.factory/setup.json`** | **Alternative:** one hand-written step per Maven goal | **Trade-off:** slightly more runtime (some goals run twice), but no drift between factory and CI (2026-11-28)
- **Gate detection from Maven's "Failed to execute goal" line** | **Alternative:** split `verify` into separate Maven invocations per gate | **Trade-off:** keeps `./mvnw -B verify` as the one command the spec names; relies on Maven's stable error format (2026-11-28)
- **Pinned download script for actionlint** | **Alternative:** `go install`, a third-party action, or only the factory Dockerfile | **Trade-off:** one more script, but identical versions everywhere, checksum-verified, no extra action with repo access (2026-11-28)
- **Reproducibility built from `git archive HEAD` in two temp folders** | **Alternative:** `mvn clean package` twice in place | **Trade-off:** tests only committed state (fine for CI and `factory-verify`, which require a clean tree) and does not wipe the coverage report of the main build (2026-11-28)
- **Add `distributionSha256Sum` to the Maven Wrapper** | **Alternative:** leave it as an open item | **Trade-off:** `docs/operations.md` schedules it for PROJ-2; the wrapper then refuses a tampered Maven download (2026-11-28)
