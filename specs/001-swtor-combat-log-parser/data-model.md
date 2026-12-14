# Data Model: SWTOR Combat Log Parser

This design models each complete input line as a typed event and keeps only bounded parser state
for the active file. Raw user combat logs are not persisted by the parser or committed as fixtures.

## Combat Log File

Represents one timestamp-named file in the CombatLogs directory.

| Field | Type | Rules |
|------|------|-------|
| `path` | `Path` | Must identify a regular file matching the expected combat filename pattern. |
| `filenameTimestamp` | `LocalDateTime` | Parsed from the filename and used to select the newest file and supply the event date. |
| `fileIdentity` | Optional file key / creation metadata | File key may be unavailable; never rely on it as the sole identity check. |
| `active` | Boolean | At most one file is active for a watcher instance. |

At startup, select the newest matching file and initialize its cursor at the existing byte length.
A matching file created after startup becomes active at byte offset zero; once switched, the
previous file is ignored.

## Tail Cursor and Monitor State

Represents transient state for incremental reading.

| Field | Type | Rules |
|------|------|-------|
| `activePath` | `Path?` | Null while waiting for the first matching file. |
| `byteOffset` | Non-negative integer | Offset immediately after the last byte read from the active file. |
| `partialLine` | Bounded byte/character buffer | Retains only bytes after the most recent line delimiter; maximum 64 KiB. |
| `lastLineTime` | `LocalTime?` | Used to detect midnight rollover when constructing event timestamps. |
| `status` | Enum | `STARTING`, `WAITING_FOR_DIRECTORY`, `WAITING_FOR_FILE`, `TAILING`, `STOPPED`, or `FAILED`. |

State transitions:

```text
STARTING -> WAITING_FOR_DIRECTORY -> WAITING_FOR_FILE -> TAILING -> TAILING (new file)
    |                  |                   |                |
    +------------------+-------------------+----------------+--> STOPPED
                                                         +--> FAILED (fatal service/consumer failure)
```

Transient file-not-found or access errors produce diagnostics and retry; malformed individual
records do not change the monitor state.

## CombatLog Event

One completed record from the five-section SWTOR combat-log line format.

### Common fields

| Field | Type | Rules |
|------|------|-------|
| `timestamp` | `LocalDateTime` | Combine the file date with the line's time-of-day; advance the date when time wraps across midnight. |
| `source` | `Actor?` | May be absent for metadata events. |
| `target` | `Actor?` | May be empty or use `=` to refer to the source. |
| `ability` | `Ability?` | Preserve both display text and its identifier when present. |
| `recordFamily` | `String` / enum | Event-family name from the fifth bracket section; retain unknown names. |
| `recordFamilyId` | Decimal identifier string | Preserve as text to avoid overflow or loss of large identifiers. |
| `payload` | Typed event-family value | Holds event-specific effect, state, resource, area, or discipline data. |
| `rawSuffix` | Optional string | Preserve any unclassified trailing metadata without treating it as a version. |
| `threat` | Optional decimal | Parsed from a numeric angle-bracket suffix when present. |
| `versionTag` | Optional string | Parsed from a `v...` suffix when present. |

Use an immutable common event contract with typed variants for effect changes, state/metadata
events, resource events, and unknown event families. Recognized event IDs and names remain
available even if a future version introduces an unfamiliar payload.

### Actor

Represents a player, NPC, companion, empty actor, or source alias.

- Preserve entity and companion identifiers as decimal strings.
- Keep player/NPC kind, display name, optional companion, optional position/orientation, and
  current/maximum health/resource values when present.
- Empty brackets represent no actor; `=` represents the source actor and is resolved without
  creating a duplicate identity.
- Names are Unicode text; parsing identifiers must not depend on the display name's locale.

### Ability

Represents an optional action/ability descriptor.

- Fields: display name, optional secondary name, identifier, and original structured text.
- Empty and identifier-only abilities are valid.

### Event Payload Variants

- **EffectChange**: action family and identifier, effect name and identifier; includes
  `ApplyEffect`, `RemoveEffect`, and `ModifyCharges`.
- **StateEvent**: event name and identifier plus optional state value; includes generic `Event`
  records such as target changes.
- **AreaEntered**: area name/identifier and optional difficulty name/identifier.
- **DisciplineChanged**: combat-style and discipline names/identifiers.
- **ResourceEvent**: resource action/name/value; includes `Restore` and `Spend`.
- **UnknownEvent**: unrecognized family/payload preserved as structured fields, with a diagnostic.

The variants are driven by observed records and the documented supported game format; they are
not an exhaustive hard-coded list of numeric IDs.

## Parser Diagnostic

Represents a recoverable problem associated with a file or record.

| Field | Type | Rules |
|------|------|-------|
| `kind` | Enum | `MALFORMED_RECORD`, `UNKNOWN_RECORD`, `OVERSIZED_LINE`, `FILE_UNAVAILABLE`, or `IO_ERROR`. |
| `path` | `Path?` | File associated with the issue, if known. |
| `byteOffset` | Non-negative integer? | Offset where processing detected the issue, if known. |
| `message` | String | Concise and actionable; must not include a full raw line or character names by default. |

Malformed or unsupported lines produce a diagnostic and do not prevent subsequent complete lines
from being processed. Directory and active-file access errors are retried where possible.

## Input and Resource Invariants

- Decode live files with explicit Windows-1252; never use the machine default charset.
- Accept both LF and CRLF line endings; a final line without a delimiter remains pending.
- Process each complete supported line exactly once and in source order.
- Keep only the active file cursor, one read buffer, one partial-line buffer, and the event currently
  being delivered; do not retain full log history.
- If an incomplete line exceeds 64 KiB, emit `OVERSIZED_LINE` and discard through the next line
  delimiter to restore framing.
