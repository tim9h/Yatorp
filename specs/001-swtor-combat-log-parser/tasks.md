---

description: "Implementation tasks for the SWTOR combat log parser"
---

# Tasks: SWTOR Combat Log Parser

**Input**: Design documents from `specs\001-swtor-combat-log-parser\`

**Prerequisites**: `plan.md` and `spec.md`; supporting design is in `research.md`,
`data-model.md`, `contracts\public-api.md`, and `quickstart.md`.

**Tests**: Focused parser and watcher tests are included because the feature specification and
project constitution require repeatable behavioral evidence.

**Organization**: Tasks are grouped by user story so each story can be implemented and verified as
an incremental deliverable.

## Phase 1: Setup

**Purpose**: Project initialization and shared setup.

The Java 27 Maven project, JUnit test framework, package structure, and logging configuration
already exist. No additional project-initialization task is required.

## Phase 2: Foundational

**Purpose**: Blocking shared prerequisites.

No separate foundational implementation is required: the existing project infrastructure can
support the story-specific parser and watcher changes. User-story work begins with focused tests.

---

## Phase 3: User Story 1 - Receive newly appended combat events (Priority: P1) - MVP

**Goal**: Deliver only complete records appended after monitoring starts, exactly once and in
source order, including records arriving in bursts or across partial writes.

**Independent Test**: Start with a correctly named file containing old records, append a burst of
1,000 known records and one split record, and verify old records are skipped, all new records
arrive once and in order, the split record waits for its delimiter, and the burst is delivered
within 5 seconds.

### Tests for User Story 1

- [X] T001 [US1] Add deterministic startup-offset, batched-append, partial-line, ordering, and 1,000-record/5-second acceptance tests in `src\test\java\dev\tim9h\swtor\parser\CombatLogWatcherTest.java`.

### Implementation for User Story 1

- [X] T002 [US1] Implement byte-offset reads, LF/CRLF framing, and bounded partial-line carry-over in `src\main\java\dev\tim9h\swtor\parser\utils\IncrementalLogReader.java` and `src\main\java\dev\tim9h\swtor\parser\TailCursor.java`; follow `data-model.md` fields `Tail Cursor and Monitor State.activePath`, `.byteOffset`, `.partialLine`, `.lastLineTime`, and `.status`, including the 64 KiB partial-line limit.
- [X] T003 [US1] Integrate the reader into a single ordered watcher worker using JDK `WatchService` notifications plus timed reconciliation in `src\main\java\dev\tim9h\swtor\parser\CombatLogWatcher.java`; preserve the existing consumer entry point and explicit-path overload while ensuring reads process only newly appended bytes.

**Checkpoint**: Appends to the selected file produce complete `CombatLog` objects once and in
order, without replaying pre-start content or retaining full log history.

---

## Phase 4: User Story 2 - Follow the newest combat log (Priority: P1)

**Goal**: Select the newest matching file at startup, switch to a newer file, and never consume
the previous file after switching.

**Independent Test**: Exercise startup with multiple matching files, startup with no matching file,
and file rotation with unread complete records in the old file and records already present in the
new file; verify that old startup contents are skipped, old unread records are drained before the
switch, later old-file appends are ignored, and a first-created file is read from byte zero.

### Tests for User Story 2

- [X] T004 [US2] Add deterministic tests for newest-file selection, no-file startup, new-file contents available before notification, duplicate notifications, draining unread old-file records, and ignored old-file appends in `src\test\java\dev\tim9h\swtor\parser\CombatLogRotationTest.java`.

### Implementation for User Story 2

- [X] T005 [US2] Implement filename validation, timestamp ordering, and active-file identity metadata in `src\main\java\dev\tim9h\swtor\parser\CombatLogFile.java` and `src\main\java\dev\tim9h\swtor\parser\utils\CombatLogFileSelector.java`; follow `data-model.md` fields `Combat Log File.path`, `.filenameTimestamp`, `.fileIdentity`, and `.active`.
- [X] T006 [US2] Integrate initial selection and rotation into `src\main\java\dev\tim9h\swtor\parser\CombatLogWatcher.java` and `src\main\java\dev\tim9h\swtor\parser\utils\IncrementalLogReader.java`; start existing startup files at their current byte length, drain complete available records from the old file before switching, discard its incomplete trailing line, start new files at byte zero, and ignore later old-file appends.

**Checkpoint**: The watcher follows only the newest timestamped combat log and reads a new
post-start file from its beginning.

---

## Phase 5: User Story 3 - Consume typed events without a graphical interface (Priority: P2)

**Goal**: Convert the eight record types observed in the committed fixture and inspected live logs
into typed events. Unknown types throw a typed exception; watcher processing reports the failure
and continues with later records.

**Independent Test**: Parse a sanitized fixture covering `ApplyEffect`, `AreaEntered`,
`DisciplineChanged`, `Event`, `RemoveEffect`, `ModifyCharges`, `Restore`, and `Spend`; verify event
fields and suffix interpretation, assert direct parsing throws for an unknown type, and assert
watcher processing reports it and continues without a GUI.

### Tests and fixtures for User Story 3

- [X] T007 [P] [US3] Add sanitized fixture records for the eight initially supported types in `src\test\resources\combatlogs.txt`: `ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`, `RemoveEffect`, `ModifyCharges`, `Restore`, and `Spend`, including numeric and `v...` suffixes; do not copy raw user combat logs or private character data.
- [X] T008 [US3] Extend `src\test\java\dev\tim9h\swtor\parser\bean\CombatLogParserTest.java` to assert typed variants and field values for every fixture record, that direct parsing throws `UnsupportedCombatLogTypeException` for an unknown type, and that the exception identifies the unrecognized type without exposing a full raw line.

### Implementation for User Story 3

- [X] T009 [US3] Implement actor and ability value models in `src\main\java\dev\tim9h\swtor\parser\bean\Actor.java`, `src\main\java\dev\tim9h\swtor\parser\bean\Entity.java`, `src\main\java\dev\tim9h\swtor\parser\bean\Ability.java`, and `src\main\java\dev\tim9h\swtor\parser\bean\Effect.java`; follow `data-model.md` fields `Actor.entityId`, `.entityInstanceId`, `.companionId`, `.companionInstanceId`, `.kind`, `.displayName`, `.companion`, `.position`, `.orientation`, `.currentHealth`, `.maximumHealth`, `.currentResource`, `.maximumResource`, and `Ability.displayName`, `.secondaryName`, `.identifier`, `.originalStructuredText`.
- [X] T010 [US3] Add immutable event and payload types for the eight supported record types in `src\main\java\dev\tim9h\swtor\parser\bean\CombatLogEvent.java`, `CombatEventPayload.java`, `RecordFamily.java`, `EffectChange.java`, `StateEvent.java`, `AreaEntered.java`, `DisciplineChanged.java`, and `ResourceEvent.java`; follow `data-model.md` fields `CombatLog Event.timestamp`, `.source`, `.target`, `.ability`, `.recordFamily`, `.recordFamilyId`, `.payload`, `.rawSuffix`, `.threat`, `.versionTag`, `EffectChange.actionFamily`, `.actionIdentifier`, `.effectName`, `.effectIdentifier`, `.charges`, `.chargesIdentifier`, `StateEvent.eventName`, `.eventIdentifier`, `.stateValue`, `AreaEntered.areaName`, `.areaIdentifier`, `.difficultyName`, `.difficultyIdentifier`, `DisciplineChanged.combatStyleName`, `.combatStyleIdentifier`, `.disciplineName`, `.disciplineIdentifier`, and `ResourceEvent.action`, `.resourceName`, `.resourceIdentifier`, `.value`; do not add an unknown-event variant.
- [X] T011 [US3] Implement the record-family parser and structured recoverable diagnostics in `src\main\java\dev\tim9h\swtor\parser\utils\CombatLogParser.java`, `src\main\java\dev\tim9h\swtor\parser\bean\CombatLog.java`, `src\main\java\dev\tim9h\swtor\parser\bean\ParserDiagnostic.java`, and `src\main\java\dev\tim9h\swtor\parser\utils\UnsupportedCombatLogTypeException.java`; follow `data-model.md` fields `Parser Diagnostic.kind`, `.path`, `.byteOffset`, and `.message`, throw for any unrecognized record family/type, and distinguish numeric threat suffixes from `v...` version tags.
- [X] T012 [US3] Expose typed events and diagnostics to programmatic consumers while preserving compatible watcher entry points in `src\main\java\dev\tim9h\swtor\parser\CombatLogWatcher.java`, and verify delivery and recovery in `src\test\java\dev\tim9h\swtor\parser\CombatEventDeliveryTest.java`; log callback failures through Log4j2 and include complete malformed or unsupported lines in diagnostics.

**Checkpoint**: All eight initially supported record types map to typed events. Direct parser
calls throw for unknown types; watcher processing reports the exception as a diagnostic and
continues after malformed or unsupported records. The API requires no graphical interface.

---

## Phase 6: User Story 4 - Use the parser across supported platforms (Priority: P2)

**Goal**: Support an alternate log directory and recover from temporary directory or file
unavailability with consistent Windows and Linux parsing behavior.

**Independent Test**: Run the same fixture on Windows and Linux, monitor an explicitly supplied
directory, remove and restore that directory during monitoring, and verify parsing resumes without
replaying already delivered records.

### Tests for User Story 4

- [X] T013 [P] [US4] Add platform-neutral tests for explicit-directory configuration, absent/default-directory handling, and directory removal/restoration recovery in `src\test\java\dev\tim9h\swtor\parser\CombatLogPlatformTest.java`.

### Implementation for User Story 4

- [X] T014 [US4] Implement a non-GUI default Documents/log-directory resolver and retryable directory/file discovery in `src\main\java\dev\tim9h\swtor\parser\utils\CombatLogDirectoryResolver.java` and `src\main\java\dev\tim9h\swtor\parser\CombatLogWatcher.java`; preserve the explicit `Path` override, report temporary access failures through diagnostics, and resume from the saved cursor.
- [X] T015 [P] [US4] Extend `.github\workflows\maven.yml` to run the JDK 27 Maven verification job on Windows and Linux, retaining the existing build command and publication behavior.

**Checkpoint**: The same sanitized fixture produces equivalent values and ordering on both
platforms, and monitoring recovers after temporary directory or file unavailability.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Remove obsolete integrations, record operational guidance, and verify resource
budgets and all acceptance criteria.

- [X] T016 Remove Guice, JPowerShell, Commons IO, and obsolete random-delay test dependencies from `pom.xml` and `src\main\java\module-info.java`; delete unused `TextFileUtils.java`, `TextFileUtilsCommons.java`, `TextFileUtilsPS.java`, and `CombatlogAlterationListener.java`, remove `ParserModule.java`, and update `SWToRParserDemo.java` to use direct construction.
- [X] T017 Update `specs\001-swtor-combat-log-parser\contracts\public-api.md` and `specs\001-swtor-combat-log-parser\quickstart.md` to match the implemented API, lifecycle, diagnostics, supported fixture coverage, and cross-platform validation commands.
- [X] T018 Add an opt-in one-hour bounded-memory soak test in `src\test\java\dev\tim9h\swtor\parser\CombatLogMemorySoakTest.java` and its test-profile configuration in `pom.xml`; record peak memory and measured throughput/rotation latency against `SC-002` through `SC-004` in `specs\001-swtor-combat-log-parser\quickstart.md`.
- [X] T019 Run `mvn -B -s .mvn\settings.xml verify` and the documented cross-platform and opt-in soak checks; record actual outcomes and any platform-specific limitations in `specs\001-swtor-combat-log-parser\quickstart.md`.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: Existing Maven/JDK/test infrastructure is already present; no setup task
  blocks implementation.
- **Foundational (Phase 2)**: No separate blocking task is needed.
- **User Story 1 (Phase 3)**: Starts after the existing project prerequisites; T001 → T002 → T003.
- **User Story 2 (Phase 4)**: Depends on the incremental watcher from User Story 1; T004 → T005
  → T006.
- **User Story 3 (Phase 5)**: Fixture and parser-model work can proceed independently of file
  rotation. Consumer integration T012 requires the watcher from User Story 1.
- **User Story 4 (Phase 6)**: Depends on watcher lifecycle and rotation behavior from User Stories
  1 and 2, and the diagnostic consumer contract from User Story 3.
- **Polish (Phase 7)**: Depends on all four user stories; run final verification after dependency
  and documentation updates.

### User Story Dependency Graph

```text
Existing project foundation
  ├── US1: appended-record delivery
  │     └── US2: newest-file selection and rotation
  └── US3: typed parser and diagnostics
        └── US4: cross-platform configuration and recovery
