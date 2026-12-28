package ua.meekeyn.requiemunofficial.common.compat.alexsmobs;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;

/** Власні здібності мобів Alex's Mobs (alexsmobs). Викликається, лише якщо мод встановлено. */
public final class AlexsMobsAbilities {

    private static final int MAX_SEGMENTS = 64;

    private AlexsMobsAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar.sameBody(AlexsMobsAbilities::isOwnSegment);
    }

    /** Сегменти хробака порожнечі, багатоніжки тощо — окремі LivingEntity, з'єднані ланцюжком getParent(). */
    private static boolean isOwnSegment(LivingEntity host, LivingEntity entity) {
        Object current = entity;
        for (int i = 0; i < MAX_SEGMENTS && current instanceof LivingEntity segment && isSegment(segment); i++) {
            current = CompatReflection.get(segment, "getParent");
            if (current == host) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSegment(LivingEntity entity) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id.getNamespace().equals("alexsmobs")
                && (id.getPath().endsWith("_part") || id.getPath().equals("centipede_body")
                || id.getPath().equals("centipede_tail"));
    }
}
