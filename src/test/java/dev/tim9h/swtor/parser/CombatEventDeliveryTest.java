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
import java.util.concurrent.atomic.AtomicBoolean;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.tim9h.swtor.parser.bean.CombatLogEvent;
import dev.tim9h.swtor.parser.bean.ParserDiagnostic;
import dev.tim9h.swtor.parser.bean.PhaseEvent;
import dev.tim9h.swtor.parser.bean.RecordFamily;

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
		assertTrue(diagnostics.getFirst().message().endsWith(" | line: " + unknownRecord));
		assertTrue(diagnostics.get(1).message().endsWith(" | line: not a combat record"));
	}

	@Test
	void deliversResourceAmountsAndNestedDamageSuffixes() throws Exception {
		var logFile = createEmptyLog();
		watcher.startWatchingEvents(received::add, diagnostics::add, directory);
		var resource = "[19:18:22.004] [] [] [] [Restore {111}: Force {222}] (2.0)";
		var damage = "[19:18:25.761] [] [] [] [ApplyEffect {111}: Damage {222}] "
				+ "(100 energy {333} (50 absorbed {444})) <100.0>";
		Files.writeString(logFile, String.join("\r\n", resource, damage) + "\r\n", CHARSET,
				StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(2, received.size()));
		assertEquals(List.of(RecordFamily.RESTORE, RecordFamily.APPLY_EFFECT),
				received.stream().map(CombatLogEvent::recordFamily).toList());
		assertEquals(List.of(), diagnostics);
	}

	@Test
	void deliversAverageDurabilityWithoutDiagnostic() throws Exception {
		var logFile = createEmptyLog();
		watcher.startWatchingEvents(received::add, diagnostics::add, directory);
		Files.writeString(logFile, "[19:54:05.341] [] [] [] [Average durability] (0.997777700424)\r\n",
				CHARSET, StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(1, received.size()));
		assertEquals(RecordFamily.AVERAGE_DURABILITY, received.getFirst().recordFamily());
		assertEquals(List.of(), diagnostics);
	}

	@Test
	void deliversBracketedEffectNamesWithoutDiagnostic() throws Exception {
		var logFile = createEmptyLog();
		watcher.startWatchingEvents(received::add, diagnostics::add, directory);
		var apply = "[21:56:07.627] [] [] [] [ApplyEffect {111}: Armor Melt [Any] {222}] (1 charges {333})";
		var remove = "[21:56:12.138] [] [] [] [RemoveEffect {111}: Armor Melt [Any] {222}]";
		Files.writeString(logFile, apply + "\r\n" + remove + "\r\n", CHARSET, StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(2, received.size()));
		assertEquals(List.of(RecordFamily.APPLY_EFFECT, RecordFamily.REMOVE_EFFECT),
				received.stream().map(CombatLogEvent::recordFamily).toList());
		assertEquals(List.of(), diagnostics);
	}

	@Test
	void deliversPhaseEventsAndContinuesAfterMalformedPhaseRecord() throws Exception {
		var logFile = createEmptyLog();
		watcher.startWatchingEvents(received::add, diagnostics::add, directory);
		var records = fixtureRecords();
		var start = records.get(records.size() - 2);
		var end = records.getLast();
		var malformed = start.replace("RaidStarted {836045448953671}", "RaidStarted");
		Files.writeString(logFile, String.join("\r\n", start, malformed, end) + "\r\n", CHARSET,
				StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			assertEquals(2, received.size());
			assertEquals(1, diagnostics.size());
		});
		assertEquals(List.of(RecordFamily.PHASE_EVENT, RecordFamily.PHASE_EVENT),
				received.stream().map(CombatLogEvent::recordFamily).toList());
		assertEquals(List.of("RaidStarted", "RaidEnded"),
				received.stream().map(event -> ((PhaseEvent) event.payload()).eventName()).toList());
		assertEquals(ParserDiagnostic.Kind.MALFORMED_RECORD, diagnostics.getFirst().kind());
		assertTrue(diagnostics.getFirst().message().endsWith(" | line: " + malformed));
	}

	@Test
	void continuesAfterMalformedRecordWithDefaultDiagnostics() throws Exception {
		var logFile = createEmptyLog();
		watcher.startWatchingEvents(received::add, directory);
		Files.writeString(logFile, "not a combat record\r\n" + fixtureRecords().get(2) + "\r\n",
				CHARSET, StandardOpenOption.APPEND);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(1, received.size()));
		assertEquals(RecordFamily.APPLY_EFFECT, received.getFirst().recordFamily());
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

		var rec = fixtureRecords().get(2);
		Files.writeString(logFile, String.join("\r\n", rec, rec) + "\r\n", CHARSET, StandardOpenOption.APPEND);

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
