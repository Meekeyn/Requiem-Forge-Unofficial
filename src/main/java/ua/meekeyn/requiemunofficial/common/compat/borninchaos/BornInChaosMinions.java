package ua.meekeyn.requiemunofficial.common.compat.borninchaos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionSummons;

/**
 * Помічники, яких прикликає сам мод (клавішею чи від поранення тіла). Мод ставить їх як звичайних ворогів гравця,
 * тож позначаємо їх союзниками одержимого тіла. Лише серверний потік.
 */
final class BornInChaosMinions {

    private static final int LIFETIME = 600;
    private static final double RADIUS = 5.0D;

    private static final Map<ResourceLocation, Set<ResourceLocation>> MINIONS = minions();
    /** Не null, доки виконується здібність: туди потрапляють щойно прикликані. */
    @Nullable
    private static List<Mob> collected;

    private BornInChaosMinions() {
    }

    /** Виконує процедуру мода й повертає тих, кого вона прикликала. */
    static List<Mob> collect(Runnable procedure) {
        List<Mob> summoned = new ArrayList<>();
        collected = summoned;
        try {
            procedure.run();
        } finally {
            collected = null;
        }
        return summoned;
    }

    /** Має виконатися раніше за PossessionSummons, який веде облік уже позначених. */
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof Mob mob) || mob.getSpawnType() != MobSpawnType.MOB_SUMMONED) {
            return;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (MINIONS.values().stream().noneMatch(types -> types.contains(type))) {
            return;
        }
        for (Mob body : level.getEntitiesOfClass(Mob.class, new AABB(mob.position(), mob.position()).inflate(RADIUS))) {
            UUID owner = body == mob ? null : PossessionManager.getPossessorId(body);
            if (owner != null && MINIONS.getOrDefault(BuiltInRegistries.ENTITY_TYPE.getKey(body.getType()), Set.of())
                    .contains(type)) {
                PossessionSummons.adopt(mob, owner, LIFETIME);
                if (collected != null) {
                    collected.add(mob);
                }
                return;
            }
        }
    }

    private static Map<ResourceLocation, Set<ResourceLocation>> minions() {
        Map<ResourceLocation, Set<ResourceLocation>> map = new HashMap<>();
        for (String suffix : List.of("", "_not_despawn")) {
            put(map, "bonescaller" + suffix, "baby_skeleton_minion");
            put(map, "supreme_bonescaller" + suffix, "bone_imp_minion");
        }
        put(map, "supreme_bonescaller_stage_2", "bone_imp_minion");
        put(map, "spirit_guide", "spirit_guide_assistant");
        put(map, "dire_hound_leader", "dread_hound");
        put(map, "swarmer", "corpse_fly");
        put(map, "mother_spider", "baby_spider");
        put(map, "phantom_creeper", "phantom_creeper_copy");
        put(map, "krampus", "krampus_henchman");
        put(map, "sir_pumpkinhead", "mr_pumpkin");
        put(map, "sir_pumpkinhead_without_horse", "mr_pumpkin");
        for (String lord : List.of("lord_pumpkinhead", "lord_pumpkinhead_withouta_horse", "lord_pumpkinhead_head")) {
            put(map, lord, "pumpkin_bomb", "mrs_pumpkin", "pumpkin_bruiser", "pumpkin_dunce", "senor_pumpkin");
        }
        for (String missionary : List.of("missioner", "missionary_raider")) {
            put(map, missionary, "door_knight", "zombie_bruiser", "decrepit_skeleton", "baby_skeleton",
                    "siamese_skeletons", "decaying_zombie", "zombie_lumberjack", "zombie_fisherman", "minecraft:zombie_villager");
        }
        return map;
    }

    private static void put(Map<ResourceLocation, Set<ResourceLocation>> map, String body, String... types) {
        map.put(BornInChaosAbilities.id(body), Set.copyOf(java.util.Arrays.stream(types)
                .map(type -> type.contains(":") ? ResourceLocation.parse(type) : BornInChaosAbilities.id(type))
                .toList()));
    }
}