US1 + US2 + US3 + US4
  └── Polish and full validation
```

US3 parser models and fixtures can be developed in parallel with US1/US2 watcher work. US4
platform tests and CI-matrix changes are separate-file work and can be prepared in parallel after
the US2 behavior is defined.

### Parallel Opportunities

- **User Story 1**: No parallel implementation tasks; write and run T001 before implementing T002
  and T003.
- **User Story 2**: No parallel implementation tasks; the selector must be tested before it is
  integrated with the watcher.
- **User Story 3**: T007 fixture preparation can proceed alongside US1/US2 watcher work. Keep
  parser tests ahead of model/parser implementation.
- **User Story 4**: T013 platform tests and T015 CI matrix changes touch different files and can
  proceed in parallel after US2 behavior is settled.
- **Polish**: Keep dependency cleanup, documentation synchronization, soak validation, and final
  verification ordered because they share build configuration or documentation outputs.

### Parallel Execution Examples

```text
While US1 watcher implementation is underway:
  Task T007: Add sanitized record-family fixtures in src\test\resources\combatlogs.txt
  Task T001: Add deterministic append-delivery tests in CombatLogWatcherTest.java

After US2 behavior is defined:
  Task T013: Add platform recovery tests in CombatLogPlatformTest.java
  Task T015: Add the Windows/Linux Maven CI matrix in .github\workflows\maven.yml
