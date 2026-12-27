package forge.game.event;

/**
 * Combat damage (announced by {@link GameEventCombatDamage}) has just been dealt; creatures it killed
 * are still on the battlefield. Lets a GUI show the damage before they go to the graveyard.
 */
public record GameEventCombatDamageDealt() implements GameEvent {
    @Override
    public <T> T visit(IGameEventVisitor<T> visitor) {
        return visitor.visit(this);
    }

    @Override
    public String toString() {
        return "Combat damage dealt";
    }
}
