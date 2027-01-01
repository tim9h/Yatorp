package dev.tim9h.swtor.parser.bean;

public sealed interface CombatEventPayload
		permits EffectChange, StateEvent, AreaEntered, DisciplineChanged, ResourceEvent, AverageDurability, PhaseEvent {
}
