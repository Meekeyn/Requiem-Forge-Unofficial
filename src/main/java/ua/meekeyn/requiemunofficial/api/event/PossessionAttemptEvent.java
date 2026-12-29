package ua.meekeyn.requiemunofficial.api.event;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * Posted on the server when a ghost is about to possess a mob or return to its own body. Cancel it to prevent that,
 * for example because the ghost has been captured.
 *
 * <p>An in-game possession posts it twice: with {@link Phase#START} when the player clicks the target and with
 * {@link Phase#COMPLETE} right before the possession happens a moment later. Everything else (commands, the API,
 * mod mechanics, returning to one's own body) posts only {@link Phase#COMPLETE}. To block possession, cancel the event
 * whatever the phase is; apply side effects only on {@code COMPLETE}.
 *
 * <p>The normal checks have already passed. Not posted when a possession is restored after a login or transferred
 * because the host turned into another mob.
 *
 * <p>It is also posted when a player is about to enter a new mob on death or through a totem. Nothing has changed at that
 * point: the player is still a (dying) remnant or still possesses the old host. If it is cancelled, the player or the
 * old host dies normally and the totem is not used up.
 *
 * <p>This event is posted in the middle of game logic: do not change the player's soul state or possession from it.
 */
@Cancelable
public class PossessionAttemptEvent extends Event {

    public enum Phase {
        START,
        COMPLETE
    }

    private final ServerPlayer player;
    private final LivingEntity target;
    private final Phase phase;
    @Nullable
    private Component message;

    public PossessionAttemptEvent(ServerPlayer player, LivingEntity target, Phase phase) {
        this.player = player;
        this.target = target;
        this.phase = phase;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public Phase getAttemptPhase() {
        return phase;
    }

    @Nullable
    public Component getMessage() {
        return message;
    }

    /** Sets the chat message shown to the player if the event is cancelled. There is none by default. */
    public void setMessage(@Nullable Component message) {
        this.message = message;
    }
}
