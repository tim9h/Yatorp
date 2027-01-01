package dev.tim9h.swtor.parser.bean;

import java.util.Objects;

public record PhaseEvent(String eventName, String eventIdentifier) implements CombatEventPayload {

	public PhaseEvent {
		Objects.requireNonNull(eventName);
		Objects.requireNonNull(eventIdentifier);
	}
}
