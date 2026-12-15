# Quickstart: SWTOR Combat Log Parser Validation

## Prerequisites

- JDK 27.
- Maven available on `PATH`.
- The repository's configured Maven settings, if required for dependency resolution.

## Run the project validation

From the repository root:

```text
mvn -B -s .mvn/settings.xml verify
```

CI is configured to run the same verification on Windows and Linux. The build has no Guice, JPowerShell, or
Commons IO dependency.

Local validation: a clean Windows JDK 27 `mvn clean -B -s .mvn/settings.xml verify` completed
successfully (36 tests, zero failures, with the opt-in soak skipped). WSL2 Debian ran all 35
acceptance tests successfully on JDK 25 with compiler source/target overridden to 25; JDK 27 is
not installed in the WSL image, so the Linux JDK 27 matrix job remains the authoritative check
for that exact toolchain.

## Validate parser and watcher behavior

The automated tests use sanitized fixtures and temporary directories to cover:

1. Startup offsets, ordered batched appends, a split line, and 1,000 records within 5 seconds.
2. Newest-file selection, no-file startup, draining complete old-file records before rotation, and
   ignoring later old-file appends.
3. All eight supported record families, actor aliasing, typed payload values (including resource
   amounts outside the record section), nested suffix handling, midnight rollover, malformed
   records, and unknown-type exceptions.
4. Watcher diagnostics for unsupported/malformed input and continued processing of later records.
5. Explicit paths, absent-directory recovery, directory removal/restoration, and cursor retention.

## Optional one-hour memory soak

The long-running test is opt-in and excluded from normal verification:

```text
mvn -B -s .mvn/settings.xml -Pmemory-soak verify
```

The soak reports peak used heap, processed-record throughput, and file-rotation latency. To run a
short local smoke instead of the default one-hour duration:

```text
mvn -B -s .mvn/settings.xml -Pmemory-soak -Dswtor.soak.duration=PT2M verify
```

Observed Windows smoke result (Java 27, `PT2M`): 13,300 records, 110 records/s, peak used heap
35,024,344 bytes, and 102 ms rotation latency. This is a short smoke result, not a substitute for
the default one-hour soak.

Observed Windows one-hour result (Java 27): 397,600 records, 110 records/s, peak used heap
35,631,832 bytes, and 102 ms rotation latency. The run passed the 64 MiB retained-heap-growth
assertion and the rotation-latency limit.

Record measured outcomes against `SC-002` (1,000 records within 5 seconds), `SC-003` (new-file
records within 2 seconds), and `SC-004` (post-GC retained heap may not grow more than 64 MiB from
the first one-minute sample as processed history increases).

## Verify the default log location

The non-GUI `CombatLogDirectoryResolver` uses the platform's user Documents location where
available: Linux XDG Documents configuration, the Windows `Personal` known-folder setting (with
OneDrive/`USERPROFILE` fallbacks), or `user.home/Documents` as the conventional fallback. If SWTOR
logs are stored elsewhere, pass that directory to `startWatching(..., Path)` or
`startWatchingEvents(..., Path)`. A missing directory is reported and retried rather than created
by the library.

## Check the live SWTOR format safely

The live log directory was inspected read-only and compared structurally with
`src/test/resources/combatlogs.txt`. To repeat this check during implementation:

- Inspect the newest matching file's five bracket sections, line ending, suffix shape, and record
  families against the sanitized fixtures.
- Do not add raw files from the user's Documents folder to the repository. Redact character names
  and identifiers from any fixture derived from a live log.
- Add a new supported type only with a typed model and acceptance fixture. Until then, direct
  parsing must throw `UnsupportedCombatLogTypeException`.

## Expected outcomes

- Existing startup contents are skipped; complete appended records arrive once and in source order.
- New files start at byte zero after complete available records from the previous file are read;
  later appends to the previous file are ignored.
- Memory use is proportional to the active read and partial-line buffers, not total log history.
- The same sanitized fixture produces equivalent parsed values on Windows and Linux.
