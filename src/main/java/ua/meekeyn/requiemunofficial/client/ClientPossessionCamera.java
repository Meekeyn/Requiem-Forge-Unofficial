package ua.meekeyn.requiemunofficial.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Вид від третьої особи у великому тілі: зі звичайних 4 блоків камера опинилася б усередині дракона. */
public final class ClientPossessionCamera {

    private static final float LARGE_BODY = 2.5F;
    private static final float MAX_DISTANCE = 32.0F;

    private ClientPossessionCamera() {
    }

    /** Відстань камери, яку просить гра, з урахуванням розміру тіла (викликається з CameraMixin). */
    public static double distance(net.minecraft.world.entity.Entity viewer, double requested) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || viewer != minecraft.player) {
            return requested;
        }
        LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(minecraft.player);
        if (host == null || host.getBbWidth() <= LARGE_BODY && host.getBbHeight() <= LARGE_BODY * 1.5F) {
            return requested;
        }
        float wanted = Math.min(MAX_DISTANCE, Math.max(host.getBbWidth(), host.getBbHeight()) * 1.25F + 3.0F);
        return Math.max(requested, wanted);
    }
}
