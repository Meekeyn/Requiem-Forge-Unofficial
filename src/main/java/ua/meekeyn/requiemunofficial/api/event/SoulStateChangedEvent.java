package ua.meekeyn.requiemunofficial.api.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.Event;
import ua.meekeyn.requiemunofficial.api.PlayerSoulState;

/**
 * Posted on the server once for every change of a player's soul state. Not posted when data is loaded
 * or copied without a change.
 *
 * <p>When a remnant dies and respawns as a ghost, the change to {@link PlayerSoulState#VAGRANT} is posted after the
 * respawn, with the new player entity, so a menu can be opened from here. When the soul enters a mob instead of
 * dying, {@link PossessionStartedEvent} follows.
 *
 * <p>Posted at the end of the server tick (or when the player logs out before that), when the operation that caused it is complete, so it is safe to change the
 * player's soul state or possession from here. By then something else may have happened to the player: query
 * {@link ua.meekeyn.requiemunofficial.api.RequiemApi} for the current situation.
 */
public class SoulStateChangedEvent extends Event {

    private final ServerPlayer player;
    private final PlayerSoulState oldState;
    private final PlayerSoulState newState;

    public SoulStateChangedEvent(ServerPlayer player, PlayerSoulState oldState, PlayerSoulState newState) {
        this.player = player;
        this.oldState = oldState;
        this.newState = newState;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public PlayerSoulState getOldState() {
        return oldState;
    }

    public PlayerSoulState getNewState() {
        return newState;
    }
}
