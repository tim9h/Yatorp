package dev.tim9h.swtor.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.tim9h.swtor.parser.utils.IncrementalLogReader;

class IncrementalLogReaderTest {

	private static final Charset CHARSET = Charset.forName("windows-1252");

	@TempDir
	Path directory;

	private final IncrementalLogReader reader = new IncrementalLogReader();

	@Test
	void retainsPartialLineAndDecodesWindows1252AfterSavedOffset() throws Exception {
		var path = directory.resolve("combat.log");
		var prefix = "pre-start\r\n";
		Files.writeString(path, prefix + "split-");
		var cursor = new TailCursor(path, prefix.length());
		var lines = new ArrayList<String>();
		var oversized = new ArrayList<Long>();

		reader.readAvailable(path, cursor, lines::add, oversized::add);
		assertEquals(List.of(), lines);

		Files.writeString(path, "line-é\r\nnext\n", CHARSET, StandardOpenOption.APPEND);
		reader.readAvailable(path, cursor, lines::add, oversized::add);

		assertEquals(List.of("split-line-é", "next"), lines);
		assertEquals(List.of(), oversized);
	}

	@Test
	void discardsOversizedLineThroughDelimiterAndResumes() throws Exception {
		var path = directory.resolve("combat.log");
		var oversizedLine = "x".repeat(TailCursor.MAX_LINE_BYTES + 32) + "\nok\n";
		Files.writeString(path, oversizedLine, CHARSET);
		var cursor = new TailCursor(path, 0);
		var lines = new ArrayList<String>();
		var oversizedOffsets = new ArrayList<Long>();

		reader.readAvailable(path, cursor, lines::add, oversizedOffsets::add);

		assertEquals(List.of("ok"), lines);
		assertEquals(List.of((long) TailCursor.MAX_LINE_BYTES), oversizedOffsets);
		assertEquals(0, cursor.partialLineLength());
	}
}
