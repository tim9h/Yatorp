package dev.tim9h.swtor.parser.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.tim9h.swtor.parser.CombatLogFile;

public final class CombatLogFileSelector {

	private static final Pattern FILE_NAME = Pattern
			.compile("^combat_(\\d{4}-\\d{2}-\\d{2}_\\d{2}_\\d{2}_\\d{2}_\\d{6})\\.txt$");

	private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter
			.ofPattern("uuuu-MM-dd_HH_mm_ss_SSSSSS");

	public Optional<CombatLogFile> selectNewest(Path directory) throws IOException {
		CombatLogFile newest = null;
		try (var files = Files.list(directory)) {
			for (var path : files.toList()) {
				var matcher = FILE_NAME.matcher(path.getFileName().toString());
				if (!matcher.matches()) {
					continue;
				}
				try {
					var candidate = readFile(path, matcher);
					if (candidate != null && (newest == null
							|| candidate.filenameTimestamp().isAfter(newest.filenameTimestamp()))) {
						newest = candidate;
					}
				} catch (NoSuchFileException e) {
					// The game may rotate the file between listing and reading its attributes.
				} catch (DateTimeParseException e) {
					// Ignore names that match the shape but contain an invalid timestamp.
				}
			}
		}
		return Optional.ofNullable(newest).map(file -> file.withActive(true));
	}

	private CombatLogFile readFile(Path path, Matcher matcher) throws IOException {
		var attributes = Files.readAttributes(path, BasicFileAttributes.class);
		if (!attributes.isRegularFile()) {
			return null;
		}
		var filenameTimestamp = LocalDateTime.parse(matcher.group(1), FILE_TIMESTAMP);
		var identity = Optional.ofNullable(attributes.fileKey())
				.map(Object::toString)
				.or(() -> Optional.of(attributes.creationTime().toString()));
		return new CombatLogFile(path, filenameTimestamp, identity, false);
	}
}
