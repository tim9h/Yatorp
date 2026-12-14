# Research: SWTOR Combat Log Parser

## Decision 1: Use the live local logs as the format compatibility baseline

**Decision**: Support only the record types observed in the committed fixture and inspected live
logs: `ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`, `RemoveEffect`, `ModifyCharges`,
`Restore`, and `Spend`. Keep the five-bracket SWTOR structure as the parser baseline, add redacted
fixtures for observed live-only families and suffix variations, and do not check raw personal
combat logs into the repository. Throw a typed exception for any unrecognized record type; the
watcher converts it to a diagnostic and proceeds with later records.

**Rationale**:

- At inspection, four local combat-log files contained 631 non-empty records. All 631 matched the
  existing `CombatLog` five-bracket outer pattern.
- The committed `src/test/resources/combatlogs.txt` fixture had 20 records and all 20 matched the
  same pattern. Its event families were `ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`,
  and `RemoveEffect`.
- The local logs also contained `ModifyCharges`, `Restore`, and `Spend`, which the fixture did not
  cover. The active file grew while it was inspected, so counts represent a snapshot.
- The observed `ModifyCharges` payload includes a charge count and identifier, while `Restore` and
  `Spend` include a resource name and numeric value. Add redacted fixture examples for these
  payload shapes; do not retain raw actors or identifiers from the live files.
- Live lines had CRLF endings and reached 339 characters. Two files contained non-ASCII bytes that
  are not valid UTF-8; the current listener explicitly decodes as Windows-1252. The fixture is
  ASCII-only, so it does not verify the live encoding.
- Local logs contain both numeric angle-bracket suffixes and `v...` suffixes. The current model
  stores either value in a field named `version`, so the model needs separate threat/version
  semantics or a preserved raw suffix.
- SWTOR lines contain time-of-day, while the date is in the combat filename. Combine these when
  building event timestamps and handle a time-of-day rollover at midnight.

**Alternatives considered**:

- Treat the committed fixture as authoritative: rejected because it omits three record families
  present in current local logs.
- Accept any syntactically valid event family as a generic event: rejected because unknown types
  must fail explicitly and be added later with a typed model and fixture.
- Copy whole live logs into tests: rejected because they contain user data and are unnecessary for
  parser coverage.
- Trust public format descriptions over current local files: rejected as the only source because
  public material is incomplete and reports differing timestamp/suffix conventions. Public sources
  are supplementary; actual current logs are the compatibility evidence.

## Decision 2: Replace full-file rescanning with incremental reading

**Decision**: Read from a byte offset using a seekable JDK file channel, parse complete lines only,
and keep a bounded carry-over for an incomplete final line. Track one active log at a time.

**Rationale**:

- `CombatlogAlterationListener` currently calls `Files.lines(file).count()` on every change and
  `TextFileUtilsCommons` rereads the tail. This repeatedly scans old content and creates a race
  between counting and reading.
- `CombatLogWatcher` uses a 100 ms Commons IO polling monitor. Its listener can change the active
  file based on whichever file change callback arrives, and the watcher test is disabled because it
  is unreliable in CI.
- JDK `FileChannel` supports positional reads and a mutable position. This directly supports
  incremental reads without loading or recounting the whole file.
- Close the channel after each read cycle so the game can rotate files on Windows without a
  long-lived reader handle.

**Alternatives considered**:

- Keep Commons IO monitoring and tailing: rejected because it scans line counts repeatedly and
  obscures byte-offset and rollover correctness.
- Use only `WatchService` notifications: rejected because the Java 27 API documents that events
  can be delayed, coalesced, implementation-specific, or reported as `OVERFLOW`.
- Pure fixed-interval polling: viable and portable, but less responsive when native notifications
  are available. Use a hybrid instead.

## Decision 3: Treat WatchService events as hints and reconcile state periodically

