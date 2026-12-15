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

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.tim9h.swtor.parser.bean.CombatLogEvent;
import dev.tim9h.swtor.parser.bean.ParserDiagnostic;
import dev.tim9h.swtor.parser.utils.CombatLogDirectoryResolver;

class CombatLogPlatformTest {

	private static final Charset CHARSET = Charset.forName("windows-1252");
	private static final String LOG_NAME = "combat_2026-12-14_21_00_00_000001.txt";

	@TempDir
	Path directory;

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	private final List<CombatLogEvent> events = new CopyOnWriteArrayList<>();

	private final List<ParserDiagnostic> diagnostics = new CopyOnWriteArrayList<>();

	@AfterEach
	void stopWatcher() {
		watcher.stopWatching();
	}

	@Test
	void resolvesDefaultDocumentsLogPathWithoutGuiServices() {
		var path = new CombatLogDirectoryResolver().defaultCombatLogsDirectory();

		assertTrue(path.isAbsolute());
		assertEquals("CombatLogs", path.getFileName().toString());
		assertEquals("Star Wars - The Old Republic", path.getParent().getFileName().toString());
	}

	@Test
	void demoKeepsRunningUntilInterrupted() throws Exception {
		var demo = new SWToRParserDemo();
		var thread = Thread.ofPlatform().start(() -> {
			try {
				demo.parse(directory);
			} catch (InterruptedException _) {
				Thread.currentThread().interrupt();
			}
		});
		try {
			Awaitility.await().atMost(Duration.ofSeconds(5))
					.until(() -> thread.getState() == Thread.State.TIMED_WAITING);
			assertTrue(thread.isAlive());
		} finally {
			thread.interrupt();
			thread.join(Duration.ofSeconds(5));
		}
		assertTrue(!thread.isAlive());
	}

	@Test
	void waitsForMissingDirectoryAndBeginsReadingWhenItAppears() throws Exception {
		var logDirectory = directory.resolve("not-yet-created");
		watcher.startWatchingEvents(events::add, diagnostics::add, logDirectory);

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			assertEquals(TailCursor.Status.WAITING_FOR_DIRECTORY, watcher.status());
			assertTrue(diagnostics.stream()
					.anyMatch(diagnostic -> diagnostic.kind() == ParserDiagnostic.Kind.FILE_UNAVAILABLE));
		});

		Files.createDirectories(logDirectory);
		var logFile = logDirectory.resolve(LOG_NAME);
		Files.createFile(logFile);
		append(logFile, fixtureRecords().get(2));

		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(1, events.size()));
		assertEquals(TailCursor.Status.TAILING, watcher.status());
	}

	@Test
	void resumesSameFileAfterDirectoryRemovalWithoutReplayingRecords() throws Exception {
		var logDirectory = Files.createDirectory(directory.resolve("logs"));
		var logFile = logDirectory.resolve(LOG_NAME);
		Files.createFile(logFile);
		watcher.startWatchingEvents(events::add, diagnostics::add, logDirectory);
		var rec = fixtureRecords().get(2);
		append(logFile, rec);
		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(1, events.size()));

		var movedDirectory = directory.resolve("logs-away");
		Files.move(logDirectory, movedDirectory);
		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			assertEquals(TailCursor.Status.WAITING_FOR_DIRECTORY, watcher.status());
			assertTrue(diagnostics.stream()
					.anyMatch(diagnostic -> diagnostic.kind() == ParserDiagnostic.Kind.FILE_UNAVAILABLE));
		});

		Files.move(movedDirectory, logDirectory);
		append(logFile, rec);
		Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertEquals(2, events.size()));
		assertEquals(TailCursor.Status.TAILING, watcher.status());
	}

	private void append(Path path, String rec) throws Exception {
		Files.writeString(path, rec + "\r\n", CHARSET, StandardOpenOption.APPEND);
	}

	private List<String> fixtureRecords() throws Exception {
		try (var reader = new BufferedReader(
				new InputStreamReader(getClass().getResourceAsStream("/combatlogs.txt"), CHARSET))) {
			return reader.lines().toList();
		}
	}
}
