# Implementation Plan: SWTOR Combat Log Parser

**Branch**: `001-swtor-combat-log-parser` | **Date**: 2026-12-14 | **Spec**: [spec.md](./spec.md)

**Input**: Refactor the existing `CombatLogWatcher`; remove JPowerShell and Guice, retain
Log4j2, validate committed demo logs against actual local SWTOR logs, and support cross-platform
operation.

## Summary

Replace whole-file line counting and reverse-tail reads with incremental byte-offset reading of the
newest combat log. Use JDK file-system APIs with periodic reconciliation so watcher events are
only hints, not the source of truth. Preserve the existing library role and Log4j2, remove
PowerShell/Guice wiring, and deliver an immutable typed event per supported record plus structured
diagnostics.

The local live logs and committed fixture share the same five-section record structure, but the
fixture omits live record families and suffix variants. The design therefore keeps the five-section
format as the compatibility baseline while expanding sanitized test coverage from live samples.

## Technical Context

**Language/Version**: Java 27; local toolchain observed as Temurin 27.0.1.1.

**Primary Dependencies**: JDK NIO and `WatchService`; Log4j2 remains. Remove Guice, JPowerShell,
and Commons IO because their current watcher/tail uses will be replaced by JDK APIs. Keep Commons
Lang only where parsing still uses it. Remove the test-only random-number dependency when its
randomized watcher test is replaced. No new runtime dependency is planned.

**Storage**: Append-only text files in the user's SWTOR CombatLogs directory; no database or
historical event store.

**Testing**: Maven and JUnit Jupiter; use temporary directories for watcher integration tests and
the existing combat-log fixtures for parser tests. Keep Awaitility where it improves bounded
eventual assertions; remove randomized sleeps from watcher tests.

**Target Platform**: Windows and Linux CI. Keep the implementation OS-neutral so it can also run
on other Java 27 platforms; accept an explicit directory when the game log folder is not in the
system's default Documents location.

**Project Type**: Java library with an asynchronous file-watching service; no GUI or required CLI.

**Performance Goals**: Deliver 1,000 appended records within 5 seconds and notice a newly created
log within 2 seconds. Process work proportional to newly appended bytes, not total file size.

**Constraints**: At startup, skip bytes already present in the newest file; start new files at byte
zero and stop consuming the previous file. Use explicit Windows-1252 decoding for the observed live
logs, accept CRLF and LF delimiters, and retain only an active-file cursor plus a bounded partial
line buffer. Cap a single incomplete line at 64 KiB and report oversized input rather than growing
memory without bound.

**Scale/Scope**: One active SWTOR log at a time. At inspection, four local files contained 631
non-empty records; observed maximum line length was 339 characters. The active file was changing
during inspection, so counts are a snapshot, not a workload limit.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **Code quality and correctness — PASS**: Explicit construction replaces injection; invalid
  startup paths and I/O failures are surfaced, while malformed individual records produce
  structured diagnostics without silently stopping the stream.
- **Tests as required evidence — PASS**: Add parser and watcher coverage for startup offsets,
  batched/partial appends, rollover, malformed records, and cross-platform behavior.
- **Maintainability and simplicity — PASS**: One watcher worker, one active cursor, and no
  unbounded event queue. Do not add a framework or runtime dependency.
- **Performance and memory efficiency — PASS**: Read only bytes after the saved offset; never scan
  the entire file on each change; bound partial-line memory and measure burst/rotation behavior.
- **Modern Java and stable technology — PASS**: Use stable Java 27 APIs and immutable record /
  sealed-domain types where they clarify event structure. No preview APIs.
- **Platform independence — PASS**: Use `Path`, `FileChannel`, and `WatchService`, plus periodic
  reconciliation for lossy or delayed notifications. Add Windows and Linux CI coverage; avoid
  path-separator and default-charset assumptions.

No constitutional exception is required.

## Project Structure

### Documentation (this feature)

```text
specs/001-swtor-combat-log-parser/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/
    └── public-api.md
```

### Source Code (repository root)

