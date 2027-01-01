package dev.tim9h.swtor.parser.utils;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.tim9h.swtor.parser.bean.Ability;
import dev.tim9h.swtor.parser.bean.Actor;
import dev.tim9h.swtor.parser.bean.AreaEntered;
import dev.tim9h.swtor.parser.bean.AverageDurability;
import dev.tim9h.swtor.parser.bean.CombatEventPayload;
import dev.tim9h.swtor.parser.bean.CombatLog;
import dev.tim9h.swtor.parser.bean.DisciplineChanged;
import dev.tim9h.swtor.parser.bean.Effect;
import dev.tim9h.swtor.parser.bean.EffectChange;
import dev.tim9h.swtor.parser.bean.Entity;
import dev.tim9h.swtor.parser.bean.PhaseEvent;
import dev.tim9h.swtor.parser.bean.RecordFamily;
import dev.tim9h.swtor.parser.bean.ResourceEvent;
import dev.tim9h.swtor.parser.bean.StateEvent;

public final class CombatLogParser {

	private static final LocalDate DEFAULT_DATE = LocalDate.of(1970, 1, 1);
	private static final Pattern LINE = Pattern.compile(
			"^\\[(?<time>[^\\]]+)] \\[(?<source>[^\\]]*)] \\[(?<target>[^\\]]*)] \\[(?<ability>[^\\]]*)] \\[(?<record>(?:[^\\[\\]]++|\\[[^\\[\\]]*\\])*+)](?<suffix>.*)$");
	private static final Pattern RECORD = Pattern
			.compile("^(?<type>[^\\s{}]+) \\{(?<typeId>\\d+)}(?:: (?<payload>.*))?$");
	private static final Pattern PHASE_RECORD = Pattern
			.compile("^Phase Event \\{(?<typeId>\\d+)} (?<payload>.+)$");
	private static final Pattern PHASE_EVENT = Pattern
			.compile("^(?<name>[^\\s{}]+(?: [^\\s{}]+)*) \\{(?<id>\\d+)}$");
	private static final Pattern EFFECT_CHANGE = Pattern
			.compile("^(?<name>.*?) \\{(?<id>\\d+)}(?: \\((?<charges>\\d+) charges \\{(?<chargesId>\\d+)}\\))?$");
	private static final Pattern STATE_EVENT = Pattern.compile("^(?<name>.+?) \\{(?<id>\\d+)}(?: (?<state>.+))?$");
	private static final Pattern AREA_ENTERED = Pattern
			.compile("^(?<area>.+?) \\{(?<areaId>\\d+)}(?: (?<difficulty>.+?) \\{(?<difficultyId>\\d+)})?$");
	private static final Pattern DISCIPLINE_CHANGED = Pattern
			.compile("^(?<style>.+?) \\{(?<styleId>\\d+)}/(?<discipline>.+?) \\{(?<disciplineId>\\d+)}$");
	private static final Pattern RESOURCE_EVENT = Pattern
			.compile("^(?<resource>.+?) \\{(?<resourceId>\\d+)}(?: \\((?<value>[-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))\\))?$");
	private static final Pattern NUMERIC_TAG = Pattern.compile("[-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)");

	public CombatLog parse(String line) {
		return parse(line, DEFAULT_DATE.atStartOfDay(), null);
	}

	public CombatLog parse(String line, LocalDateTime fileTimestamp, LocalTime previousLineTime) {
		return new CombatLog(parseRecord(line, fileTimestamp, previousLineTime));
	}

