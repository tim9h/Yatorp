package dev.tim9h.swtor.parser.bean;

import java.nio.file.Path;
import java.util.Objects;

public record ParserDiagnostic(Kind kind, Path path, Long byteOffset, String message) {

	public enum Kind {
		MALFORMED_RECORD,
		UNSUPPORTED_RECORD_TYPE,
		OVERSIZED_LINE,
		FILE_UNAVAILABLE,
		IO_ERROR
	}

	public ParserDiagnostic {
		Objects.requireNonNull(kind);
		Objects.requireNonNull(message);
		if (byteOffset != null && byteOffset < 0) {
			throw new IllegalArgumentException("byteOffset must be non-negative");
		}
	}
}
