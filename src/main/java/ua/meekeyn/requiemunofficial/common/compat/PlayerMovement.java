package ua.meekeyn.requiemunofficial.common.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;

import java.util.Map;
import java.util.WeakHashMap;

/** Переміщення гравця за останній тік: сервер 1.20.1 не тримає його клієнтську швидкість. */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class PlayerMovement {
    private static final Map<ServerPlayer, Vec3[]> TRACKED = new WeakHashMap<>();

    private PlayerMovement() {
    }

    public static Vec3 of(ServerPlayer player) {
        Vec3[] tracked = TRACKED.get(player);
        return tracked == null ? Vec3.ZERO : tracked[1];
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Vec3 position = player.position();
        Vec3[] tracked = TRACKED.get(player);
        TRACKED.put(player, new Vec3[]{position, tracked == null ? Vec3.ZERO : position.subtract(tracked[0])});
    }

    @SubscribeEvent
    public static void onTeleport(PlayerEvent.PlayerChangedDimensionEvent event) {
        TRACKED.remove(event.getEntity());
    }
}
