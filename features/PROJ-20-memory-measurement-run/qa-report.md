# QA Report: PROJ-20 Memory Measurement Run (#103)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-12-10 · Java 21 (OpenJDK 21.0.13) · factory machine: 4 CPUs, run container with a 4 GB limit · **Measured on commit:** `caed18e` (the run's code; later commits change only documentation and Javadoc)

## Result
**Production-ready:** Yes
- Acceptance criteria: 11 of 11 passed. The workflow of AC-5 and AC-6 is checked statically (`actionlint`) and through the same script run locally, because GitHub Actions cannot be started from the factory; its first real run is the maintainer's start.
- Edge cases: 6 of 6 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0
- `./mvnw -B verify` green in 1 min 55 s: 1,480 unit tests in off-core (24 new), the two PROJ-18 gate tests, 124 + 4 tests in the adapter; Spotless, Error Prone + NullAway, `-Werror`, coverage and javadoc pass.

## Acceptance Criteria
- ✅ AC-1: `.github/scripts/measure-memory --target <current|tag> --sets … --max-heap … --runs …` prints a Markdown table with one row per set (set, resolved bytes, smallest heap, ratio, wall time); the header names the target version, the call measured, the highest heap and the number of timed runs (tables below; format also covered by `MeasurementLogicTest.table`).
- ✅ AC-2: on a version with the combined call, L100, M10, EXCLUDED, QUARANTINED or DUPLICATES above 600 MiB, not completed or at the time limit fail the run (exit code 1, named under the table); M100 and L10 never fail it by their heap; with `Evaluator.evaluate` (before PROJ-18) no set fails it by its heap (`MeasurementLogicTest.ac2`). The real run on the current build passed with L100 at 600 MiB and M10 at 416 MiB; the `v0.2.0` run passed with "> 2,048 MiB".
- ✅ AC-3: another decision or an exception in the child is a failure with set and reason, never a heap result (`MeasurementLogicTest.classify`, `.failureStops`, `.ac3`; `MeasurementSetsTest.unexpected` runs the child's evaluation on L100 data as EXCLUDED and DUPLICATES and gets "unexpected").
- ✅ AC-4: every set is generated at test time by the current checkout's `GateSets` (fresh P-256 key, 16 JWS) into a temporary folder and deleted afterwards; the same generator feeds every target version (the `v0.2.0` run used it). No JWS or key is in the commits (secret scan clean).
- ✅ AC-5: the measurement is a `main` class, not a test, so neither Surefire nor Failsafe runs it (`verify` log: only `MemoryGateIT` runs as integration test). `.github/workflows/memory-measurement.yml`: `workflow_dispatch` with inputs `target` and `sets`, an input check job, one job per set (matrix, `fail-fast: false`) on Java 21 with `--max-heap 4096 --runs 3`, a summary job that writes one combined table to the job summary (`--combine`, tried locally). `actionlint` and shellcheck pass. Not run on GitHub from the factory.
- ✅ AC-6: target `v0.2.0` is checked out in a temporary worktree and built from the tag; the child, compiled from the current checkout, finds no combined call there and uses `Evaluator.evaluate` (table header: "call: `Evaluator.evaluate`"). All seven sets in small size give their expected decision on the 0.2.0 classes through `Evaluator.evaluate` (manual run of the child against the 0.2.0 class path).
- ✅ AC-7: see "Measured Limits".
- ✅ AC-8: the Javadoc of `EvaluationLimits` states L100 ratio 1.37 and M10 ratio 0.64 as measurements, not a guarantee, describes both shapes in one sentence each and says that reports of only small used records (M100) can need more.
- ✅ AC-9: `docs/operations.md` section 8, row "Memory measurement (PROJ-20)": command, inputs, workflow, and that the full tables for all seven sets come from two workflow runs (`v0.2.0` and `current` on `main`); runbook entry in section 10.
- ✅ AC-10: `CHANGELOG.md` `[Unreleased]`: "Added" the measurement run and the workflow; "Changed" the measured ratios of L100 and M10.
- ✅ AC-11: `./mvnw -B verify` green; it starts no JVM beyond the two gate tests; the new logic tests (`MeasurementLogicTest` 0.1 s, `MeasurementSetsTest` 4.5 s, in-process on small sets) take about 4.6 s together (limit 10 s).

## Edge Cases
- ✅ EC-1: not complete at the highest heap → "> <highest heap>", ratio and wall time "not completed", no bisection (`ec1NotCompleted`; real: L100 on `v0.2.0`).
- ✅ EC-2: completes at 288 MiB → 288 MiB (`ec2Lowest`).
- ✅ EC-3: unknown set, wrong highest heap, wrong number of runs, unknown tag → exit 2 before anything is built, naming each input; a tag that cannot be built (temporary local tag on the first commit) → "--target …: the target version cannot be built", exit 2, before any set is generated (`inputsWrong` and manual runs).
- ✅ EC-4: a child killed from outside (exit code > 128, e.g. 137 by a container memory limit) → failure naming the heap and that the machine cannot measure it, never a smaller heap (`classify`).
- ✅ EC-5: completes at 600 but not at 576 MiB → 600 MiB, passes AC-2 (`ec5Gate`; real: L100 on the current build).
- ✅ EC-6: a time limit at 600, during the bisection or in a timed run ends the set's search with "time limit at <heap>" in all three columns; fails only under AC-2 (`ec6TimeLimit`, `ac2`).

## Measured Limits
Method: `.github/scripts/measure-memory` with `--max-heap 2048 --runs 1`, on the factory machine, one run after the other. Each set is generated once (16 report JWS of 16,599,998 bytes, 253.3 MiB resolved in total) and evaluated in a fresh JVM per heap (`java -Xmx<heap>m`, default G1, no other memory option); 600 MiB first, then the timed run at 2,048 MiB, then the bisection. The search's result equals trying every step from the bottom (`searchEqualsLinear` over all needs from 200 to 4,160 MiB).

**Current build** (combined call), 2 min 55 s for the whole command including the build:

| Set | Resolved bytes | Smallest heap | Ratio | Wall time (s) |
|-----|---:|---:|---:|---:|
| L100 | 265,605,371 (253.3 MiB) | 600 MiB | 1.37 | 24.7 |
| M10 | 265,605,371 (253.3 MiB) | 416 MiB | 0.64 | 12.7 |

- L100: 6 evaluations (600 ✅, 2,048 ✅, 416 ❌, 512 ❌, 544 ❌, 576 ❌), 1 min 40 s
- M10: 6 evaluations (600 ✅, 2,048 ✅, 416 ✅, 320 ❌, 352 ❌, 384 ❌), 1 min 1 s

**`v0.2.0`** (`Evaluator.evaluate`), 1 min 3 s for the whole command including both builds:

| Set | Resolved bytes | Smallest heap | Ratio | Wall time (s) |
|-----|---:|---:|---:|---:|
| L100 | 265,605,371 (253.3 MiB) | > 2,048 MiB | not completed | not completed |

- L100: 2 evaluations (600 ❌, 2,048 ❌, both `OutOfMemoryError`), 31 s

L100 on the current build needs exactly the gate's 600 MiB (576 MiB is not enough): it passes AC-2 and the PROJ-18 gate, but with less than one ladder step of headroom.

## Bugs
- None.

## Security
- No findings. Generated keys and JWS live only in temporary folders and are deleted; workflow inputs reach the shell only through environment variables (no expression injection); the workflow has `contents: read` and checks out without persisted credentials.

## Automated Tests
- Unit: `MeasurementLogicTest` (15 tests: ladder, search incl. EC-1, EC-2, EC-5, EC-6, failures, wall time, child result classification incl. EC-4, table, ratio, AC-2, AC-3, inputs incl. EC-3), `MeasurementSetsTest` (9 tests: all seven sets in small size give their expected decision through the child's code; unexpected decisions; set content of L10 and M100) · Integration: unchanged (`MemoryGateIT`) · no E2E (library).

## Screenshots
- None (no UI).
