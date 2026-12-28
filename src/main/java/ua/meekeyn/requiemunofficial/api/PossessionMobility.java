package ua.meekeyn.requiemunofficial.api;

import java.util.function.Function;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.common.possession.EntityMobilityManager;

/**
 * Registry of movement profiles for possessed mobs.
 *
 * <p>Priority: {@code entity_mobility.json} datapack entries, then profiles registered with
 * {@link #registerProfile}, then resolvers in registration order, then automatic detection.
 *
 * <p>Movement is predicted by the client: register from code that runs on both sides (the mod constructor or common
 * setup), never from server-only code.
 */
public final class PossessionMobility {

    private PossessionMobility() {
    }

    /**
     * Registers a fixed profile for an entity type. The type does not have to exist. Registering the same type again
     * replaces the previous profile.
     */
    public static void registerProfile(ResourceLocation entityType, MobilityProfile profile) {
        EntityMobilityManager.registerApiProfile(entityType, profile);
    }

    /**
     * Registers a resolver for profiles that depend on the individual entity. It is called several times per tick on
     * both sides, so it must be fast, free of side effects and use only data synced to the client.
     *
     * @param resolver returns the profile of the entity, or {@code null} if it does not handle that entity
     */
    public static void registerResolver(Function<LivingEntity, @Nullable MobilityProfile> resolver) {
        EntityMobilityManager.registerApiResolver(resolver);
    }
}
