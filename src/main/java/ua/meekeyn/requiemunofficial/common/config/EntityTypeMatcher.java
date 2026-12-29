package ua.meekeyn.requiemunofficial.common.config;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** Сопоставление типа сущности со списком из конфига: "modid:name" или "#modid:tag". */
public final class EntityTypeMatcher {

    private EntityTypeMatcher() {
    }

    public static boolean matches(EntityType<?> type, List<? extends String> entries) {
        if (entries == null || entries.isEmpty()) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(type);
        for (String raw : entries) {
            if (raw == null) {
                continue;
            }
            String entry = raw.trim();
            if (entry.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(entry.substring(1));
                if (tagId != null && type.is(TagKey.create(Registries.ENTITY_TYPE, tagId))) {
                    return true;
                }
            } else if (id != null && id.toString().equals(entry)) {
                return true;
            }
        }
        return false;
    }
}
