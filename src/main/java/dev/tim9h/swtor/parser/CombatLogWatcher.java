package dev.tim9h.swtor.parser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.StandardOpenOption;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import dev.tim9h.swtor.parser.bean.CombatLog;
import dev.tim9h.swtor.parser.bean.CombatLogEvent;
import dev.tim9h.swtor.parser.bean.ParserDiagnostic;
import dev.tim9h.swtor.parser.utils.CombatLogDirectoryResolver;
import dev.tim9h.swtor.parser.utils.CombatLogFileSelector;
import dev.tim9h.swtor.parser.utils.CombatLogParser;
import dev.tim9h.swtor.parser.utils.CombatlogParserException;
import dev.tim9h.swtor.parser.utils.IncrementalLogReader;
import dev.tim9h.swtor.parser.utils.UnsupportedCombatLogTypeException;

public class CombatLogWatcher {

	private static final Logger LOGGER = LogManager.getLogger(CombatLogWatcher.class);

	private static final Duration RECONCILIATION_INTERVAL = Duration.ofMillis(250);

	private final IncrementalLogReader reader = new IncrementalLogReader();

	private final CombatLogFileSelector fileSelector = new CombatLogFileSelector();

	private final CombatLogParser parser = new CombatLogParser();

	private volatile boolean running;

	private Path combatLogsPath;

	private Consumer<CombatLogEvent> eventConsumer;

	private Consumer<ParserDiagnostic> diagnosticConsumer;

	private TailCursor cursor;

	private CombatLogFile activeFile;

	private WatchService watchService;

	private WatchKey directoryWatchKey;

	private Thread worker;

	private boolean directoryProblemReported;

	private boolean ioProblemReported;

	private boolean initialScanComplete;

	public synchronized void startWatching(Consumer<CombatLog> logConsumer) {
		startWatching(logConsumer, new CombatLogDirectoryResolver().defaultCombatLogsDirectory());
	}

	public synchronized void startWatching(Consumer<CombatLog> logConsumer, Path path) {
		startWatching(logConsumer, CombatLogWatcher::logDiagnostic, path);
	}

	public synchronized void startWatching(Consumer<CombatLog> logConsumer,
			Consumer<ParserDiagnostic> logDiagnosticConsumer, Path path) {
		Objects.requireNonNull(logConsumer, "logConsumer");
		startWatchingEvents(event -> {
			if (event instanceof CombatLog combatLog) {
				logConsumer.accept(combatLog);
			} else {
				throw new IllegalArgumentException("Unsupported combat event implementation");
			}
		}, logDiagnosticConsumer, path);
	}

	public synchronized void startWatchingEvents(Consumer<CombatLogEvent> logConsumer,
			Consumer<ParserDiagnostic> logDiagnosticConsumer) {
		startWatchingEvents(logConsumer, logDiagnosticConsumer,
				new CombatLogDirectoryResolver().defaultCombatLogsDirectory());
	}

	public synchronized void startWatchingEvents(Consumer<CombatLogEvent> logConsumer,
			Consumer<ParserDiagnostic> logDiagnosticConsumer, Path path) {
		if (running) {
			throw new IllegalStateException("Combat log watcher is already running");
		}
		if (worker != null && worker.isAlive()) {
			throw new IllegalStateException("Combat log watcher worker is still stopping");
		}
		eventConsumer = Objects.requireNonNull(logConsumer, "logConsumer");
		diagnosticConsumer = Objects.requireNonNull(logDiagnosticConsumer, "diagnosticConsumer");
		combatLogsPath = Objects.requireNonNull(path, "path");
		activeFile = null;
		directoryWatchKey = null;
		directoryProblemReported = false;
		ioProblemReported = false;
		initialScanComplete = false;

		try {
			watchService = FileSystems.getDefault().newWatchService();
			cursor = new TailCursor(null, 0);
			if (Files.isDirectory(combatLogsPath)) {
				try {
					registerDirectory();
					selectInitialFile();
				} catch (IOException exception) {
					cursor.status(TailCursor.Status.WAITING_FOR_DIRECTORY);
				}
			} else {
				cursor.status(TailCursor.Status.WAITING_FOR_DIRECTORY);
				initialScanComplete = true;
			}
			running = true;
			worker = Thread.ofVirtual().name("combat-log-watcher").start(this::watchLoop);
		} catch (IOException exception) {
			running = false;
			closeWatchService();
			throw new IllegalStateException("Unable to start combat log watcher for " + combatLogsPath,
					exception);
		}
	}

