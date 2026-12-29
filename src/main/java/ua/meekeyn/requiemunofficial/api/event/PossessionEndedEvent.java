package ua.meekeyn.requiemunofficial.api.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * Posted on the server after a player has stopped possessing a mob, whatever the reason: release, death of the host,
 * being cured, or the host turning into another mob. Logging out does not end a possession, so it does not post this.
 *
 * <p>Posted at the end of the server tick (or when the player logs out before that), when the operation that caused it is complete, so it is safe to change the
 * player's soul state or possession from here. By then something else may have happened to the player: query
 * {@link ua.meekeyn.requiemunofficial.api.RequiemApi} for the current situation.
 */
public class PossessionEndedEvent extends Event {

    private final ServerPlayer player;
    @Nullable
    private final LivingEntity host;
    private final boolean transfer;

    public PossessionEndedEvent(ServerPlayer player, @Nullable LivingEntity host, boolean transfer) {
        this.player = player;
        this.host = host;
        this.transfer = transfer;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    /** The former host, possibly dead or already removed from the world; {@code null} if it could not be found. */
    @Nullable
    public LivingEntity getHost() {
        return host;
    }

    /** Whether the player moved on to the mob this one turned into; {@link PossessionStartedEvent} follows. */
    public boolean isTransfer() {
        return transfer;
    }
}
