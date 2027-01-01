package dev.tim9h.swtor.parser.bean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import dev.tim9h.swtor.parser.utils.CombatLogParser;
import dev.tim9h.swtor.parser.utils.CombatlogParserException;
import dev.tim9h.swtor.parser.utils.UnsupportedCombatLogTypeException;

class CombatLogParserTest {

	private static final Charset CHARSET = Charset.forName("windows-1252");

	private static final LocalDateTime FILE_TIMESTAMP = LocalDate.of(2026, 12, 14).atStartOfDay();

	@Test
	void parseCombatLogTest() {
		var log = new CombatLog(
				"[23:06:15.025] [@Playername#689144335813939|(941.37,1.68,193.07,-88.64)|(122551/122551)] [=] [Wings of the Architect {3349133893042176}] [ApplyEffect {836045448945477}: Wings of the Architect {3349133893042176}]");
		assertEquals(LocalTime.of(23, 6, 15, 25000000), log.getTimestamp());
		assertNotNull(log.getSource());
		assertTrue(log.getTarget().isEquals());
		assertNotNull(log.getAbility());
		assertNotNull(log.getEffect());
		assertNull(log.getMisc());
		assertNull(log.getVersion());
	}

	@Test
	void parseCombatLogDetailsTest() {
		var log = new CombatLog(
				"[23:02:25.465] [@Playername#689144335813939|(895.13,4.72,192.82,109.65)|(1/121770)] [] [] [AreaEntered {836045448953664}: Imperial Fleet {137438989504}] (he4001) <v7.0.0b>");
		assertEquals(LocalTime.of(23, 2, 25, 465000000), log.getTimestamp());
		assertEquals("he4001", log.getMisc());
		assertEquals("v7.0.0b", log.getVersion());
		assertNotNull(log.getSource());
		assertTrue(log.getTarget().isEmpty());
		assertTrue(log.getAbility().isEmpty());
		assertNotNull(log.getEffect());
	}

	@Test
	void mapsEveryInitiallySupportedRecordTypeToItsTypedPayload() throws Exception {
		var parser = new CombatLogParser();
		var events = fixtureRecords().stream().map(line -> parser.parse(line, FILE_TIMESTAMP, null)).toList();
		var families = events.stream().map(CombatLog::recordFamily).collect(Collectors.toSet());

		assertEquals(EnumSet.allOf(RecordFamily.class), families);
		assertTrue(events.stream()
				.allMatch(event -> event.timestamp().toLocalDate().equals(FILE_TIMESTAMP.toLocalDate())));

		var area = events.stream().filter(event -> event.recordFamily() == RecordFamily.AREA_ENTERED).findFirst()
				.orElseThrow();
		var areaPayload = assertInstanceOf(AreaEntered.class, area.payload());
		assertEquals("Imperial Fleet", areaPayload.areaName());
		assertEquals("137438989504", areaPayload.areaIdentifier());

		var discipline = events.stream().filter(event -> event.recordFamily() == RecordFamily.DISCIPLINE_CHANGED)
				.findFirst().orElseThrow();
		var disciplinePayload = assertInstanceOf(DisciplineChanged.class, discipline.payload());
		assertEquals("Juggernaut", disciplinePayload.combatStyleName());
		assertEquals("Immortal", disciplinePayload.disciplineName());

		var state = events.stream().filter(event -> event.recordFamily() == RecordFamily.EVENT).findFirst()
				.orElseThrow();
		var statePayload = assertInstanceOf(StateEvent.class, state.payload());
		assertEquals("TargetCleared", statePayload.eventName());

		var applyEffect = events.stream().filter(event -> event.recordFamily() == RecordFamily.APPLY_EFFECT).findFirst()
				.orElseThrow();
		assertEquals("Advanced Kyrprax Versatile Stim",
				assertInstanceOf(EffectChange.class, applyEffect.payload()).effectName());

		var removeEffect = events.stream().filter(event -> event.recordFamily() == RecordFamily.REMOVE_EFFECT)
				.findFirst().orElseThrow();
		assertEquals("Safe Login Immunity", assertInstanceOf(EffectChange.class, removeEffect.payload()).effectName());

		var modifyCharges = events.stream().filter(event -> event.recordFamily() == RecordFamily.MODIFY_CHARGES)
				.map(CombatLog::payload).map(EffectChange.class::cast).findFirst().orElseThrow();
		assertEquals(4, modifyCharges.charges());
		assertEquals("444444444444444", modifyCharges.chargesIdentifier());
		assertEquals("333333333333333", modifyCharges.actionIdentifier());

		var restore = events.stream().filter(event -> event.recordFamily() == RecordFamily.RESTORE)
				.map(CombatLog::payload).map(ResourceEvent.class::cast).findFirst().orElseThrow();
		assertEquals("Force", restore.resourceName());
		assertEquals(new BigDecimal("2.0"), restore.value());

		var spend = events.stream().filter(event -> event.recordFamily() == RecordFamily.SPEND).map(CombatLog::payload)
				.map(ResourceEvent.class::cast).findFirst().orElseThrow();
		assertEquals(new BigDecimal("20.0"), spend.value());
	}