```

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete T001–T003.
2. Verify startup offsets, bursts, partial lines, ordering, and the 1,000-record/5-second target.
3. Stop at the US1 checkpoint; the watcher can deliver newly appended records before rotation,
   comprehensive typed-event coverage, or cross-platform recovery is added.

### Incremental Delivery

1. Deliver US1 append handling as the MVP.
2. Add US2 newest-file selection and rotation, then verify the old file is ignored.
3. Add US3 typed variants and diagnostics using sanitized fixtures.
4. Add US4 directory configuration, recovery, and Windows/Linux CI coverage.
5. Remove obsolete dependencies, update API guidance, measure memory/performance, and run final
   verification.

### Story Counts and Independent Criteria

- **US1**: 3 tasks. Independently test startup offset, complete/incomplete appends, exactly-once
  ordering, and 1,000 records within 5 seconds.
- **US2**: 3 tasks. Independently test newest-file selection, initial skip semantics, first-file
  creation, rotation, and ignored old-file appends.
- **US3**: 6 tasks. Independently test all eight initially supported types, field mapping, suffix
  handling, typed exceptions for unknown types, watcher diagnostics, continued parsing, and no-GUI
  use.
- **US4**: 3 tasks. Independently test explicit paths, temporary unavailability/recovery, and
  equivalent Windows/Linux results.
- **Polish**: 4 tasks. Verify obsolete integrations are removed, docs match behavior, measured
  memory/latency meet budgets, and Maven/cross-platform checks pass.

## Format Validation

All implementation tasks use the required unchecked checkbox, sequential `T###` identifier,
`[P]` marker only for parallelizable tasks, `[US#]` labels only in user-story phases, and explicit
repository file paths.
