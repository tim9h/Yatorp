package dev.tim9h.swtor.parser.bean;

import java.util.Objects;

public record StateEvent(String eventName, String eventIdentifier, String stateValue) implements CombatEventPayload {

	public StateEvent {
		Objects.requireNonNull(eventName);
		Objects.requireNonNull(eventIdentifier);
	}
}