	@Test
	void resolvesTargetAliasToTheSourceActor() throws Exception {
		var parser = new CombatLogParser();
		var line = fixtureRecords().get(2);
		var event = parser.parse(line, FILE_TIMESTAMP, null);

		assertNotNull(event.source());
		assertSame(event.source(), event.target());
		assertEquals("689144335813939", event.source().entityId());
	}

	@Test
	void distinguishesNumericThreatFromVersionSuffixAndAdvancesDateAtMidnight() throws Exception {
		var parser = new CombatLogParser();
		var line = fixtureRecords().get(2);
		var withThreat = parser.parse(line + " <12.75>", FILE_TIMESTAMP, null);
		var afterMidnight = parser.parse(line.replace("[23:02:25.479]", "[00:01:00.000]"), FILE_TIMESTAMP,
				LocalTime.of(23, 59));

		assertEquals(new BigDecimal("12.75"), withThreat.threat());
		assertNull(withThreat.versionTag());
		var versioned = parser.parse(fixtureRecords().getFirst(), FILE_TIMESTAMP, null);
		assertEquals("(he4001)", versioned.rawSuffix());
		assertEquals("v7.0.0b", versioned.versionTag());
		assertEquals(LocalDate.of(2026, 12, 15), afterMidnight.timestamp().toLocalDate());
	}

	@Test
	void parsesResourceAmountsOutsideRecordSection() {
		var parser = new CombatLogParser();
		for (var example : List.of(
				new ResourceExample("Restore", RecordFamily.RESTORE, "2.0"),
				new ResourceExample("Restore", RecordFamily.RESTORE, "0.0"),
				new ResourceExample("Spend", RecordFamily.SPEND, "25.0"),
				new ResourceExample("Spend", RecordFamily.SPEND, "17.0"))) {
			var line = "[19:18:22.004] [] [] [] [" + example.name()
					+ " {111}: Force {222}] (" + example.amount() + ")";
			var event = parser.parse(line);
			var payload = assertInstanceOf(ResourceEvent.class, event.payload());

			assertEquals(example.family(), payload.action());
			assertEquals("Force", payload.resourceName());
			assertEquals("222", payload.resourceIdentifier());
			assertEquals(new BigDecimal(example.amount()), payload.value());
			assertEquals("(" + example.amount() + ")", event.rawSuffix());
			assertEquals(example.amount(), event.getMisc());
		}
	}

	@Test
	void parsesNestedDamageSuffixAndThreat() {
		var line = "[19:18:25.761] [] [] [] [ApplyEffect {111}: Damage {222}] "
				+ "(25676* ~21195 energy {333} -shield {444} (15498 absorbed {555})) <25676.0>";
		var event = new CombatLogParser().parse(line);

		assertEquals("Damage", assertInstanceOf(EffectChange.class, event.payload()).effectName());
		assertEquals("(25676* ~21195 energy {333} -shield {444} (15498 absorbed {555}))", event.rawSuffix());
		assertEquals("25676* ~21195 energy {333} -shield {444} (15498 absorbed {555})", event.getMisc());
		assertEquals(new BigDecimal("25676.0"), event.threat());
	}

