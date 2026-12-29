package ua.meekeyn.requiemunofficial.api;

import net.minecraft.resources.ResourceLocation;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;

/**
 * Registry of abilities written in Java.
 *
 * <p>Priority for each key: files in {@code data/<namespace>/requiem/possession_abilities/} of data packs and other
 * mods first, then the abilities registered here, then everything this mod ships itself (its integration with other
 * mods and its built-in behaviour).
 */
public final class PossessionAbilities {

    private PossessionAbilities() {
    }

    /**
     * Registers what a possessed mob does on {@code key}. Call it from your mod constructor or common setup; it is
     * thread-safe. The entity type does not have to exist, so no mod-loaded check is needed. Registering the same
     * entity type and key again replaces the previous ability.
     *
     * @param entityType    entity type id, e.g. {@code examplemod:ghoul}
     * @param key           the key that triggers the ability
     * @param cooldownTicks ticks before the key works again after a successful use, at least 1
     * @param reach         targeting distance in blocks, greater than 0 and at most 64
     * @param ability       the handler
     * @throws IllegalArgumentException if the cooldown or reach is out of range
     */
    public static void register(ResourceLocation entityType,
                                AbilityKey key,
                                int cooldownTicks,
                                double reach,
                                PossessionAbility ability) {
        PossessionAbilityManager.registerJava(entityType, key, cooldownTicks, reach, ability);
    }
}
