package dev.tim9h.swtor.parser.bean;

import java.util.Objects;

public record AreaEntered(String areaName, String areaIdentifier, String difficultyName, String difficultyIdentifier)
		implements CombatEventPayload {

	public AreaEntered {
		Objects.requireNonNull(areaName);
		Objects.requireNonNull(areaIdentifier);
		if ((difficultyName == null) != (difficultyIdentifier == null)) {
			throw new IllegalArgumentException("difficultyName and difficultyIdentifier must be present together");
		}
	}
}
