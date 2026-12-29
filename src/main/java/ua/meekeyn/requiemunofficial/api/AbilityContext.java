package ua.meekeyn.requiemunofficial.api;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;

/**
 * Everything a {@link PossessionAbility} needs to know about one key press.
 *
 * @param player the possessing player
 * @param host   the possessed mob; use it as the owner/attacker of whatever the ability creates
 * @param target the visible entity the player aims at within {@code reach}, or {@code null}. It has already passed
 *               {@link #canAffect}
 * @param key    the key that was pressed
 * @param reach  the reach the ability was registered with, in blocks
 */
public record AbilityContext(ServerPlayer player,
                             LivingEntity host,
                             @Nullable LivingEntity target,
                             AbilityKey key,
                             double reach) {

    /**
     * Whether this ability may affect {@code entity}. Use it to filter the victims of area effects. Returns
     * {@code false} for the host, the possessor, dead entities, spectators, creative players, free ghosts, anything
     * riding with the host, and for players (or mobs possessed by players) protected by the PvP setting or team rules.
     */
    public boolean canAffect(LivingEntity entity) {
        return PossessionAbilityManager.canAffect(player, host, entity);
    }
}
