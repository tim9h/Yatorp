package dev.tim9h.swtor.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import dev.tim9h.swtor.parser.bean.CombatLog;

public class SWToRParserDemo {

	private static final Logger logger = LogManager.getLogger(SWToRParserDemo.class);

	private final CombatLogWatcher watcher = new CombatLogWatcher();

	public static void main(String[] args) {
		var parser = new SWToRParserDemo();
		parser.parse();
	}

	private void parse() {
		watcher.startWatching(this::acceptLog);
	}

	private void acceptLog(CombatLog log) {
		logger.info(() -> log);
	}

}
