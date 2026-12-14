package dev.tim9h.swtor.parser.bean;

import java.util.Objects;

public record Actor(String entityId, String entityInstanceId, Kind kind, String displayName,
		String companion, String companionId, String companionInstanceId, Position position, Double orientation,
		Integer currentHealth, Integer maximumHealth, Integer currentResource, Integer maximumResource) {

	public enum Kind {
		PLAYER,
		NPC
	}

	public record Position(double x, double y, double z) {
	}

	public Actor {
		Objects.requireNonNull(entityId);
		Objects.requireNonNull(kind);
		Objects.requireNonNull(position);
	}

	public static Actor fromEntity(Entity entity) {
		Objects.requireNonNull(entity);
		if (entity.isEmpty() || entity.isEquals()) {
			return null;
		}
		if (entity.getId() == null) {
			throw new IllegalArgumentException("Entity is missing its numeric identifier");
		}
		return new Actor(entity.getId(), entity.getId2(), entity.isPlayer() ? Kind.PLAYER : Kind.NPC,
				entity.getName(), entity.getCompanion(), entity.getCompanionId(), entity.getCompanionId2(),
				new Position(entity.getCoordX(), entity.getCoordY(), entity.getCoordA()), (double) entity.getCoordB(),
				entity.getValue0(), entity.getValue1(), null, null);
	}
}
