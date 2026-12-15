# Feature Specification: SWTOR Combat Log Parser

**Feature Branch**: `develop`

**Created**: 2026-12-14

**Status**: Ready for Planning

**Input**: User description: "Build a combat log parser for SWTOR. No GUI is required; parse logs into different Java objects depending on the log. SWTOR writes combat logs in Windows under Documents\Star Wars - The Old Republic\CombatLogs\, with filenames such as combat_2026-12-12_21_58_22_767737.txt. Read lines appended after application startup. Lines may arrive milliseconds apart or in batches. When a new file is created, the older file no longer matters; only the newest file is updated."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Receive newly appended combat events (Priority: P1)

As a consumer of combat data, I need complete records appended after monitoring starts to be parsed
as they arrive, so I can use current combat events without replaying old log history.

**Why this priority**: Receiving new records is the primary purpose of the parser.

**Independent Test**: Start monitoring an existing log, append known records, and verify that only
the new records are produced once and in source order.

**Acceptance Scenarios**:

1. **Given** a log contains records before monitoring starts, **When** new complete records are
   appended, **Then** only the appended records are produced.
2. **Given** several complete records are appended in one write or in rapid successive writes,
   **When** the parser processes them, **Then** every record is produced exactly once and in order.
3. **Given** the final appended record is incomplete, **When** its remaining text and line ending
   arrive later, **Then** it is produced once only after the record is complete.

---

### User Story 2 - Follow the newest combat log (Priority: P1)

As a consumer of live combat data, I need the parser to switch to a newly created combat log and
stop reading the previous one, so that only the active game log contributes events.

**Why this priority**: SWTOR rotates combat logs, and continuing to consume the old file would
produce stale or duplicate events.

**Independent Test**: Start with one active log, create a newer matching log, append records to
both, and verify that only records from the newer log are produced after the switch.

**Acceptance Scenarios**:

1. **Given** multiple matching logs exist when monitoring starts, **When** monitoring begins,
   **Then** the newest log is selected and its pre-existing contents are ignored.
2. **Given** a log is being monitored, **When** a newer matching log is created, **Then** all
   complete unread records already available in the previous log are produced before switching,
   complete records in the new log are then produced from its beginning, and subsequent appends to
   the older log are ignored.
3. **Given** no matching log exists when monitoring starts, **When** the first matching log is
   created, **Then** monitoring begins at the start of that new log.

---

### User Story 3 - Consume typed events without a graphical interface (Priority: P2)

As an application consuming combat data, I need recognized combat records represented as typed
event objects and made available programmatically, so I can use the data without a graphical
interface.

**Why this priority**: Typed objects are the intended output and a GUI is explicitly out of scope.

**Independent Test**: Provide a fixture containing supported record types and verify that each
record produces the corresponding typed event, with no GUI required.

**Acceptance Scenarios**:

1. **Given** a supported combat record, **When** it is parsed, **Then** the corresponding typed
   event object is made available to the consumer.
2. **Given** a malformed record, **When** it is encountered, **Then** a structured diagnostic is
   made available and monitoring continues with later records.
3. **Given** a record with an unrecognized type, **When** the parser is called directly, **Then**
   it throws a typed exception; when encountered during monitoring, the watcher exposes that
   failure as a diagnostic and continues with later records.
4. **Given** a consumer uses the parser, **When** it processes combat records, **Then** it can do
   so without opening or interacting with a graphical interface.
5. **Given** a fixture for each currently supported record type, **When** the fixture is parsed,
   **Then** each record is represented by its corresponding typed event object.

---

### User Story 4 - Use the parser across supported platforms (Priority: P2)

As a consumer on a supported operating system, I need the same combat records to be parsed
consistently and need monitoring to recover from temporary access problems, so the parser remains
useful outside a Windows-only setup.

**Why this priority**: Cross-platform behavior is a project requirement, and log locations or
availability can differ between environments.

**Independent Test**: Run the same fixture from the default or an alternate log directory on each
supported operating system, then simulate temporary loss and restoration of directory access.

**Acceptance Scenarios**:

1. **Given** the default log directory is absent or stored elsewhere, **When** the consumer
   supplies an alternate directory, **Then** the parser monitors that directory without requiring
   a graphical interface.
2. **Given** the same log fixture is available on each supported operating system, **When** it is
   parsed, **Then** the event types, values, and ordering are identical.
3. **Given** access to the active file is temporarily lost, **When** access is restored,
   **Then** the consumer receives a diagnostic and monitoring resumes without replaying records
   already produced.

### Edge Cases

- A record is only partially written when monitoring reads the file.
- Many records arrive together, or successive writes occur within milliseconds.
- A new file receives records before the parser notices its creation.
- The previous file receives additional appends after the parser switches to a newer file.
- The active file becomes temporarily unavailable or the log directory is inaccessible.
- No matching file exists at startup, or the default log directory has been moved.
- The log contains an unsupported record type, malformed record, or unexpected line ending.
- The parser receives duplicate file notifications for the same newly created file.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The parser MUST monitor the current user's Documents folder at
  `Star Wars - The Old Republic/CombatLogs` by default and MUST allow a consumer to provide an
  alternate log directory.
