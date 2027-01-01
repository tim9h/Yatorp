# Public API Contract: Combat Log Watcher

## Purpose

The library monitors one SWTOR combat log and delivers parsed event objects and structured
diagnostics to programmatic consumers. It does not create a GUI or retain event history.

## Configuration and lifecycle

- `CombatLogWatcher.startWatchingEvents(Consumer<CombatLogEvent>)` uses the non-GUI default Documents
  resolver. On Linux it honors XDG Documents configuration; on Windows it reads the user's
  `Personal` known-folder setting and falls back to OneDrive or `USERPROFILE/Documents`; other
  cases use `user.home/Documents`.
- `startWatchingEvents(..., Path)` overloads allow an explicit log directory.
- Directory notifications are registered before the initial file scan. The newest regular file
  matching `combat_YYYY-MM-DD_HH_MM_SS_microseconds.txt` is selected.
- At startup, the selected file begins at its current byte length. If the directory or a matching
  file is absent, the watcher waits and retries; a file created after startup is read from byte
  zero.
- When a newer matching file appears, the watcher first reads complete records already available
  in the prior active file, then switches to the new file and ignores subsequent appends to the old
  one. An incomplete trailing line in the old file is discarded at the switch. If the directory is
  temporarily removed and restored with the same active file, the saved byte cursor is retained.
- `stopWatching()` closes the directory watch and worker. `status()` exposes `TAILING`,
  `WAITING_FOR_DIRECTORY`, `WAITING_FOR_FILE`, `FAILED`, or `STOPPED`.

## Parser and event delivery

- `CombatLogParser.parse(String, LocalDateTime, LocalTime)` returns a typed `CombatLog`, which
  implements `CombatLogEvent`. Its `timestamp()` uses the file date and advances across midnight.
- `startWatchingEvents` delivers typed events; overloads accept a diagnostic consumer or log
  diagnostics by default, and use either the default directory or an explicit path.
- Events and diagnostics are delivered serially by one worker. Callbacks should return promptly;
  no unbounded event queue is maintained.
- A complete supported line produces one event. Incomplete lines wait for LF or CRLF; decoding is
  explicitly Windows-1252. Partial-line memory is capped at 64 KiB.
- The supported record families are `ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`,
  `RemoveEffect`, `ModifyCharges`, `Restore`, `Spend`, `Average durability`, and `Phase Event`. Unknown types throw
  `UnsupportedCombatLogTypeException` from direct parsing; the watcher reports an
  `UNSUPPORTED_RECORD_TYPE` diagnostic and continues. Malformed lines produce a
  `MALFORMED_RECORD` diagnostic and do not stop later records.
- Except on `Phase Event` records, numeric angle-bracket suffixes are `threat`, `v...` suffixes
  are `versionTag`, and other suffix data remains available through `rawSuffix`. Parenthesized
  suffix data may contain nested parentheses.
  `Restore` and `Spend` resource amounts can appear inside their record section or in the
  parenthesized suffix; in either case they populate `ResourceEvent.value`.
- Effect-change records may contain an identifier with no effect name. In that case,
  `EffectChange.effectName` is an empty string and `effectIdentifier` retains the identifier.
- Effect names may include bracketed qualifiers such as `Armor Melt [Any]`; the qualifier is
  preserved as part of the name.
- `Average durability` has no record-family identifier (`recordFamilyId()` is `null`). Its
  parenthesized decimal is available as `AverageDurability.value` and is preserved in `rawSuffix`.
- `Phase Event` records provide the subtype name and identifier in `PhaseEvent`, including
  well-formed subtypes beyond `RaidStarted` and `RaidEnded`. Parenthesized and angle-bracket
  suffixes are preserved in `rawSuffix`, without interpreting them as threat or version.
  The legacy effect exposes the family and subtype names and identifiers.

## Diagnostics and failures

- `ParserDiagnostic` includes a kind, optional path, optional byte offset, and message. Messages
  for malformed and unsupported records include the complete raw line; the default diagnostic
  logger logs that message. Oversized lines are discarded without retaining their full contents.
  Other kinds include unavailable files/directories and I/O errors.
- Temporary directory and file access errors are reported and retried.
- A runtime exception from either callback is logged through Log4j2 and stops the watcher with
  status `FAILED`; use `stopWatching()` before starting that instance again.
- Invalid path arguments and failure to create the JDK `WatchService` are surfaced to the caller.