	@Test
	void parsesEffectChangeWithIdentifierButNoName() {
		var line = "[19:37:51.802] [] [=] [ {222}] [RemoveEffect {111}:  {222}]";
		var event = new CombatLogParser().parse(line);
		var payload = assertInstanceOf(EffectChange.class, event.payload());

		assertEquals(RecordFamily.REMOVE_EFFECT, payload.actionFamily());
		assertEquals("", payload.effectName());
		assertEquals("222", payload.effectIdentifier());
		assertNull(event.ability().displayName());
		assertEquals("222", event.ability().identifier());
		assertEquals("222", event.getEffect().getEffectId());
		assertThrows(CombatlogParserException.class,
				() -> new CombatLogParser().parse(line.replace(":  {222}", ": ")));
	}

	@Test
	void parsesEffectNamesContainingSquareBrackets() {
		var parser = new CombatLogParser();
		for (var action : List.of("ApplyEffect", "RemoveEffect")) {
			for (var name : List.of("Asleep [Any]", "Armor Melt [Any]")) {
				var prefix = "[21:56:07.627] [] [] [] [" + action + " {111}: " + name + " {222}]";
				for (var suffix : List.of("", " (1 charges {333})")) {
					var event = parser.parse(prefix + suffix);
					var effect = assertInstanceOf(EffectChange.class, event.payload());
					assertEquals(name, effect.effectName());
					assertEquals("222", effect.effectIdentifier());
					assertEquals(name, event.getEffect().getEffect());
					assertEquals("222", event.getEffect().getEffectId());
					assertEquals(suffix.isEmpty() ? null : suffix.substring(1), event.rawSuffix());
				}
			}
		}
	}

	@Test
	void rejectsUnbalancedBracketsInRecordSection() {
		var parser = new CombatLogParser();
		var prefix = "[21:56:07.627] [] [] [] [ApplyEffect {111}: ";
		assertThrows(CombatlogParserException.class, () -> parser.parse(prefix + "Armor Melt [Any {222}]"));
		assertThrows(CombatlogParserException.class, () -> parser.parse(prefix + "Armor Melt Any] {222}]"));
	}

	@Test
	void parsesAverageDurabilityWithoutRecordIdentifier() {
		var line = "[19:54:05.341] [@FixturePlayer#111111111111111|(1.00,2.00,3.00,4.00)|(1/100)] [] [] "
				+ "[Average durability] (0.997777700424)";
		var event = new CombatLogParser().parse(line, FILE_TIMESTAMP, null);
		var payload = assertInstanceOf(AverageDurability.class, event.payload());

		assertEquals(RecordFamily.AVERAGE_DURABILITY, event.recordFamily());
		assertNull(event.recordFamilyId());
		assertEquals(new BigDecimal("0.997777700424"), payload.value());
		assertEquals("(0.997777700424)", event.rawSuffix());
		assertEquals("Average durability", event.getEffect().getEvent());
		assertNull(event.getEffect().getEventId());
	}

	@Test
	void parsesPhaseEventsAndPreservesTheirRawSuffixes() throws Exception {
		var parser = new CombatLogParser();
		var records = fixtureRecords();
		var names = List.of("RaidStarted", "RaidEnded");
		var identifiers = List.of("836045448953671", "836045448953672");
		var times = List.of(LocalTime.of(21, 49, 1, 688_000_000), LocalTime.of(21, 50, 0, 943_000_000));
		for (var i = 0; i < names.size(); i++) {
			var event = parser.parse(records.get(records.size() - 2 + i), FILE_TIMESTAMP, null);
			var payload = assertInstanceOf(PhaseEvent.class, event.payload());

			assertEquals(FILE_TIMESTAMP.toLocalDate().atTime(times.get(i)), event.timestamp());
			assertEquals(RecordFamily.PHASE_EVENT, event.recordFamily());
			assertEquals("836045448953670", event.recordFamilyId());
			assertEquals(names.get(i), payload.eventName());
			assertEquals(identifiers.get(i), payload.eventIdentifier());
			assertEquals(names.get(i), event.getEffect().getEffect());
			assertEquals(identifiers.get(i), event.getEffect().getEffectId());
			assertEquals("Phase Event", event.getEffect().getEvent());
			assertEquals("836045448953670", event.getEffect().getEventId());
			assertNull(event.getEffect().getArea());
			assertNull(event.getEffect().getDifficulty());
			assertNull(event.source());
			assertNull(event.target());
			assertTrue(event.ability().isEmpty());
			assertEquals("(1837657034726222166, 348) <players: 8, difficulty: 2, nightmare: false>",
					event.rawSuffix());
			assertEquals("1837657034726222166, 348", event.getMisc());
			assertNull(event.threat());
			assertNull(event.versionTag());
		}
	}