- **FR-002**: The parser MUST identify combat log files matching the supplied filename pattern
  `combat_YYYY-MM-DD_HH_MM_SS_microseconds.txt` and select the newest matching file when
  monitoring starts.
- **FR-003**: When monitoring starts with an existing file, the parser MUST ignore all content
  already present and process only complete records appended after monitoring starts.
- **FR-004**: The parser MUST convert the currently supported record types found in the committed
  test fixture and inspected live SWTOR logs into typed event objects: `ApplyEffect`,
  `AreaEntered`, `DisciplineChanged`, `Event`, `RemoveEffect`, `ModifyCharges`, `Restore`, and
  `Spend`. These are the initial supported types; additional types may be added later with
  fixtures and typed models.
- **FR-005**: The parser MUST preserve record order and produce each supported appended record
  exactly once, including when multiple records arrive together or in rapid succession.
- **FR-006**: The parser MUST buffer incomplete trailing records and MUST NOT produce them until
  their complete line has arrived.
- **FR-007**: When a newer matching file is created, the parser MUST first process all complete
  unread records already available in the previous file, then switch to the new file and process
  its complete records from the beginning. It MUST ignore subsequent appends to the previous file.
- **FR-008**: If no matching log exists when monitoring starts, the parser MUST wait for a matching
  file and process its records from the beginning.
- **FR-009**: A parser call on an unrecognized record type MUST throw a typed exception. During
  file monitoring, the watcher MUST expose that failure as a structured diagnostic and MUST
  continue processing subsequent records. Malformed records MUST produce a structured diagnostic
  and MUST NOT stop subsequent processing.
- **FR-010**: The parser MUST make parsed event objects and record diagnostics available to a
  programmatic consumer and MUST NOT require a graphical interface.
- **FR-011**: Core parsing behavior MUST be operating-system independent. The parser MUST support
  the documented platform matrix, which includes Windows and at least one non-Windows operating
  system.
- **FR-012**: The parser MUST process records incrementally and MUST NOT retain the full log
  history in memory.
- **FR-013**: If the log directory or active file is unavailable, the parser MUST report the
  condition to its consumer and continue monitoring for recovery where possible.

### Key Entities

- **Combat Log**: A timestamp-named file containing an ordered sequence of combat records.
- **Combat Record**: One complete line in a combat log, representing an event written by the game.
- **Typed Event Object**: A structured representation of a supported combat record, with its
  record-specific type and fields.
- **Record Diagnostic**: Information identifying a malformed record or a typed exception caught
  while monitoring an unsupported record type, without stopping later records.
- **Active Log**: The newest matching combat log currently being followed.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For a test log, zero records present before monitoring starts are produced, and every
  supported complete record appended afterward is produced exactly once and in order.
- **SC-002**: A burst of 1,000 supported records is available to the consumer within 5 seconds of
  the final append, with no missing or duplicate records.
- **SC-003**: After a newer file is created, records appended to it are available within 2 seconds;
  no records appended to the older file after the switch are produced.
- **SC-004**: During a one-hour test, retained parser memory does not grow in proportion to the
  total number of processed records.
- **SC-005**: The same fixture produces identical event types, values, and ordering on Windows and
  at least one non-Windows platform in the documented platform matrix.
- **SC-006**: Each of the eight initially supported record types listed in FR-004 has a
  corresponding acceptance fixture and is recognized as its defined event type. A type outside
  this initial set throws the typed unsupported-record exception.

## Assumptions

- Monitoring start is the application's startup point for purposes of deciding which records are
  new. Content already present in the selected file is not replayed.
- If monitoring starts without a matching file, the first matching file created afterward is read
  from its beginning.
- The timestamp embedded in the supplied filename pattern determines which matching file is
  newest.
- The default directory is resolved from the current user's Documents location on each supported
  operating system; consumers can specify another directory if SWTOR stores logs elsewhere.
- The game appends complete records using newline-delimited text. A trailing incomplete line is
  held until its line ending arrives; if the active file is replaced, any incomplete tail from the
  previous file is discarded.
- Bytes already present at monitoring start, including an incomplete trailing record, are treated
  as pre-start content and ignored through the next line ending.
- Unsupported or malformed records are reported as diagnostics, while supported records continue
  to be delivered.
- The initial supported set is limited to the five record types in the committed fixture
  (`ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`, and `RemoveEffect`) plus the three
  additional types observed in inspected live logs (`ModifyCharges`, `Restore`, and `Spend`).
- Record types outside this observed set are not silently accepted or modeled as generic events;
  direct parser calls throw a typed exception, while the watcher reports a diagnostic and
  continues.
- The supported game version is the current live SWTOR version when this feature is implemented.
- The initial throughput and visibility targets are 1,000 records within 5 seconds and new-file
  records within 2 seconds; these are default acceptance targets pending representative workload
  data.
