package dev.tim9h.swtor.parser.bean;

import java.util.Objects;

public record DisciplineChanged(String combatStyleName, String combatStyleIdentifier, String disciplineName,
		String disciplineIdentifier) implements CombatEventPayload {

	public DisciplineChanged {
		Objects.requireNonNull(combatStyleName);
		Objects.requireNonNull(combatStyleIdentifier);
		Objects.requireNonNull(disciplineName);
		Objects.requireNonNull(disciplineIdentifier);
	}
}
