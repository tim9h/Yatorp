package dev.tim9h.swtor.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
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

class CombatLogWatcherTest {

	private static final Charset CHARSET = Charset.forName("windows-1252");
	private static final String LOG_NAME = "combat_2026-12-14_21_00_00_000001.txt";

	@TempDir
	Path directory;

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	private final List<CombatLogEvent> received = new CopyOnWriteArrayList<>();

	@AfterEach
	void stopWatcher() {
		watcher.stopWatching();
	}

	@Test
	void skipsStartupContentsAndDeliversBatchedAppendsInOrder() throws Exception {
		var records = fixtureRecords();
		var logFile = directory.resolve(LOG_NAME);
		Files.writeString(logFile, records.getFirst() + "\r\n", CHARSET);

		watcher.startWatchingEvents(received::add, directory);
		var appendedRecords = records.subList(1, 4);
		append(logFile, appendedRecords);

		awaitCount(appendedRecords.size());

		assertEquals(timestamps(appendedRecords),
				received.stream().map(event -> event.timestamp().toLocalTime()).toList());
	}

	@Test
	void buffersIncompleteTrailingRecordUntilItsLineEndingArrives() throws Exception {
		var rec = fixtureRecords().getFirst();
		var logFile = directory.resolve(LOG_NAME);
		Files.createFile(logFile);
		watcher.startWatchingEvents(received::add, directory);

		var splitAt = rec.length() / 2;
		Files.writeString(logFile, rec.substring(0, splitAt), CHARSET, StandardOpenOption.APPEND);
		org.awaitility.Awaitility.await().pollDelay(Duration.ofMillis(200)).atMost(Duration.ofMillis(400))
				.untilAsserted(() -> assertTrue(received.isEmpty()));

		Files.writeString(logFile, rec.substring(splitAt) + "\r\n", CHARSET, StandardOpenOption.APPEND);
		awaitCount(1);

		assertEquals(List.of(new CombatLog(rec).getTimestamp()),
				received.stream().map(event -> event.timestamp().toLocalTime()).toList());
	}

	@Test
	void ignoresStartupPartialRecordThroughItsFirstLineEnding() throws Exception {
		var records = fixtureRecords();
		var logFile = directory.resolve(LOG_NAME);
		var partialLength = records.getFirst().length() / 2;
		Files.writeString(logFile, records.getFirst().substring(0, partialLength), CHARSET);
		watcher.startWatchingEvents(received::add, directory);

		Files.writeString(logFile, records.getFirst().substring(partialLength) + "\r\n" + records.get(1) + "\r\n",
				CHARSET, StandardOpenOption.APPEND);
		awaitCount(1);

		assertEquals(List.of(new CombatLog(records.get(1)).getTimestamp()),
				received.stream().map(event -> event.timestamp().toLocalTime()).toList());
	}

	@Test
	void deliversOneThousandRecordsWithinFiveSeconds() throws Exception {
		var rec = fixtureRecords().getFirst();
		var logFile = directory.resolve(LOG_NAME);
		Files.createFile(logFile);
		watcher.startWatchingEvents(received::add, directory);

		var batch = String.join("\r\n", java.util.Collections.nCopies(1_000, rec)) + "\r\n";
		Files.writeString(logFile, batch, CHARSET, StandardOpenOption.APPEND);
		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5))
				.untilAsserted(() -> assertEquals(1_000, received.size()));
	}

	private void append(Path logFile, List<String> records) throws IOException {
		Files.writeString(logFile, String.join("\r\n", records) + "\r\n", CHARSET, StandardOpenOption.APPEND);
	}

	private void awaitCount(int expected) {
		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5))
				.untilAsserted(() -> assertEquals(expected, received.size()));
	}

	private List<String> fixtureRecords() throws IOException {
		try (var reader = new BufferedReader(
				new InputStreamReader(getClass().getResourceAsStream("/combatlogs.txt"), CHARSET))) {
			return reader.lines().toList();
		}
	}

	private List<java.time.LocalTime> timestamps(List<String> records) {
		return records.stream().map(rec -> new CombatLog(rec).getTimestamp()).toList();
	}
}
