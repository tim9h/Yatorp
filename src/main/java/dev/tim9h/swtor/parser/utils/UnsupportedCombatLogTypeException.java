package dev.tim9h.swtor.parser.utils;

import java.util.Objects;

public final class UnsupportedCombatLogTypeException extends CombatlogParserException {

	private static final long serialVersionUID = 1L;

	private final String recordType;

	private final String recordTypeId;

	public UnsupportedCombatLogTypeException(String recordType, String recordTypeId) {
		super(Type.UNSUPPORTED_RECORD_TYPE, "Unsupported SWTOR combat record type: " + recordType);
		this.recordType = Objects.requireNonNull(recordType);
		this.recordTypeId = recordTypeId;
	}

	public String recordType() {
		return recordType;
	}

	public String recordTypeId() {
		return recordTypeId;
	}
}
