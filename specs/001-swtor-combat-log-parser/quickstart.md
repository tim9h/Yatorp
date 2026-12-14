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

Expected result: compilation and automated tests pass on the configured JDK. CI must run this
validation on Windows and Linux.

## Validate parser behavior

The test suite should exercise these scenarios using temporary directories and redacted fixtures:

1. Start against an existing file and confirm pre-start records are skipped.
2. Append one record, several records in a burst, and a record split across writes; confirm
   exactly-once ordered delivery after each line completes.
3. Create a newer timestamped file, append records to it, then append to the old file; confirm
   only new-file records are delivered after rollover.
4. Feed each observed event family, including `ModifyCharges`, `Restore`, and `Spend`, plus both
   numeric and `v...` trailing suffix forms.
5. Feed malformed, unknown, non-ASCII Windows-1252, and oversized lines; confirm diagnostics and
   continued processing.
6. Run the same fixtures on Windows and Linux and compare event types, values, and ordering.

## Check the live SWTOR format safely

The user's current files were checked read-only and compared structurally with
`src/test/resources/combatlogs.txt`. To repeat this check during implementation:

- Inspect the current newest matching file and verify its five bracket sections, line ending,
  suffix shape, and record-family coverage against redacted test fixtures.
- Do not add raw files from the user's Documents folder to the repository. Replace character names
  and identifiers in any fixture derived from a live log.
- Confirm each currently observed event family has a representative test case; the existing demo
  fixture alone does not cover `ModifyCharges`, `Restore`, or `Spend`.

## Expected outcomes

- Records already in the active file at startup are not replayed.
- New complete records arrive once and in order, even during bursts and file rotation.
- Memory use is bounded by the current read and partial-line buffers, not by total log history.
- The same redacted fixture yields equivalent parsed events on Windows and Linux.
