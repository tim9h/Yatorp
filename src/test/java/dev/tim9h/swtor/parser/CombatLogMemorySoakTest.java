package dev.tim9h.swtor.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import dev.tim9h.swtor.parser.bean.ParserDiagnostic;

class CombatLogMemorySoakTest {

	private static final Logger LOGGER = LogManager.getLogger(CombatLogMemorySoakTest.class);

	private static final Charset CHARSET = Charset.forName("windows-1252");

	private static final int RECORDS_PER_BATCH = 100;

	private static final long MEMORY_GROWTH_LIMIT_BYTES = 64L * 1024 * 1024;

	private static final Duration SOAK_DURATION = Duration
			.parse(System.getProperty("swtor.soak.duration", "PT1H"));

	@TempDir
	Path directory;

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	private final AtomicLong delivered = new AtomicLong();

	@AfterEach
	void stopWatcher() {
		watcher.stopWatching();
	}

	@Test
	@EnabledIfSystemProperty(named = "swtor.soak", matches = "true")
	void keepsRetainedMemoryBoundedDuringOneHourOfAppendsAndRotation() throws Exception {
		var activeLog = directory.resolve("combat_2026-12-14_21_00_00_000001.txt");
		var record = "[23:02:25.479] [@Playername#689144335813939|(895.13,4.72,192.82,109.65)|(1/121770)] [=] [Advanced Kyrprax Versatile Stim {4256329770205184}] [ApplyEffect {836045448945477}: Advanced Kyrprax Versatile Stim {4256329770205184}]";
		var unexpectedDiagnostic = new AtomicReference<ParserDiagnostic>();
		Files.createFile(activeLog);
		watcher.startWatchingEvents(event -> delivered.incrementAndGet(), unexpectedDiagnostic::set, directory);

		var runtime = Runtime.getRuntime();
		long baselineRetained = -1;
		long maximumRetained = 0;
		long peakUsed = 0;
		long expectedDelivered = 0;
		long soakStart = System.nanoTime();
		long deadline = System.nanoTime() + SOAK_DURATION.toNanos();
		long nextMemorySample = System.nanoTime() + Duration.ofMinutes(1).toNanos();
		var batch = (String.join("\r\n", java.util.Collections.nCopies(RECORDS_PER_BATCH, record)) + "\r\n");

		while (System.nanoTime() < deadline) {
			Files.writeString(activeLog, batch, CHARSET, StandardOpenOption.APPEND);
			expectedDelivered += RECORDS_PER_BATCH;
			var expected = expectedDelivered;
			Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> delivered.get() >= expected);
			peakUsed = Math.max(peakUsed, runtime.totalMemory() - runtime.freeMemory());

			if (System.nanoTime() >= nextMemorySample) {
				System.gc();
				Thread.sleep(200);
				var retained = runtime.totalMemory() - runtime.freeMemory();
				if (baselineRetained < 0) {
					baselineRetained = retained;
				}
				maximumRetained = Math.max(maximumRetained, retained);
				assertTrue(retained <= baselineRetained + MEMORY_GROWTH_LIMIT_BYTES,
						() -> "Retained heap grew beyond the 64 MiB allowance: " + retained + " bytes");
				nextMemorySample = System.nanoTime() + Duration.ofMinutes(1).toNanos();
			}
			Thread.sleep(800);
		}
		var soakElapsed = Duration.ofNanos(System.nanoTime() - soakStart);

		var rotationLog = directory.resolve("combat_2999-12-31_23_59_59_999999.txt");
		Files.createFile(rotationLog);
		var rotationStart = System.nanoTime();
		Files.writeString(rotationLog, record + "\r\n", CHARSET, StandardOpenOption.APPEND);
		var finalExpected = expectedDelivered + 1;
		Awaitility.await().atMost(Duration.ofSeconds(2)).until(() -> delivered.get() >= finalExpected);
		var rotationLatency = Duration.ofNanos(System.nanoTime() - rotationStart);
		assertEquals(finalExpected, delivered.get());
		assertTrue(rotationLatency.compareTo(Duration.ofSeconds(2)) < 0);
		assertNull(unexpectedDiagnostic.get());

		var throughput = expectedDelivered / soakElapsed.toSeconds();
		LOGGER.info("Memory soak: duration={}, records={}, throughput={} records/s, peakUsed={} bytes, "
				+ "baselineRetained={} bytes, maximumRetained={} bytes, retainedGrowth={} bytes, rotationLatency={}",
				SOAK_DURATION, expectedDelivered, throughput, peakUsed, baselineRetained, maximumRetained,
				maximumRetained - baselineRetained, rotationLatency);
	}
}