	public ParsedRecord parseRecord(String line, LocalDateTime fileTimestamp, LocalTime previousLineTime) {
		if (line == null) {
			throw malformed("Combat log line must not be null");
		}
		Objects.requireNonNull(fileTimestamp, "fileTimestamp");

		var lineMatcher = LINE.matcher(line);
		if (!lineMatcher.matches()) {
			throw malformed("Invalid combat log line structure");
		}

		try {
			var time = LocalTime.parse(lineMatcher.group("time"));
			var lineDate = fileTimestamp.toLocalDate();
			if (previousLineTime != null && previousLineTime.toSecondOfDay() - time.toSecondOfDay() > 12 * 60 * 60) {
				lineDate = lineDate.plusDays(1);
			}
			var timestamp = LocalDateTime.of(lineDate, time);

			var sourceEntity = new Entity(lineMatcher.group("source"));
			var targetEntity = new Entity(lineMatcher.group("target"));
			var source = Actor.fromEntity(sourceEntity);
			var target = targetEntity.isEquals() ? source : Actor.fromEntity(targetEntity);
			var ability = new Ability(lineMatcher.group("ability"));

			var record = lineMatcher.group("record");
			var recordMatcher = RECORD.matcher(record);
			RecordFamily family;
			String recordFamilyId;
			String recordPayload;
			if (record.equals(RecordFamily.AVERAGE_DURABILITY.logName())) {
				family = RecordFamily.AVERAGE_DURABILITY;
				recordFamilyId = null;
				recordPayload = null;
			} else if (record.startsWith(RecordFamily.PHASE_EVENT.logName() + " ")) {
				var phaseMatcher = PHASE_RECORD.matcher(record);
				if (!phaseMatcher.matches()) {
					throw malformed("Invalid phase-event record section");
				}
				family = RecordFamily.PHASE_EVENT;
				recordFamilyId = phaseMatcher.group("typeId");
				recordPayload = phaseMatcher.group("payload");
			} else {
				if (!recordMatcher.matches()) {
					throw malformed("Invalid combat log record section");
				}
				var recordName = recordMatcher.group("type");
				family = RecordFamily.forLogName(recordName).orElseThrow(
						() -> new UnsupportedCombatLogTypeException(recordName, recordMatcher.group("typeId")));
				recordFamilyId = recordMatcher.group("typeId");
				recordPayload = recordMatcher.group("payload");
			}
			var suffix = parseSuffix(lineMatcher.group("suffix"));
			var miscellaneous = suffix.miscellaneous();
			var payload = parsePayload(family, recordFamilyId, recordPayload, miscellaneous);
			var effect = new Effect(family == RecordFamily.PHASE_EVENT
					? family.logName() + " {" + recordFamilyId + "}" : record);
			if (payload instanceof PhaseEvent phaseEvent) {
				effect.setEffect(phaseEvent.eventName());
				effect.setEffectId(phaseEvent.eventIdentifier());
			}

			var tag = suffix.tag();
			BigDecimal threat = null;
			String versionTag = null;
			String rawSuffix = miscellaneous == null ? null : "(" + miscellaneous + ")";
			if (tag != null) {
				if (family == RecordFamily.PHASE_EVENT) {
					rawSuffix = appendSuffix(rawSuffix, "<" + tag + ">");
				} else if (NUMERIC_TAG.matcher(tag).matches()) {
					threat = new BigDecimal(tag);
				} else if (tag.startsWith("v")) {
					versionTag = tag;
				} else {
					rawSuffix = appendSuffix(rawSuffix, "<" + tag + ">");
				}
			}

			return new ParsedRecord(time, timestamp, sourceEntity, targetEntity, source, target, ability, effect,
					family, recordFamilyId, payload, miscellaneous, rawSuffix, threat, versionTag);
		} catch (CombatlogParserException exception) {
			throw exception;
		} catch (DateTimeException | IllegalArgumentException _) {
			throw malformed("Invalid combat log field structure");
		}
	}

