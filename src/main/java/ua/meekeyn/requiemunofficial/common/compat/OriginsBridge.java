package ua.meekeyn.requiemunofficial.common.compat;

import io.github.edwinmindcraft.origins.api.capabilities.IOriginContainer;
import io.github.edwinmindcraft.origins.api.origin.Origin;
import io.github.edwinmindcraft.origins.api.origin.OriginLayer;
import io.github.edwinmindcraft.origins.api.registry.OriginsDynamicRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Прямые обращения к API Origins. Не вызывать, если Origins не загружен. */
final class OriginsBridge {

    private static final String LAYER = "Layer";
    private static final String ORIGIN = "Origin";
    private static final String INITIAL_ORIGINS = "RequiemInitialOrigins";
    private static final ResourceLocation SOUL_LAYER = new ResourceLocation(RequiemUnofficial.MODID, "soul_type");
    private static final ResourceLocation VAGRANT = new ResourceLocation(RequiemUnofficial.MODID, "vagrant");

    private OriginsBridge() {
    }

    private static Optional<IOriginContainer> container(ServerPlayer player) {
        return IOriginContainer.get(player).resolve();
    }

    private static ListTag snapshot(IOriginContainer container) {
        ListTag list = new ListTag();
        for (Map.Entry<ResourceKey<OriginLayer>, ResourceKey<Origin>> entry : container.getOrigins().entrySet()) {
            if (SOUL_LAYER.equals(entry.getKey().location())) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString(LAYER, entry.getKey().location().toString());
            tag.putString(ORIGIN, entry.getValue().location().toString());
            list.add(tag);
        }
        return list;
    }

    static ListTag current(ServerPlayer player) {
        return container(player).map(OriginsBridge::snapshot).orElseGet(ListTag::new);
    }

    static ListTag swapToVagrant(ServerPlayer player) {
        Optional<IOriginContainer> container = container(player);
        if (container.isEmpty()) {
            return new ListTag();
        }
        ListTag snapshot = snapshot(container.get());
        ResourceKey<Origin> vagrant = ResourceKey.create(OriginsDynamicRegistries.ORIGINS_REGISTRY, VAGRANT);
        List<ResourceKey<OriginLayer>> layers = new ArrayList<>(container.get().getOrigins().keySet());
        for (ResourceKey<OriginLayer> layer : layers) {
            if (!SOUL_LAYER.equals(layer.location())) {
                container.get().setOrigin(layer, vagrant);
            }
        }
        container.get().synchronize();
        return snapshot;
    }

    static void restore(ServerPlayer player, ListTag snapshot) {
        Optional<IOriginContainer> container = container(player);
        if (container.isEmpty()) {
            return;
        }
        for (Tag raw : snapshot) {
            CompoundTag entry = (CompoundTag) raw;
            ResourceLocation layer = ResourceLocation.tryParse(entry.getString(LAYER));
            ResourceLocation origin = ResourceLocation.tryParse(entry.getString(ORIGIN));
            if (layer == null || origin == null || SOUL_LAYER.equals(layer)) {
                continue;
            }
            container.get().setOrigin(
                    ResourceKey.create(OriginsDynamicRegistries.LAYERS_REGISTRY, layer),
                    ResourceKey.create(OriginsDynamicRegistries.ORIGINS_REGISTRY, origin));
        }
        container.get().synchronize();
    }

    static ListTag initial(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        return persisted.getList(INITIAL_ORIGINS, Tag.TAG_COMPOUND).copy();
    }

    static void recordInitialIfMissing(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        if (persisted.contains(INITIAL_ORIGINS, Tag.TAG_LIST)) {
            return;
        }
        Optional<IOriginContainer> container = container(player);
        if (container.isEmpty() || !container.get().hasAllOrigins()) {
            return;
        }
        ListTag snapshot = snapshot(container.get());
        // Не запоминаем бродягу: настоящим стартовым выбором считается только то, что игрок выбрал сам.
        for (Tag raw : snapshot) {
            if (VAGRANT.toString().equals(((CompoundTag) raw).getString(ORIGIN))) {
                return;
            }
        }
        persisted.put(INITIAL_ORIGINS, snapshot);
        root.put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, persisted);
    }
}
