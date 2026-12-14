package dev.tim9h.swtor.parser.bean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

import dev.tim9h.swtor.parser.utils.CombatLogParser;

public final class CombatLog implements CombatLogEvent {

	private final LocalTime time;

	private final LocalDateTime timestamp;

	private final Entity sourceEntity;

	private final Entity targetEntity;

	private final Actor source;

	private final Actor target;

	private final Ability ability;

	private final Effect effect;

	private final String misc;

	private final String rawSuffix;

	private final BigDecimal threat;

	private final String versionTag;

	private final RecordFamily recordFamily;

	private final String recordFamilyId;

	private final CombatEventPayload payload;

	public CombatLog(String log) {
		this(new CombatLogParser().parseRecord(log, LocalDateTime.of(1970, 1, 1, 0, 0), null));
	}

	public CombatLog(CombatLogParser.ParsedRecord parsedRecord) {
		Objects.requireNonNull(parsedRecord);
		time = parsedRecord.time();
		timestamp = parsedRecord.timestamp();
		sourceEntity = parsedRecord.sourceEntity();
		targetEntity = parsedRecord.targetEntity();
		source = parsedRecord.source();
		target = parsedRecord.target();
		ability = parsedRecord.ability();
		effect = parsedRecord.effect();
		misc = parsedRecord.misc();
		rawSuffix = parsedRecord.rawSuffix();
		threat = parsedRecord.threat();
		versionTag = parsedRecord.versionTag();
		recordFamily = parsedRecord.recordFamily();
		recordFamilyId = parsedRecord.recordFamilyId();
		payload = parsedRecord.payload();
	}

	@Override
	public LocalDateTime timestamp() {
		return timestamp;
	}

	public LocalTime getTimestamp() {
		return time;
	}

	@Override
	public Actor source() {
		return source;
	}

	public Entity getSource() {
		return sourceEntity;
	}

	@Override
	public Actor target() {
		return target;
	}

	public Entity getTarget() {
		return targetEntity;
	}

	@Override
	public Ability ability() {
		return ability;
	}

	public Ability getAbility() {
		return ability;
	}

	public Effect getEffect() {
		return effect;
	}

	public String getMisc() {
		return misc;
	}

	public String getVersion() {
		return versionTag;
	}

	@Override
	public RecordFamily recordFamily() {
		return recordFamily;
	}

	@Override
	public String recordFamilyId() {
		return recordFamilyId;
	}

	@Override
	public CombatEventPayload payload() {
		return payload;
	}

	@Override
	public String rawSuffix() {
		return rawSuffix;
	}

	@Override
	public BigDecimal threat() {
		return threat;
	}

	@Override
	public String versionTag() {
		return versionTag;
	}

	@Override
	public String toString() {
		return "CombatLog [timestamp=" + timestamp + ", source=" + sourceEntity + ", target=" + targetEntity + ", "
				+ ability + ", " + recordFamily + "]";
	}
}
