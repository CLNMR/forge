package forge.game.event;

import java.util.Map;

import forge.game.GameEntityView;
import forge.game.card.CardView;

/**
 * Combat damage is about to be dealt. Maps each attacker that deals damage to what it strikes:
 * its first blocker, or the player, planeswalker or battle it attacks. Lets a GUI show the blow
 * before the damage (and any creature dying from it) is applied.
 */
public record GameEventCombatDamage(Map<CardView, GameEntityView> strikes) implements GameEvent {
    @Override
    public <T> T visit(IGameEventVisitor<T> visitor) {
        return visitor.visit(this);
    }

    @Override
    public String toString() {
        return "Combat damage: " + strikes;
    }
}
