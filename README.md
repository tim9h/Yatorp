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

Create a watcher and provide event and diagnostic consumers. Pass a log directory explicitly, or
use the platform's default SWTOR CombatLogs directory with the two-argument overload:

```java
import dev.tim9h.swtor.parser.CombatLogWatcher;
import java.nio.file.Path;

var watcher = new CombatLogWatcher();
var logDirectory = Path.of("path", "to", "CombatLogs");

watcher.startWatchingEvents(
        event -> System.out.println(event.timestamp() + " " + event.recordFamily()),
        diagnostic -> System.err.println(diagnostic.message()),
        logDirectory);

Runtime.getRuntime().addShutdownHook(new Thread(watcher::stopWatching));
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
- The default directory follows platform Documents conventions (including XDG Documents on Linux
  and the Windows Personal known-folder location). Supply an explicit path if your logs are stored
  elsewhere.
- Lines are decoded as Windows-1252; partial-line buffering is limited to 64 KiB.

The parser currently supports these record families:
`ApplyEffect`, `AreaEntered`, `DisciplineChanged`, `Event`, `RemoveEffect`, `ModifyCharges`,
`Restore`, and `Spend`. Direct parsing of an unknown record type throws
`UnsupportedCombatLogTypeException`. The watcher reports unsupported or malformed records through
the diagnostic consumer and continues with subsequent lines.

See the [public API contract](specs/001-swtor-combat-log-parser/contracts/public-api.md) and
[validation guide](specs/001-swtor-combat-log-parser/quickstart.md) for lifecycle details,
diagnostics, and test coverage.
