package dev.tim9h.swtor.parser.bean;

import java.math.BigDecimal;
import java.util.Objects;

public record ResourceEvent(RecordFamily action, String resourceName, String resourceIdentifier,
		BigDecimal value) implements CombatEventPayload {

	public ResourceEvent {
		Objects.requireNonNull(action);
		Objects.requireNonNull(resourceName);
		Objects.requireNonNull(resourceIdentifier);
		Objects.requireNonNull(value);
		if (action != RecordFamily.RESTORE && action != RecordFamily.SPEND) {
			throw new IllegalArgumentException("Resource action must be Restore or Spend");
		}
	}
}
