package ua.meekeyn.requiemunofficial.api.event;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import ua.meekeyn.requiemunofficial.api.AbilityKey;

/**
 * Posted on the server when a possessing player presses the attack or ability key and it is off cooldown, before
 * anything is executed. Cancel it to prevent the action; its cooldown does not start then. It is posted even if the
 * mob has no ability for the key or there is nothing to hit.
 */
@Cancelable
public class PossessedActionEvent extends Event {

    private final ServerPlayer player;
    private final LivingEntity host;
    private final AbilityKey key;

    public PossessedActionEvent(ServerPlayer player, LivingEntity host, AbilityKey key) {
        this.player = player;
        this.host = host;
        this.key = key;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public LivingEntity getHost() {
        return host;
    }

    public AbilityKey getKey() {
        return key;
    }
}
