# Public API Contract: Combat Log Watcher

## Purpose

The library monitors one SWTOR combat log and provides parsed event objects and structured
diagnostics to a caller. It does not create a GUI or retain a session history.

## Configuration

- A caller may provide a log directory explicitly.
- Without an explicit path, the watcher resolves the current user's default Documents location and
  appends `Star Wars - The Old Republic/CombatLogs`.
- The path resolver does not display a file chooser or any other UI.
- Only regular files matching `combat_YYYY-MM-DD_HH_MM_SS_microseconds.txt` are considered.

## Lifecycle

1. Starting the watcher registers directory notifications before scanning for files.
2. If matching files exist, it selects the greatest embedded filename timestamp and begins at the
   current end of that file. Existing records are not replayed.
3. If the directory is absent or temporarily inaccessible, the watcher reports the condition and
   retries discovery. If the directory exists but no matching file does, it waits for one. The
   first matching file created after startup is read from byte zero.
4. When a newer matching file appears, the watcher switches to it and ignores the prior active
   file from then on.
5. Stop closes the directory watch and worker cleanly. Repeated stop calls are harmless; starting
   an already running instance is rejected explicitly, not silently duplicated.

## Event Delivery

- A complete supported line produces exactly one typed `CombatLog` event.
- Events are delivered in source order through a single serialized consumer callback. No
  unbounded callback queue is permitted; consumers should return promptly.
- Incomplete final lines are withheld until their newline arrives. LF and CRLF are accepted.
- Common fields include timestamp, source, target, ability, record family, and event-specific
  payload. The date comes from the filename; a time-of-day rollover advances the date.
- Numeric suffixes are interpreted as threat; `v...` suffixes are version metadata. Unrecognized
  suffix data remains available without being mislabeled.
- Keep the existing watcher consumer entry point and explicit-path overload where compatible with
  the typed event contract. Any unavoidable source-incompatible constructor change must be called
  out in release notes.

## Diagnostics and Failures

- Unsupported and malformed records produce a structured diagnostic and do not stop later records.
- Temporary file/directory access failures produce diagnostics and are retried where possible.
- Invalid path configuration is surfaced to the caller. A valid but temporarily absent or
  inaccessible directory produces a diagnostic and is retried rather than being treated as an
  active watch.
- Event/diagnostic callback failures are logged through Log4j2 and transition the watcher to an
  explicit failed/stopped state; they are not silently swallowed.
- Operational logs must not include complete raw combat lines by default.

## Concurrency and Resources

- One watcher instance has one ordered delivery worker.
- File reads are incremental from a saved byte offset and use explicit Windows-1252 decoding.
- Partial-line memory is capped at 64 KiB. Oversized lines produce a diagnostic and are skipped to
  the next delimiter.
- Directory notifications are advisory; periodic reconciliation and `OVERFLOW` rescans ensure
  missed events do not permanently stall parsing.
