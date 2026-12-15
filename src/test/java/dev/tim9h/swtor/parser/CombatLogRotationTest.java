package dev.tim9h.swtor.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.tim9h.swtor.parser.bean.CombatLog;
import dev.tim9h.swtor.parser.bean.CombatLogEvent;

class CombatLogRotationTest {

	private static final Charset CHARSET = Charset.forName("windows-1252");

	private static final String OLD_NAME = "combat_2026-12-14_20_59_00_000000.txt";

	private static final String NEW_NAME = "combat_2026-12-14_21_00_00_000001.txt";

	@TempDir
	Path directory;

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	private final List<CombatLogEvent> received = new CopyOnWriteArrayList<>();

	@AfterEach
	void stopWatcher() {
		watcher.stopWatching();
	}

	@Test
	void selectsNewestExistingLogAndIgnoresOlderAppends() throws Exception {
		var records = fixtureRecords();
		var oldFile = directory.resolve(OLD_NAME);
		var newFile = directory.resolve(NEW_NAME);
		writeRecord(oldFile, records.getFirst());
		writeRecord(newFile, records.get(1));

		watcher.startWatchingEvents(received::add, directory);
		appendRecord(oldFile, records.get(2));
		appendRecord(newFile, records.get(3));
		awaitCount(1);

		assertEquals(List.of(new CombatLog(records.get(3)).getTimestamp()),
				received.stream().map(event -> event.timestamp().toLocalTime()).toList());
	}

	@Test
	void waitsForFirstMatchingLogAndReadsItFromBeginning() throws Exception {
		watcher.startWatchingEvents(received::add, directory);
		var rec = fixtureRecords().getFirst();
		writeRecord(directory.resolve(NEW_NAME), rec);

		awaitCount(1);

		assertEquals(List.of(new CombatLog(rec).getTimestamp()),
				received.stream().map(event -> event.timestamp().toLocalTime()).toList());
	}

	@Test
	void switchesToNewerFileAndIgnoresThePreviousFile() throws Exception {
		var records = fixtureRecords();
		var oldFile = directory.resolve(OLD_NAME);
		var newFile = directory.resolve(NEW_NAME);
		writeRecord(oldFile, records.getFirst());
		watcher.startWatchingEvents(received::add, directory);

		var rotationStarted = System.nanoTime();
		writeRecord(newFile, records.get(1));
		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(2))
				.untilAsserted(() -> assertEquals(1, received.size()));
		assertTrue(Duration.ofNanos(System.nanoTime() - rotationStarted).compareTo(Duration.ofSeconds(2)) < 0);
		appendRecord(oldFile, records.get(2));
		appendRecord(newFile, records.get(3));
		org.awaitility.Awaitility.await().during(Duration.ofMillis(300)).atMost(Duration.ofSeconds(2))
				.untilAsserted(() -> assertEquals(
						List.of(new CombatLog(records.get(1)).getTimestamp(),
								new CombatLog(records.get(3)).getTimestamp()),
						received.stream().map(event -> event.timestamp().toLocalTime()).toList()));
	}

	@Test
	void drainsUnreadOldFileRecordsBeforeSwitchingToNewerFile() throws Exception {
		var records = fixtureRecords();
		var oldFile = directory.resolve(OLD_NAME);
		var newFile = directory.resolve(NEW_NAME);
		writeRecord(oldFile, records.getFirst());
		watcher.startWatchingEvents(received::add, directory);

		var oldRecords = java.util.Collections.nCopies(1_000, records.get(2));
		Files.writeString(oldFile, String.join("\r\n", oldRecords) + "\r\n", CHARSET, StandardOpenOption.APPEND);
		writeRecord(newFile, records.get(3));

		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5))
				.untilAsserted(() -> assertEquals(1_001, received.size()));
		assertTrue(received.subList(0, 1_000).stream()
				.allMatch(log -> log.timestamp().toLocalTime().equals(new CombatLog(records.get(2)).getTimestamp())));
		assertEquals(new CombatLog(records.get(3)).getTimestamp(), received.getLast().timestamp().toLocalTime());
	}

	private void writeRecord(Path path, String rec) throws Exception {
		Files.writeString(path, rec + "\r\n", CHARSET);
	}

	private void appendRecord(Path path, String rec) throws Exception {
		Files.writeString(path, rec + "\r\n", CHARSET, StandardOpenOption.APPEND);
	}

	private void awaitCount(int expected) {
		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5))
				.untilAsserted(() -> assertEquals(expected, received.size()));
	}

	private List<String> fixtureRecords() throws Exception {
		try (var reader = new BufferedReader(
				new InputStreamReader(getClass().getResourceAsStream("/combatlogs.txt"), CHARSET))) {
			return reader.lines().toList();
		}
	}
}
