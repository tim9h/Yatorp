package dev.tim9h.swtor.parser;

import java.nio.file.Path;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import dev.tim9h.swtor.parser.bean.CombatLogEvent;
import dev.tim9h.swtor.parser.utils.CombatLogDirectoryResolver;

public class SWToRParserDemo {

	private static final Logger logger = LogManager.getLogger(SWToRParserDemo.class);

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	public static void main() throws InterruptedException {
		var parser = new SWToRParserDemo();
		Runtime.getRuntime().addShutdownHook(new Thread(parser.watcher::stopWatching));
		parser.parse(new CombatLogDirectoryResolver().defaultCombatLogsDirectory());
	}

	void parse(Path directory) throws InterruptedException {
		watcher.startWatchingEvents(this::acceptLog, directory);
		try {
			logger.info("Watching combat logs in {}; press Ctrl+C to stop", directory);
			while (watcher.status() != TailCursor.Status.FAILED && watcher.status() != TailCursor.Status.STOPPED) {
				Thread.sleep(250);
			}
			if (watcher.status() == TailCursor.Status.FAILED) {
				throw new IllegalStateException("Combat log watcher failed");
			}
		} finally {
			watcher.stopWatching();
		}
	}

	private void acceptLog(CombatLogEvent log) {
		logger.info(() -> log);
	}

}
