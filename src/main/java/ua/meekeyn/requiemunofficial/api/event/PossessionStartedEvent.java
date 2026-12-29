package ua.meekeyn.requiemunofficial.api.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

/**
 * Posted on the server after a player has taken control of a mob. Not posted when a possession is restored after the
 * player logs in again. Not cancellable, see {@link PossessionAttemptEvent}.
 *
 * <p>Posted at the end of the server tick (or when the player logs out before that), when the operation that caused it is complete, so it is safe to change the
 * player's soul state or possession from here. By then something else may have happened to the player: query
 * {@link ua.meekeyn.requiemunofficial.api.RequiemApi} for the current situation.
 */
public class PossessionStartedEvent extends Event {

    private final ServerPlayer player;
    private final LivingEntity host;
    private final boolean transfer;

    public PossessionStartedEvent(ServerPlayer player, LivingEntity host, boolean transfer) {
        this.player = player;
        this.host = host;
        this.transfer = transfer;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public LivingEntity getHost() {
        return host;
    }

    /** Whether the player was carried over because the previous host turned into this mob (e.g. zombie to drowned). */
    public boolean isTransfer() {
        return transfer;
    }
}
