package dev.tim9h.swtor.parser.bean;

import java.math.BigDecimal;
import java.util.Objects;

public record AverageDurability(BigDecimal value) implements CombatEventPayload {

	public AverageDurability {
		Objects.requireNonNull(value);
	}
}
