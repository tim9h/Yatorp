package dev.tim9h.swtor.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.tim9h.swtor.parser.bean.CombatLogEvent;
import dev.tim9h.swtor.parser.bean.ParserDiagnostic;

class CombatEventDeliveryTest {

	private static final Charset CHARSET = Charset.forName("windows-1252");
	private static final String LOG_NAME = "combat_2026-12-14_21_00_00_000001.txt";

	@TempDir
	Path directory;

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	private final List<CombatLogEvent> received = new CopyOnWriteArrayList<>();

	private final List<ParserDiagnostic> diagnostics = new CopyOnWriteArrayList<>();

	@AfterEach
	void stopWatcher() {
		watcher.stopWatching();
	}

	@Test
	void reportsUnsupportedAndMalformedRecordsThenContinues() throws Exception {
		var validRecord = fixtureRecords().get(2);
		var unknownRecord = validRecord.replace("ApplyEffect {", "FutureRecord {");
		var logFile = createEmptyLog();
		watcher.startWatchingEvents(received::add, diagnostics::add, directory);
		var batch = String.join("\r\n", validRecord, unknownRecord, "not a combat record", validRecord) + "\r\n";

		Files.writeString(logFile, batch, CHARSET, StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			assertEquals(2, received.size());
			assertEquals(2, diagnostics.size());
		});
		assertEquals(List.of(ParserDiagnostic.Kind.UNSUPPORTED_RECORD_TYPE, ParserDiagnostic.Kind.MALFORMED_RECORD),
				diagnostics.stream().map(ParserDiagnostic::kind).toList());
		assertEquals(logFile, diagnostics.getFirst().path());
	}

	@Test
	void logsConsumerFailuresAndMarksWatcherFailed() throws Exception {
		var logFile = createEmptyLog();
		var shouldFailOnce = new AtomicBoolean(true);
		watcher.startWatchingEvents(event -> {
			if (shouldFailOnce.getAndSet(false)) {
				throw new IllegalStateException("test consumer failure");
			}
			received.add(event);
		}, diagnostics::add, directory);

		var record = fixtureRecords().get(2);
		Files.writeString(logFile, String.join("\r\n", record, record) + "\r\n", CHARSET,
				StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5))
				.untilAsserted(() -> assertEquals(TailCursor.Status.FAILED, watcher.status()));
		assertEquals(List.of(), received);
		assertEquals(List.of(), diagnostics);
	}

	private Path createEmptyLog() throws Exception {
		var logFile = directory.resolve(LOG_NAME);
		Files.createFile(logFile);
		return logFile;
	}

	private List<String> fixtureRecords() throws Exception {
		try (var reader = new BufferedReader(
				new InputStreamReader(getClass().getResourceAsStream("/combatlogs.txt"), CHARSET))) {
			return reader.lines().toList();
		}
	}
}