**Decision**: Register the parent directory with JDK `WatchService`, process create/modify/delete
events, and also reconcile the directory and active-file size on a bounded timeout. A full rescan
is mandatory after `OVERFLOW`.

**Rationale**:

- The Java 27 `WatchService` documentation states that events may be discarded, that `OVERFLOW`
  signals a need to re-examine state, and that event timing and ordering are implementation
  specific.
- It also warns that a modify notification does not guarantee that the writer has finished. The
  reader must continue until a complete line delimiter is found and retain any partial suffix.
- Timed reconciliation covers delayed/missed events and supports the specification's two-second
  file-switch target across platforms.

**Alternatives considered**:

- Use non-standard OS APIs for Windows notifications: rejected because the project constitution
  requires platform independence.
- Wait indefinitely for native events: rejected because an event may be lost or delayed.

## Decision 4: Remove framework and shell dependencies while retaining Log4j2

**Decision**: Replace Guice injection with explicit construction, remove JPowerShell and its
unused `TextFileUtilsPS` implementation, and use JDK NIO for watching and tailing. Remove Commons
IO because the monitor and reverse-tail implementations are its only current uses and will be
replaced. Keep Log4j2 and retain Commons Lang only where existing model parsing still needs it.

**Rationale**:

- Guice is currently used in `CombatLogWatcher`, its listener, the demo, and test-only
  `ParserModule`; direct construction is sufficient for this small library.
- JPowerShell is declared in Maven/module metadata and has a dedicated `TextFileUtilsPS` class, but
  the active test binding uses the Commons implementation.
- Commons IO is only used by the current monitor and reverse-tail helper. The watcher test's random
  delay helper is also only used by that test and can be dropped when tests become deterministic.
- Log4j2 is already the project's logging system and remains required.
- `FileSystemView.getDefaultDirectory()` resolves to the current environment's redirected
  Documents folder (`D:\Documents`); retain platform-aware folder resolution without presenting
  any GUI and keep an explicit path override.

**Alternatives considered**:

- Add another dependency-injection or file-tail library: rejected because it adds runtime
  dependencies without addressing the core correctness requirements.
- Use the operating system's default charset: rejected because actual files demonstrate
  non-UTF-8 Windows-1252 content.

## Decision 5: Validate with redacted live-format fixtures and deterministic filesystem tests

**Decision**: Expand parser fixtures using redacted structural samples, including the live-only
event families and both suffix forms. Replace the disabled randomized watcher test with
deterministic temporary-directory tests. Run CI on Windows and Linux.

**Rationale**:

- Existing unit tests cover actors, abilities, effects, and the outer combat record parser, but
  `CombatLogWatcherTest.testDirectoryWatcher` is disabled due to CI instability and uses random
  delays.
- Current live logs prove the outer format is still recognized but show the fixture is not
  complete.
- The repository's Maven workflow currently runs only on Ubuntu; adding Windows validates the
  platform-specific file rotation behavior without making parser code Windows-specific.

**Alternatives considered**:

- Make tests depend on the user's actual Documents folder: rejected because tests would be
  nondeterministic and expose private data.
- Keep timing tests based on random sleeps: rejected because they are flaky and difficult to
  reproduce.

## Sources

- JDK 27 `WatchService` API: <https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/nio/file/WatchService.html>
- JDK 27 `BasicFileAttributes` API (including optional `fileKey()`): <https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/nio/file/attribute/BasicFileAttributes.html>
- JDK 27 `FileChannel` API: <https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/nio/channels/FileChannel.html>
- Secondary SWTOR parser format reference, used only for corroboration: <https://github.com/pjmagee/swtor-logparser/blob/main/SwtorLogParser/Model/CombatLogLine.cs>
- Repository sources inspected: `CombatLogWatcher.java`, `CombatlogAlterationListener.java`,
  `TextFileUtilsCommons.java`, `TextFileUtilsPS.java`, `CombatLog.java`, and
  `src/test/resources/combatlogs.txt`.