	private static CombatEventPayload parsePayload(RecordFamily family, String recordFamilyId, String payload,
			String miscellaneous) {
		if (payload == null && family != RecordFamily.AVERAGE_DURABILITY) {
			throw malformed("Combat log record is missing its payload");
		}
		Matcher matcher;
		switch (family) {
		case PHASE_EVENT -> {
			matcher = PHASE_EVENT.matcher(payload);
			if (!matcher.matches()) {
				throw malformed("Invalid phase-event payload");
			}
			return new PhaseEvent(matcher.group("name"), matcher.group("id"));
		}
		case APPLY_EFFECT, REMOVE_EFFECT, MODIFY_CHARGES -> {
			matcher = EFFECT_CHANGE.matcher(payload);
			if (!matcher.matches()) {
				throw malformed("Invalid effect-change payload");
			}
			var charges = matcher.group("charges");
			return new EffectChange(family, recordFamilyId, matcher.group("name"), matcher.group("id"),
					charges == null ? null : Integer.valueOf(charges), matcher.group("chargesId"));
		}
		case EVENT -> {
			matcher = STATE_EVENT.matcher(payload);
			if (!matcher.matches()) {
				throw malformed("Invalid state-event payload");
			}
			return new StateEvent(matcher.group("name"), matcher.group("id"), matcher.group("state"));
		}
		case AREA_ENTERED -> {
			matcher = AREA_ENTERED.matcher(payload);
			if (!matcher.matches()) {
				throw malformed("Invalid area-entered payload");
			}
			return new AreaEntered(matcher.group("area"), matcher.group("areaId"), matcher.group("difficulty"),
					matcher.group("difficultyId"));
		}
		case DISCIPLINE_CHANGED -> {
			matcher = DISCIPLINE_CHANGED.matcher(payload);
			if (!matcher.matches()) {
				throw malformed("Invalid discipline-changed payload");
			}
			return new DisciplineChanged(matcher.group("style"), matcher.group("styleId"), matcher.group("discipline"),
					matcher.group("disciplineId"));
		}
		case RESTORE, SPEND -> {
			matcher = RESOURCE_EVENT.matcher(payload);
			if (!matcher.matches()) {
				throw malformed("Invalid resource-event payload");
			}
			var value = matcher.group("value");
			if (value == null) {
				if (miscellaneous == null || !NUMERIC_TAG.matcher(miscellaneous).matches()) {
					throw malformed("Invalid resource-event payload");
				}
				value = miscellaneous;
			}
			return new ResourceEvent(family, matcher.group("resource"), matcher.group("resourceId"),
					new BigDecimal(value));
		}
		case AVERAGE_DURABILITY -> {
			if (miscellaneous == null || !NUMERIC_TAG.matcher(miscellaneous).matches()) {
				throw malformed("Invalid average durability value");
			}
			return new AverageDurability(new BigDecimal(miscellaneous));
		}
		}
		throw new IllegalStateException("Unhandled record family: " + family);
	}

	private static Suffix parseSuffix(String suffix) {
		var index = 0;
		String miscellaneous = null;
		String tag = null;
		if (suffix.startsWith(" (")) {
			var depth = 1;
			index = 2;
			while (index < suffix.length() && depth > 0) {
				var character = suffix.charAt(index++);
				if (character == '(') {
					depth++;
				} else if (character == ')') {
					depth--;
				}
			}
			if (depth != 0) {
				throw malformed("Invalid combat log suffix");
			}
			miscellaneous = suffix.substring(2, index - 1);
		}
		if (suffix.startsWith(" <", index)) {
			var tagStart = index + 2;
			var tagEnd = suffix.indexOf('>', tagStart);
			if (tagEnd != suffix.length() - 1) {
				throw malformed("Invalid combat log suffix");
			}
			tag = suffix.substring(tagStart, tagEnd);
			index = tagEnd + 1;
		}
		if (index != suffix.length()) {
			throw malformed("Invalid combat log suffix");
		}
		return new Suffix(miscellaneous, tag);
	}

	private static String appendSuffix(String suffix, String value) {
		return suffix == null ? value : suffix + " " + value;
	}

	private static CombatlogParserException malformed(String message) {
		return new CombatlogParserException(CombatlogParserException.Type.UNPARSABLE_COMBATLOG, message);
	}

	private record Suffix(String miscellaneous, String tag) {
	}

	public record ParsedRecord(LocalTime time, LocalDateTime timestamp, Entity sourceEntity, Entity targetEntity,
			Actor source, Actor target, Ability ability, Effect effect, RecordFamily recordFamily,
			String recordFamilyId, CombatEventPayload payload, String misc, String rawSuffix, BigDecimal threat,
			String versionTag) {
	}
}
