# PROJ-20: Memory Measurement Run

**Status:** Planned
**Created:** 2026-12-10

Source: split from PROJ-18 after its first factory run ([off-core#92](https://github.com/open-fitness-framework/off-core/issues/92)) hit the 180-minute limit. Background: [off-core#89](https://github.com/open-fitness-framework/off-core/issues/89).

## Dependencies
- PROJ-18 (memory per verified report): built and merged first. This feature reuses its shapes L and M, its sets L100 and M10 and its combined call. It changes no code in `off-core`'s main sources.
- PROJ-2 (CI, `actionlint`): the measurement gets its own workflow.

## Terms
- **MiB**, **600 MB heap**, **resolved bytes**, **used record**, **unused record**, **shape L**, **shape M**, **one evaluation** and **completes**: as defined in PROJ-18 ("Terms", "Test sets").
- **Smallest heap** of a set: the smallest `-Xmx` in steps of 32 MiB from 288 MiB to 4,096 MiB at which one evaluation of the set completes, or "> 4,096 MiB". The order in which heaps are tried is the factory's choice (a bisection is fine), as long as the result equals that of trying every step from the bottom. It assumes that a set that completes at a heap also completes at every larger heap.
- **Ratio**: (smallest heap minus resolved bytes) divided by resolved bytes, two decimals.
- **Wall time**: the time of one evaluation at `-Xmx4g`, from the call to its return, as the median of 3 runs in seconds, or "not completed" if it does not complete at that heap.
- **Target version**: the off-core build that is measured: the current checkout, or a git tag such as `v0.2.0`. For a version before PROJ-18 one evaluation calls `Evaluator.evaluate` in place of the combined call.

## Test sets
PROJ-18's common rules hold (16 report JWS of the same size, one trusted issuer, 250 to 256 MiB of resolved bytes, a profile with 10 requirements and test plug-ins, `EvaluationLimits.DEFAULTS`, generated at test time). Seven sets:

| Set | Shape | Content | Expected decision |
|-----|-------|---------|-------------------|
| L100 | L | every record is used (PROJ-18) | completed, `FIT` |
| L10 | L | every tenth record is used, the others are unused | completed, `FIT` |
| M100 | M | every record is used | completed, `FIT` |
| M10 | M | every tenth record is used, the others are unused (PROJ-18) | completed, `FIT` |
| EXCLUDED | L, all used | every report is about another `snapshotId` than the request | completed, `NOT_ASSESSABLE`, every report listed with `SUBJECT_MISMATCH` |
| QUARANTINED | L, all used | all 16 reports have the same `id` and 16 different payloads | completed, `NOT_ASSESSABLE`, every report listed with `REPORT_ID_EQUIVOCATION` |
| DUPLICATES | L, all used | one payload signed 16 times, so that the 16 JWS differ | completed, `FIT`, 15 duplicate lines in `limitations` |

## User Stories
- As a maintainer of off-core I want the memory need per report shape as numbers, before and after PROJ-18, so that later changes are compared on numbers and the worst case can be decided on facts.
- As a developer of the OVA I want the measured ratios in the Javadoc of `EvaluationLimits`, so that I can size the container for a chosen limit.

## Out of Scope
- Any change of `off-core`'s main sources other than Javadoc.
- A pass/fail limit on run time.
- Passing M100 in a 600 MB heap (it is measured and reported only).
- Running the full before-and-after tables inside the factory run. The workflow produces them (AC-5); the factory proves the run on fewer sets (AC-7).
- A new version; the development version stays as PROJ-18 set it.

## Acceptance Criteria

### Measurement run
- [ ] AC-1: Given the documented command of the measurement run (AC-9), when it is run for a target version and a list of sets (default: all seven), then for each set it prints one row of a Markdown table with: the set, the resolved bytes, the smallest heap, the ratio and the wall time. The table names the target version.
- [ ] AC-2: Given the measurement run on a version that contains PROJ-18, then it fails if the smallest heap of L100, M10, EXCLUDED, QUARANTINED or DUPLICATES is above 600 MiB; the results of M100 and L10 never fail it. On a version before PROJ-18 no set fails it.
- [ ] AC-3: Given an evaluation of the measurement run that ends for another reason than an `OutOfMemoryError` (another decision than expected, an exception), then the run fails and names the set and the reason; it is never counted as "needs more heap".
- [ ] AC-4: Given the test sets, then all reports, keys and requests are generated at test time; no report JWS and no private key is added to the repository. The same generator produces the same sets for every target version.

### Workflow
- [ ] AC-5: Given `./mvnw -B verify`, then the measurement run is not part of it. A workflow that is started manually (`workflow_dispatch`, inputs: target version, sets) runs it on Java 21, one job per set so that the sets run in parallel, and writes one combined table to the job summary. It passes `actionlint`.
- [ ] AC-6: Given the workflow with target version `v0.2.0`, then it measures off-core 0.2.0 through `Evaluator.evaluate`, with the same sets as for the current build.

### Factory proof and documentation
- [ ] AC-7: Given the QA report of this feature, then it contains the table of AC-1 for L100 and M10 on the current build, and for L100 on `v0.2.0`, measured on the same machine. It notes how long each row took.
- [ ] AC-8: Given the Javadoc of `EvaluationLimits`, then it states the ratios of L100 and M10 from AC-7, marks them as measurements and not a guarantee, describes both shapes in one sentence each, and says that a report made only of small used records (M100) can need more.
- [ ] AC-9: Given `docs/operations.md`, then it describes the command of the measurement run, its inputs, its workflow, and that the full before-and-after tables for all seven sets come from two runs of the workflow (`v0.2.0` and `main`).
- [ ] AC-10: Given `CHANGELOG.md`, then `[Unreleased]` lists under "Added" the measurement run and its workflow, and under "Changed" the measured ratios of L100 and M10.
- [ ] AC-11: Given `./mvnw -B verify`, then all gates pass, and its run time does not grow by this feature.

## Edge Cases
- EC-1: A set that does not complete at 4,096 MiB → the row says "> 4,096 MiB", the ratio and the wall time say "not completed"; for L100, M10, EXCLUDED, QUARANTINED or DUPLICATES on a version with PROJ-18 the run fails (AC-2).
- EC-2: A set that completes at 288 MiB → smallest heap 288 MiB.
- EC-3: An unknown set name or a target version that cannot be built → the run fails before any evaluation, naming the input.
- EC-4: A machine with less free memory than the largest heap tried → the run fails with that reason; it does not report a smaller heap than it could test.

## Load and limits
- **Expected load:** a run per set starts up to about 10 fresh JVMs on 256 MiB of resolved bytes; the workflow runs the sets in parallel.
- **Limits:** no pass/fail limit on run time; the factory's QA run (AC-7) covers three rows so that the build fits one factory run.

## Technical Constraints
- None.

## Open Questions
- [ ] None.

## Product Decisions
- **Split from PROJ-18** (2026-12-10): the measurement of seven sets, before and after, needs well over 100 fresh JVMs on 256 MiB. Together with the code change of PROJ-18 it did not fit the factory's 180-minute limit (off-core#92).
- **The factory proves the run on three rows; the workflow produces the full tables** (2026-12-10): the full tables would again not fit one factory run. The workflow runs the sets in parallel on GitHub runners, and the maintainer starts it for `v0.2.0` and `main`.
  - Rejected: the full tables in the QA report, for the time.
- The decisions of PROJ-18 on shapes, the 32 MiB ladder and run time hold unchanged.
