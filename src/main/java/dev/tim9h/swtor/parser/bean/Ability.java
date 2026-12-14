package dev.tim9h.swtor.parser.bean;

import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

public final class Ability {

	private static final Pattern PATTERN = Pattern
			.compile("^(?<name>.*?)\\s*\\{(?<id>\\d+)}$");

	private final String abilityName;

	private final String ability2;

	private final String abilityId;

	private final boolean empty;

	private final String originalStructuredText;

	public Ability(String ability) {
		originalStructuredText = ability;
		if (StringUtils.isBlank(ability)) {
			empty = true;
			abilityName = null;
			ability2 = null;
			abilityId = null;
		} else {
			var matcher = PATTERN.matcher(ability.trim());
			if (!matcher.matches()) {
				throw new IllegalArgumentException("Invalid combat log ability structure");
			}
			var name = matcher.group("name").trim();
			String parsedName = null;
			String parsedSecondaryName = null;
			if (!name.isEmpty() && name.endsWith(")")) {
				var secondaryStart = name.lastIndexOf(" (");
				if (secondaryStart >= 0) {
					parsedName = name.substring(0, secondaryStart);
					parsedSecondaryName = name.substring(secondaryStart + 2, name.length() - 1);
				} else {
					parsedName = name;
				}
			} else if (!name.isEmpty()) {
				parsedName = name;
			}
			abilityName = parsedName;
			ability2 = parsedSecondaryName;
			abilityId = matcher.group("id");
			empty = false;
		}
	}

	public String displayName() {
		return abilityName;
	}

	public String secondaryName() {
		return ability2;
	}

	public String identifier() {
		return abilityId;
	}

	public String originalStructuredText() {
		return originalStructuredText;
	}

	public String getAbility() {
		return abilityName;
	}

	public String getAbilityId() {
		return abilityId;
	}

	public String getAbility2() {
		return ability2;
	}

	public boolean isEmpty() {
		return empty;
	}

	@Override
	public String toString() {
		if (empty) {
			return "Ability []";
		} else if (getAbility2() != null) {
			return "Ability [ability=" + abilityName + " (" + ability2 + ")]";
		} else {
			return "Ability [ability=" + abilityName + "]";
		}
	}

}
