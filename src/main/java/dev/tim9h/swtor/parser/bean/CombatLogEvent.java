package dev.tim9h.swtor.parser.bean;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface CombatLogEvent {

	LocalDateTime timestamp();

	Actor source();

	Actor target();

	Ability ability();

	RecordFamily recordFamily();

	String recordFamilyId();

	CombatEventPayload payload();

	String rawSuffix();

	BigDecimal threat();

	String versionTag();
}
