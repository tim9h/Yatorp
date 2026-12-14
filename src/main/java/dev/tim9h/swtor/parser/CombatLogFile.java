package dev.tim9h.swtor.parser;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

public record CombatLogFile(Path path, LocalDateTime filenameTimestamp, Optional<String> fileIdentity,
		boolean active) {

	public CombatLogFile {
		Objects.requireNonNull(path);
		Objects.requireNonNull(filenameTimestamp);
		Objects.requireNonNull(fileIdentity);
	}

	public CombatLogFile withActive(boolean active) {
		return new CombatLogFile(path, filenameTimestamp, fileIdentity, active);
	}
}
