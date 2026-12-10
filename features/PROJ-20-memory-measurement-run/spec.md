# PROJ-20: Memory Measurement Run

**Status:** Planned
**Created:** 2026-12-10

Source: split from PROJ-18 after its first factory run ([off-core#92](https://github.com/open-fitness-framework/off-core/issues/92)) hit the 180-minute limit. Background: [off-core#89](https://github.com/open-fitness-framework/off-core/issues/89).

## Dependencies
- PROJ-18 (memory per verified report): built and merged first. This feature reuses its shapes L and M, its sets L100 and M10 and its combined call. It changes no code in `off-core`'s main sources.
- PROJ-2 (CI, `actionlint`): the measurement gets its own workflow.

## Terms
- **MiB**, **600 MB heap**, **resolved bytes**, **used record**, **unused record**, **shape L**, **shape M**, **one evaluation** and **completes**: as defined in PROJ-18 ("Terms", "Test sets").
- **Highest heap**: an input of the run, a multiple of 32 MiB from 608 MiB to 4,096 MiB; default 4,096 MiB.
- **Heap ladder**: the heaps from 288 MiB to the highest heap in steps of 32 MiB (288, 320, …, 576, 608, …), plus 600 MiB, the heap of the PROJ-18 gate (`-Xmx600m`). 600 MiB is not a multiple of 32 MiB above 288 MiB and is added as its own step, between 576 MiB and 608 MiB.
- **Smallest heap** of a set: the smallest heap of the ladder at which one evaluation of the set completes, or "> <highest heap>". The search tries 600 MiB first and goes above it only if the set does not complete there; otherwise the order is the factory's choice (a bisection is fine), as long as the result equals that of trying every step from the bottom. It assumes that a set that completes at a heap also completes at every larger heap. An evaluation that does not return within 10 minutes (the **time limit**, as in the PROJ-18 gate) ends the search for that set: the row says "time limit at <heap>" in place of the smallest heap, the ratio and the wall time; it is never counted as needing more heap. For L100, M10, EXCLUDED, QUARANTINED or DUPLICATES on a version that contains PROJ-18 the run fails (AC-2).
- **Ratio**: (smallest heap minus resolved bytes) divided by resolved bytes, two decimals.
- **Wall time**: the time of one evaluation at the highest heap, from the call to its return, as the median of a number of timed runs (an input of the run, default 3) in seconds, or "not completed" if it does not complete at that heap.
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
- [ ] AC-1: Given the documented command of the measurement run (AC-9), when it is run for a target version, a list of sets (default: all seven), a highest heap and a number of timed runs, then for each set it prints one row of a Markdown table with: the set, the resolved bytes, the smallest heap, the ratio and the wall time. The table names the target version, the highest heap and the number of timed runs.
- [ ] AC-2: Given the measurement run on a version that contains PROJ-18, then it fails if the smallest heap of L100, M10, EXCLUDED, QUARANTINED or DUPLICATES is above 600 MiB, that is, if the set does not complete at 600 MiB, or if one of these sets hits the time limit; the results of M100 and L10 never fail it. On a version before PROJ-18 no set fails it.
- [ ] AC-3: Given an evaluation of the measurement run that ends for another reason than an `OutOfMemoryError` or the time limit (another decision than expected, an exception), then the run fails and names the set and the reason; it is never counted as "needs more heap". The time limit is handled as in "Smallest heap" (Terms) and EC-6.
- [ ] AC-4: Given the test sets, then all reports, keys and requests are generated at test time; no report JWS and no private key is added to the repository. The same generator produces the same sets for every target version.

### Workflow
- [ ] AC-5: Given `./mvnw -B verify`, then the measurement run is not part of it. A workflow that is started manually (`workflow_dispatch`, inputs: target version, sets) runs it on Java 21 with the default highest heap and 3 timed runs, one job per set so that the sets run in parallel, and writes one combined table to the job summary. It passes `actionlint`.
- [ ] AC-6: Given the workflow with target version `v0.2.0`, then it measures off-core 0.2.0 through `Evaluator.evaluate`, with the same sets as for the current build.

### Factory proof and documentation
- [ ] AC-7: Given the QA report of this feature, then it contains the table of AC-1 for L100 and M10 on the current build, and for L100 on `v0.2.0`, measured on the same machine with a highest heap of 2,048 MiB and 1 timed run. It notes how long each row took. A `v0.2.0` row of "> 2,048 MiB" is a valid result.
- [ ] AC-8: Given the Javadoc of `EvaluationLimits`, then it states the ratios of L100 and M10 from AC-7, marks them as measurements and not a guarantee, describes both shapes in one sentence each, and says that a report made only of small used records (M100) can need more.
- [ ] AC-9: Given `docs/operations.md`, then it describes the command of the measurement run, its inputs, its workflow, and that the full before-and-after tables for all seven sets come from two runs of the workflow (`v0.2.0` and `main`).
- [ ] AC-10: Given `CHANGELOG.md`, then `[Unreleased]` lists under "Added" the measurement run and its workflow, and under "Changed" the measured ratios of L100 and M10.
- [ ] AC-11: Given `./mvnw -B verify`, then all gates pass; it starts no JVM on the test sets beyond PROJ-18's two gate tests, and the tests of the measurement run's own logic (ladder, search, table, inputs) take at most 10 s together.

## Edge Cases
- EC-1: A set that does not complete at the highest heap → the row says "> <highest heap>", the ratio and the wall time say "not completed"; for L100, M10, EXCLUDED, QUARANTINED or DUPLICATES on a version with PROJ-18 the run fails (AC-2).
- EC-2: A set that completes at 288 MiB → smallest heap 288 MiB.
- EC-3: An unknown set name or a target version that cannot be built → the run fails before any evaluation, naming the input.
- EC-4: A machine or container with less free memory than the largest heap tried needs (for example, the forked JVM is killed by the container's memory limit instead of throwing `OutOfMemoryError`) → the run fails with that reason; it does not report a smaller heap than it could test.
- EC-5: A set that completes at 600 MiB but not at 576 MiB → smallest heap 600 MiB; it passes AC-2.
- EC-6: An evaluation that hits the time limit at some heap (for example M100 on `v0.2.0`, whose record lookup grows with the square of the records per report) → the row says "time limit at <heap>"; the search for that set stops there and the run goes on with the next set; it fails only under AC-2.

## Load and limits
- **Expected load:** a run per set starts up to about 10 fresh JVMs on 256 MiB of resolved bytes; the workflow runs the sets in parallel.
- **Limits:** no pass/fail limit on run time; an evaluation that runs longer than 10 minutes ends the search for its set with "time limit at <heap>" and is never reported as a heap. The factory's QA run (AC-7) covers three rows with a highest heap of 2,048 MiB and 1 timed run, so that the build fits one factory run and its run container. That container has a hard limit of 4 GB without swap, shared by the agent, Maven, the test JVM and the forked JVM being measured (about 2.2 GB at `-Xmx2048m`).

## Technical Constraints
- None.

## Open Questions
- [ ] None.

## Product Decisions
- **Split from PROJ-18** (2026-12-10): the measurement of seven sets, before and after, needs well over 100 fresh JVMs on 256 MiB. Together with the code change of PROJ-18 it did not fit the factory's 180-minute limit (off-core#92).
- **The factory proves the run on three rows; the workflow produces the full tables** (2026-12-10): the full tables would again not fit one factory run. The workflow runs the sets in parallel on GitHub runners, and the maintainer starts it for `v0.2.0` and `main`.
  - Rejected: the full tables in the QA report, for the time.
- **A highest heap and the number of timed runs are inputs; the search starts at 600 MiB** (2026-12-10): the factory's run container has a hard 4 GB limit for the agent, Maven and the measured JVM together, so a heap of 4,096 MiB does not fit in it, and the sets that must pass fit in 600 MiB after PROJ-18, so starting there settles them in few runs. QA uses 2,048 MiB and 1 timed run; the workflow keeps 4,096 MiB and the median of 3.
- **600 MiB is a step of the ladder** (2026-12-10): in steps of 32 MiB from 288 MiB the ladder goes from 576 MiB to 608 MiB, so a set that needs 577 to 600 MiB would be reported as 608 MiB and fail AC-2 although it passes the 600 MB gate of PROJ-18. With 600 MiB as its own step the run and the gate agree.
  - Rejected: failing above 608 MiB, because it would pass sets that do not fit the 600 MB heap of the OVA's container.
- **A run that hits the time limit is reported as such, not as a heap** (2026-12-10): off-core 0.2.0 checks each admitted record against all records of its report (`TrustPolicies.requireRecordOf`, fixed in PROJ-18), so M100 on `v0.2.0` takes about 10 minutes per evaluation. Counting that as "needs more heap" would report a memory result for a slow run and spend 10 minutes per ladder step.
  - Rejected: counting a timeout as not completing at that heap, for that reason.
  - Rejected: a longer limit, because it only moves the problem and lengthens the workflow.
- The decisions of PROJ-18 on shapes, the 32 MiB steps and run time hold unchanged.
