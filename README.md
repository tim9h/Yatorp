# YATORP

Yet Another ToR Parser is a cross-platform Java library for monitoring SWTOR combat logs and
delivering parsed combat events to your application. It has no GUI or command-line interface.

## Requirements

- JDK 27
- Maven

## Build and test

Run the verification suite from the repository root:

```shell
mvn -B -s .mvn/settings.xml verify
```

The tests use sanitized log fixtures and temporary directories. An optional one-hour memory soak
is available with `mvn -B -s .mvn/settings.xml -Pmemory-soak verify`.

## Usage

Create a watcher and provide event and diagnostic consumers. The overload without a path resolves
the default SWTOR `Documents/Star Wars - The Old Republic/CombatLogs` directory automatically:

```java
import dev.tim9h.swtor.parser.CombatLogWatcher;

var watcher = new CombatLogWatcher();
watcher.startWatchingEvents(
        event -> System.out.println(event.timestamp() + " " + event.recordFamily()),
        diagnostic -> System.err.println(diagnostic.message()));

Runtime.getRuntime().addShutdownHook(new Thread(watcher::stopWatching));
```

Omit the diagnostic consumer to log diagnostics by default; this also works with an explicit
directory: `watcher.startWatchingEvents(eventConsumer, logDirectory)`.

The watcher runs on a virtual thread, so the application must keep a non-daemon thread alive for
as long as it wants to monitor logs. The test-source `SWToRParserDemo` does this until interrupted;
run it from your IDE and press Ctrl+C or stop the run configuration to end it.

On Windows, the default follows the user's Documents known-folder location, including redirected
Documents folders. On Linux, it follows XDG Documents configuration. To override the default—for
example, to monitor a SWTOR installation inside a Wine prefix—pass its log directory explicitly:

```java
import dev.tim9h.swtor.parser.CombatLogWatcher;
import java.nio.file.Path;

var watcher = new CombatLogWatcher();
var wineLogDirectory = Path.of("/path/to/wine-prefix/drive_c/users/player/Documents",
        "Star Wars - The Old Republic", "CombatLogs");
watcher.startWatchingEvents(
        event -> System.out.println(event.timestamp() + " " + event.recordFamily()),
        diagnostic -> System.err.println(diagnostic.message()),
        wineLogDirectory);
```

Callbacks run serially on the watcher worker, so keep them brief and avoid blocking operations.
Call `stopWatching()` when monitoring should end. The watcher exposes its lifecycle through
`status()`.

## What it reads

- At startup, it selects the newest file matching
  `combat_YYYY-MM-DD_HH_MM_SS_microseconds.txt` and skips existing contents.
- It reads complete records appended after startup, in order. A record split across writes is
  delivered only after its line ending arrives.
- When a newer combat log appears, complete records already written to the previous file are
  consumed before switching. Later appends to that old file are ignored. Files created after
  monitoring starts are read from the beginning.
- The default directory follows platform Documents conventions. Supply an explicit path if your
  logs are stored elsewhere, such as inside a Wine prefix on Linux.
- Lines are decoded as Windows-1252; partial-line buffering is limited to 64 KiB.

The parser currently supports these record families:
`ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`, `RemoveEffect`, `ModifyCharges`,
`Restore`, `Spend`, `Average durability`, and `Phase Event`. Phase-event names and identifiers
are available in `PhaseEvent`; their suffix metadata remains in `rawSuffix`. Direct parsing of an
unknown record type throws
`UnsupportedCombatLogTypeException`. The watcher reports unsupported or malformed records through
the diagnostic consumer and continues with subsequent lines. These diagnostic messages include the
complete original line, which may contain player data; the default diagnostic logger logs it.
Oversized lines are discarded without retaining their full contents.

See the [public API contract](specs/001-swtor-combat-log-parser/contracts/public-api.md) and
[validation guide](specs/001-swtor-combat-log-parser/quickstart.md) for lifecycle details,
diagnostics, and test coverage.
