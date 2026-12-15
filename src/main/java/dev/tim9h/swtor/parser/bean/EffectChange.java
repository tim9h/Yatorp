package dev.tim9h.swtor.parser.bean;

import java.util.Objects;

public record EffectChange(RecordFamily actionFamily, String actionIdentifier, String effectName,
		String effectIdentifier, Integer charges, String chargesIdentifier) implements CombatEventPayload {

	public EffectChange {
		Objects.requireNonNull(actionFamily);
		Objects.requireNonNull(actionIdentifier);
		Objects.requireNonNull(effectName);
		Objects.requireNonNull(effectIdentifier);
		if (actionFamily != RecordFamily.APPLY_EFFECT && actionFamily != RecordFamily.REMOVE_EFFECT
				&& actionFamily != RecordFamily.MODIFY_CHARGES) {
			throw new IllegalArgumentException(
					"Effect-change action must be ApplyEffect, RemoveEffect, or ModifyCharges");
		}
		if ((charges == null) != (chargesIdentifier == null)) {
			throw new IllegalArgumentException("charges and chargesIdentifier must be present together");
		}
		if (charges != null && charges < 0) {
			throw new IllegalArgumentException("charges must be non-negative");
		}
	}
}