	public synchronized void stopWatching() {
		running = false;
		if (cursor != null) {
			cursor.status(TailCursor.Status.STOPPED);
		}
		activeFile = null;
		closeWatchService();
		var stoppedWorker = worker;
		if (stoppedWorker != null && stoppedWorker != Thread.currentThread()) {
			stoppedWorker.interrupt();
			try {
				stoppedWorker.join(RECONCILIATION_INTERVAL.toMillis() * 2);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
		}
		if (stoppedWorker == null || !stoppedWorker.isAlive()) {
			worker = null;
		}
	}

	public TailCursor.Status status() {
		return cursor == null ? TailCursor.Status.STOPPED : cursor.status();
	}

	private void watchLoop() {
		while (running) {
			try {
				var key = watchService.poll(RECONCILIATION_INTERVAL.toMillis(), TimeUnit.MILLISECONDS);
				if (key != null) {
					key.pollEvents();
					if (!key.reset()) {
						if (key == directoryWatchKey) {
							directoryWatchKey = null;
						}
					}
				}
				if (!reconcileDirectory()) {
					continue;
				}
				reconcileActiveFile();
				readActiveFile();
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				break;
			} catch (ClosedWatchServiceException exception) {
				break;
			} catch (IOException exception) {
				if (running && !ioProblemReported) {
					ioProblemReported = true;
					var path = cursor == null ? combatLogsPath : cursor.activePath();
					var offset = cursor == null ? null : cursor.byteOffset();
					reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.IO_ERROR, path, offset,
							"Unable to access combat log data; will retry"));
					LOGGER.debug("Unable to access combat log data; will retry", exception);
				}
			}
		}
	}

	private boolean reconcileDirectory() {
		if (!Files.isDirectory(combatLogsPath)) {
			if (directoryWatchKey != null) {
				directoryWatchKey.cancel();
				directoryWatchKey = null;
			}
			cursor.status(TailCursor.Status.WAITING_FOR_DIRECTORY);
			if (!directoryProblemReported) {
				directoryProblemReported = true;
				reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.FILE_UNAVAILABLE, combatLogsPath, null,
						"Combat log directory is unavailable; retrying discovery"));
			}
			return false;
		}

		if (directoryWatchKey == null || !directoryWatchKey.isValid()) {
			try {
				registerDirectory();
			} catch (IOException exception) {
				cursor.status(TailCursor.Status.WAITING_FOR_DIRECTORY);
				if (!directoryProblemReported) {
					directoryProblemReported = true;
					reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.IO_ERROR, combatLogsPath, null,
							"Unable to watch combat log directory; retrying discovery"));
					LOGGER.debug("Unable to watch combat log directory; retrying discovery", exception);
				}
				return false;
			}
		}

		directoryProblemReported = false;
		return true;
	}

	private void registerDirectory() throws IOException {
		directoryWatchKey = combatLogsPath.register(watchService, StandardWatchEventKinds.ENTRY_CREATE,
				StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
	}

	private void selectInitialFile() throws IOException {
		var initialFile = fileSelector.selectNewest(combatLogsPath);
		if (initialFile.isPresent()) {
			startAtExistingFile(initialFile.get());
		} else {
			cursor.status(TailCursor.Status.WAITING_FOR_FILE);
		}
		initialScanComplete = true;
	}

	private void startAtExistingFile(CombatLogFile file) throws IOException {
		var initialOffset = Files.size(file.path());
		var discardPartialLine = hasStartupPartialLine(file.path(), initialOffset);
		activeFile = file;
		cursor.switchTo(file.path(), initialOffset);
		if (discardPartialLine) {
			cursor.discardUntilNextDelimiter();
		}
		cursor.status(TailCursor.Status.TAILING);
	}

	private boolean hasStartupPartialLine(Path path, long initialOffset) throws IOException {
		if (initialOffset == 0) {
			return false;
		}
		try (var channel = FileChannel.open(path, StandardOpenOption.READ)) {
			var lastByte = ByteBuffer.allocate(1);
			return channel.read(lastByte, initialOffset - 1) == 1 && lastByte.get(0) != '\n';
		}
	}

	private void reconcileActiveFile() throws IOException {
		var newestFile = fileSelector.selectNewest(combatLogsPath);
		if (newestFile.isEmpty()) {
			if (activeFile == null) {
				cursor.status(TailCursor.Status.WAITING_FOR_FILE);
				initialScanComplete = true;
			}
			return;
		}

		var candidate = newestFile.get();
		if (activeFile == null) {
			if (initialScanComplete) {
				switchTo(candidate);
			} else {
				startAtExistingFile(candidate);
				initialScanComplete = true;
			}
		} else if (candidate.filenameTimestamp().isAfter(activeFile.filenameTimestamp())
				|| (candidate.path().equals(activeFile.path())
						&& !candidate.fileIdentity().equals(activeFile.fileIdentity()))) {
			switchTo(candidate);
		} else {
			cursor.status(TailCursor.Status.TAILING);
		}
	}

	private void switchTo(CombatLogFile file) throws IOException {
		if (activeFile != null && !activeFile.path().equals(file.path())) {
			try {
				readActiveFile();
			} catch (NoSuchFileException exception) {
				reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.FILE_UNAVAILABLE, activeFile.path(),
						cursor.byteOffset(), "Previous combat log disappeared before it could be fully read"));
			}
		}
		activeFile = file;
		cursor.switchTo(file.path(), 0);
		cursor.status(TailCursor.Status.TAILING);
		ioProblemReported = false;
	}

	private void readActiveFile() throws IOException {
		var path = cursor.activePath();
		if (path == null) {
			return;
		}
		reader.readAvailable(path, cursor, this::parseLine,
				offset -> reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.OVERSIZED_LINE, path, offset,
						"Discarded an oversized combat log line")));
		ioProblemReported = false;
	}

	private void parseLine(String line) {
		if (!running) {
			return;
		}
		try {
			var event = parser.parse(line, activeFile.filenameTimestamp(), cursor.lastLineTime());
			cursor.lastLineTime(event.timestamp().toLocalTime());
			try {
				eventConsumer.accept(event);
			} catch (RuntimeException exception) {
				fail("Combat log event consumer failed", exception);
			}
		} catch (UnsupportedCombatLogTypeException exception) {
			reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.UNSUPPORTED_RECORD_TYPE,
					activeFile == null ? null : activeFile.path(), null, exception.getMessage()));
		} catch (CombatlogParserException exception) {
			reportDiagnostic(new ParserDiagnostic(ParserDiagnostic.Kind.MALFORMED_RECORD,
					activeFile == null ? null : activeFile.path(), null, exception.getMessage()));
		}
	}

	private void reportDiagnostic(ParserDiagnostic diagnostic) {
		try {
			diagnosticConsumer.accept(diagnostic);
		} catch (RuntimeException exception) {
			fail("Combat log diagnostic consumer failed", exception);
		}
	}

	private void fail(String message, RuntimeException exception) {
		LOGGER.error("{}; stopping the watcher", message, exception);
		running = false;
		if (cursor != null) {
			cursor.status(TailCursor.Status.FAILED);
		}
		closeWatchService();
	}

	private static void logDiagnostic(ParserDiagnostic diagnostic) {
		LOGGER.warn("{}: {} (path={}, byteOffset={})", diagnostic.kind(), diagnostic.message(), diagnostic.path(),
				diagnostic.byteOffset());
	}

	private void closeWatchService() {
		if (directoryWatchKey != null) {
			directoryWatchKey.cancel();
			directoryWatchKey = null;
		}
		if (watchService != null) {
			try {
				watchService.close();
			} catch (IOException exception) {
				LOGGER.warn("Unable to close combat log directory watch", exception);
			}
			watchService = null;
		}
	}
}