```text
pom.xml
src/
├── main/java/
│   ├── module-info.java
│   └── dev/tim9h/swtor/parser/
│       ├── CombatLogWatcher.java
│       ├── bean/                 # Public typed event and value models
│       └── utils/                # Line parser, incremental reader, diagnostics
└── test/
    ├── java/dev/tim9h/swtor/parser/
    │   ├── CombatLogWatcherTest.java
    │   └── bean/                 # Parser and value-model tests
    └── resources/
        └── combatlogs.txt         # Sanitized/current-format parser fixture
```

**Structure Decision**: Keep the existing Maven project and package layout to limit unrelated
renames. Refactor the watcher and parser internals in place; remove obsolete `TextFileUtils`,
`TextFileUtilsPS`, Commons IO, the test-only random-delay dependency, and Guice test/demo wiring.
Update `module-info.java`, `pom.xml`, and the Maven workflow for the new dependency and
platform-test policy.

## Design Decisions

1. Register the directory watch before the initial scan. Choose the newest timestamped matching
   file at startup and set its cursor to the current byte length; if none exists, wait for the
   first matching file. If the log directory is absent, retry directory discovery and report the
   condition instead of exiting silently.
2. Use `WatchService` events to wake the worker, then reconcile the active path and file size on a
   bounded interval. Rescan after `OVERFLOW` and on periodic timeouts. On rollover, start the new
   file at offset zero and ignore the old file thereafter.
3. Open a read channel at the saved offset for each read cycle and close it afterward. This avoids
   retaining file handles across SWTOR rotation on Windows. Track file identity when available,
   but also detect truncation and replacement without assuming `fileKey()` is supported.
4. Decode bytes with an explicit Windows-1252 charset, split on CRLF or LF, and retain an incomplete
   trailing record until its line ending arrives. Use a reusable read buffer and a 64 KiB maximum
   line size.
5. Model common record fields once and use typed variants only for the eight record types observed
   in the committed fixture and inspected live logs. Throw `UnsupportedCombatLogTypeException`
   for an unrecognized family or type; the watcher converts it to a structured diagnostic and
   continues with later lines. Treat numeric angle-bracket suffixes as threat data and `v...`
   suffixes as version metadata; retain the raw suffix for forward compatibility.
6. Deliver records and diagnostics serially to consumers from one worker. Do not queue the full
   backlog in memory. Keep Log4j2 for operational logging and avoid logging entire user records.

## Risks and Mitigations

| Risk | Mitigation |
|------|------------|
| Watch notifications are coalesced, delayed, or lost | Reconcile file state on timed polls and rescan on `OVERFLOW`. |
| Rotation occurs while a file is open | Close the channel after each read cycle; test rename/create behavior on Windows and Linux. |
| Live records contain character names or other user data | Use redacted fixtures; never commit raw local combat logs or log full malformed lines. |
| SWTOR adds record families or changes suffix meaning | Throw a typed unsupported-record exception, surface a watcher diagnostic, and add the new type only with a typed model and acceptance fixture. |
| Default Documents location is redirected | Keep a platform-aware default resolver and retain explicit path configuration. |

## Complexity Tracking

No constitution violations or additional architectural layers are planned.

## Post-Design Constitution Check

*GATE: Re-evaluated after Phase 1 design artifacts.*

- **Code quality and correctness — PASS**: The API distinguishes startup errors, transient I/O
  diagnostics, malformed records, and consumer failures; it does not report a false successful
  start.
- **Tests as required evidence — PASS**: Design includes focused parser, lifecycle, rollover,
  encoding, burst, partial-line, and Windows/Linux filesystem tests.
- **Maintainability and simplicity — PASS**: Direct construction and JDK file APIs remove
  unnecessary injection and shell integrations; the existing Maven project structure is retained.
- **Performance and memory efficiency — PASS**: Cursor-based reading, one active file, a bounded
  64 KiB partial-line buffer, and no full-history queue or repeated line count bound resource use.
- **Modern Java and stable technology — PASS**: Java 27 stable NIO APIs and immutable event
  variants are used without preview features.
- **Platform independence — PASS**: Windows and Linux are CI targets; path resolution is
  platform-aware and overridable; the watcher reconciles state instead of depending on notification
  timing.

No post-design constitutional violations remain.
