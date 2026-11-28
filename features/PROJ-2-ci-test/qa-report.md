# QA report: PROJ-2 CI (Maven, Java 21 and 25) (#7)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · **Commit:** `0acd178` (implementation), CI run [46167070187](https://github.com/open-fitness-framework/off-core/actions/runs/46167070187) on PR #9

## Result
**Production-ready:** Yes
- Acceptance criteria: 9 of 9 testable before merge passed; AC-10 can only be observed after the merge (configuration checked)
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0

## Acceptance criteria
- ✅ AC-1: `ci.yml` triggers on `pull_request` and on `push` to `main`, matrix Temurin 21 and 25, runs `./mvnw -B verify` (check `build`). Run on PR #9: "Checks (Java 21)" and "Checks (Java 25)" both green.
- ✅ AC-2: CI reads the check list from `.factory/setup.json` (format, lint, test, build, workflows, reproducible), runs all of them even after a failure, and writes one row per check with its result to the job summary. Verified locally with two failing checks at once (both shown, job exit 1).
- ✅ AC-3: Fault injection in a throwaway worktree, each case failed and the summary named the gate:
  - format violation → "Formatting (Spotless / google-java-format)";
  - `ReferenceEquality` → "Error Prone";
  - null dereference → "NullAway";
  - raw type → "javac lint (-Xlint:all -Werror)";
  - failing assertion → "Tests";
  - untested branches (lines 0.12, branches 0.00) → "Coverage (JaCoCo …)" with the violated limits;
  - missing `@return` → "Javadoc (doclint)".
  - The `lint` check runs Maven with `-q`, which hides compiler warnings. For a warning it names "Error Prone or javac lint warning (-Werror)", and the `build` row names the exact gate.
- ✅ AC-4: Artifacts `jacoco-report-java-21` and `jacoco-report-java-25` attached to the CI run (uploaded also when a check failed, skipped only on cancel).
- ✅ AC-5: `.github/dependabot.yml` has two weekly entries: `maven` (directory `/`, which covers both modules through the parent POM's `<modules>`) and `github-actions`. Commit prefixes `build(deps)` / `ci(deps)` match the org's conventional-commit check. Keys follow the documented Dependabot v2 format (`exclude-paths`, used to keep the org-managed `tf-*.yml` out, checked in the SchemaStore schema); GitHub validates the file on the default branch, so the first real Dependabot run happens after the merge.
- ✅ AC-6: `actions/checkout` v7.0.1, `actions/setup-java` v6.3.0 and `actions/upload-artifact` v7.0.2 are pinned to full commit SHAs (resolved from the release tags, version as a comment). Top-level `permissions: contents: read`, no job-level permissions; checkout with `persist-credentials: false`.
- ✅ AC-7: Check `reproducible` exports HEAD twice into separate temp folders and packages `off-core`. The JARs are identical. Same SHA-256 on the factory machine and on the GitHub runner: Java 21 `77b7a4f2…`, Java 25 `23798ccc…`. Negative test: without `project.build.outputTimestamp` the check fails ("NOT reproducible").
- ✅ AC-8: `.factory/setup.json` contains `workflows` (`.github/scripts/actionlint`: actionlint 1.7.12 + shellcheck 0.11.0, SHA-256 verified). It passes on `ci.yml` and the unchanged `tf-*.yml`, and also runs shellcheck on `.github/scripts/*`. Negative test: an injected workflow with a script-injection pattern failed with "Workflow lint (actionlint)". `factory-verify` is green (see PR).
- ✅ AC-9: No secrets in `ci.yml`, `dependabot.yml` or the scripts (no `secrets.*`, no tokens or keys); no fixtures were added. gitleaks scan on the PR passed.
- ⏳ AC-10: After the merge. The `push` to `main` runs the same job, which only builds, tests and uploads the coverage artifact. There is no deploy, publish, `deploy`/`release` goal or package write permission.

## Edge cases
- ✅ EC-1: All checks green on Temurin 25 locally (25.0.5.1) and in CI. Java 25 stays in the matrix; `fail-fast: false`.
- ✅ EC-2: Not triggered. Error Prone 2.53.0 works on JDK 25, so there is no pin to note.
- ✅ EC-3: Dependabot PRs run the same CI. No auto-merge is configured anywhere.

## Bugs
None open. Found and fixed during QA:
- The gate was not named for javac lint warnings (they carry no tag).
- The javadoc failure line was filtered out of the details.

## Security
- Least privilege: `contents: read`, no stored checkout credentials, no secrets used, no `pull_request_target`.
- The tool downloads (actionlint, shellcheck) are pinned and checksum-verified. The scripts are under `.github/`, so CODEOWNERS requires owner review.
- The concurrency group uses the PR number or ref only. No untrusted event data goes into scripts; actionlint checks this, too.
- Not done: `distributionSha256Sum` for the Maven Wrapper. The wrapper downloads the `.tar.gz` instead of the `.zip` when `unzip` is missing (as in the factory image), so one checksum cannot match both environments. Documented in `docs/operations.md`, sections 8 and 11.

## Automated tests
- `.github/scripts/run-checks` on Java 21 and Java 25 (Temurin) locally: all 6 checks green.
- CI on PR #9: both matrix jobs green; `verify-commits` and the gitleaks scan green.
- Fault injection: 9 cases (7 Maven gates, actionlint, reproducibility), all detected and named.

## Screenshots
Not applicable (no UI).