	@Test
	void acceptsOtherPhaseSubtypesWithoutInterpretingTheirTags() {
		var parser = new CombatLogParser();
		var prefix = "[21:49:01.688] [] [] [] [Phase Event {111} Future Phase {222}]";
		for (var tag : List.of("123.5", "v7.0", "future metadata")) {
			var event = parser.parse(prefix + " <" + tag + ">");
			assertEquals("Future Phase", assertInstanceOf(PhaseEvent.class, event.payload()).eventName());
			assertEquals("<" + tag + ">", event.rawSuffix());
			assertNull(event.threat());
			assertNull(event.versionTag());
		}
	}

	@Test
	void rejectsMalformedPhaseEvents() {
		var parser = new CombatLogParser();
		var prefix = "[21:49:01.688] [] [] [] [";
		for (var record : List.of("Phase Event {111}", "Phase Event {bad} RaidStarted {222}",
				"Phase Event {111}: RaidStarted {222}", "Phase Event {111} RaidStarted",
				"Phase Event {111}  {222}", "Phase Event {111} RaidStarted {bad}")) {
			var exception = assertThrows(CombatlogParserException.class, () -> parser.parse(prefix + record + "]"));
			assertFalse(exception instanceof UnsupportedCombatLogTypeException);
		}
	}

	@Test
	void rejectsMalformedAverageDurabilityValues() {
		var parser = new CombatLogParser();
		var line = "[19:54:05.341] [] [] [] [Average durability]";
		assertThrows(CombatlogParserException.class, () -> parser.parse(line));
		assertThrows(CombatlogParserException.class, () -> parser.parse(line + " (invalid)"));
		assertThrows(CombatlogParserException.class, () -> parser.parse(line + " (0.5"));
	}

	@Test
	void rejectsMalformedResourceValuesAndUnbalancedSuffixes() {
		var parser = new CombatLogParser();
		var resource = "[19:18:22.004] [] [] [] [Restore {111}: Force {222}]";
		assertThrows(CombatlogParserException.class, () -> parser.parse(resource));
		assertThrows(CombatlogParserException.class, () -> parser.parse(resource + " (not-a-number)"));
		assertThrows(CombatlogParserException.class, () -> parser.parse(resource + " (2.0"));
		assertThrows(CombatlogParserException.class, () -> parser.parse(resource + " (2.0))"));
		assertThrows(CombatlogParserException.class, () -> parser.parse(resource + " (2.0) extra"));
		assertThrows(CombatlogParserException.class, () -> parser.parse(resource + " (2.0) <unterminated"));
	}

	@Test
	void throwsTypedExceptionForUnknownRecordTypeWithoutEchoingRawLine() throws Exception {
		var parser = new CombatLogParser();
		var unknownLine = fixtureRecords().get(2).replace("ApplyEffect {", "FutureRecord {");

		var exception = assertThrows(UnsupportedCombatLogTypeException.class,
				() -> parser.parse(unknownLine, FILE_TIMESTAMP, null));

		assertEquals("FutureRecord", exception.recordType());
		assertFalse(exception.getMessage().contains(unknownLine));
	}

	@Test
	void rejectsMalformedRecord() {
		var parser = new CombatLogParser();

		assertThrows(CombatlogParserException.class, () -> parser.parse("not a combat record", FILE_TIMESTAMP, null));
	}

	private List<String> fixtureRecords() throws Exception {
		try (var reader = new BufferedReader(
				new InputStreamReader(getClass().getResourceAsStream("/combatlogs.txt"), CHARSET))) {
			return reader.lines().toList();
		}
	}

	private record ResourceExample(String name, RecordFamily family, String amount) {
	}

}
