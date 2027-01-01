package dev.tim9h.swtor.parser.bean;

import java.util.Map;
import java.util.Optional;

public enum RecordFamily {
	APPLY_EFFECT("ApplyEffect"), AREA_ENTERED("AreaEntered"), DISCIPLINE_CHANGED("DisciplineChanged"), EVENT("Event"),
	REMOVE_EFFECT("RemoveEffect"), MODIFY_CHARGES("ModifyCharges"), RESTORE("Restore"), SPEND("Spend"),
	AVERAGE_DURABILITY("Average durability"), PHASE_EVENT("Phase Event");

	private static final Map<String, RecordFamily> BY_LOG_NAME = Map.of("ApplyEffect", APPLY_EFFECT, "AreaEntered",
			AREA_ENTERED, "DisciplineChanged", DISCIPLINE_CHANGED, "Event", EVENT, "RemoveEffect", REMOVE_EFFECT,
			"ModifyCharges", MODIFY_CHARGES, "Restore", RESTORE, "Spend", SPEND,
			"Average durability", AVERAGE_DURABILITY, "Phase Event", PHASE_EVENT);

	private final String logName;

	RecordFamily(String logName) {
		this.logName = logName;
	}

	public String logName() {
		return logName;
	}

	public static Optional<RecordFamily> forLogName(String logName) {
		return Optional.ofNullable(BY_LOG_NAME.get(logName));
	}
}
