package ua.meekeyn.requiemunofficial.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Вид від третьої особи у великому тілі: зі звичайних 4 блоків камера опинилася б усередині дракона. */
@EventBusSubscriber(modid = RequiemUnofficial.MODID, value = Dist.CLIENT)
public final class ClientPossessionCamera {

    private static final float LARGE_BODY = 2.5F;
    private static final float MAX_DISTANCE = 32.0F;

    private ClientPossessionCamera() {
    }

    @SubscribeEvent
    public static void onCameraDistance(CalculateDetachedCameraDistanceEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || event.getCamera().getEntity() != minecraft.player) {
            return;
        }
        LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(minecraft.player);
        if (host == null || host.getBbWidth() <= LARGE_BODY && host.getBbHeight() <= LARGE_BODY * 1.5F) {
            return;
        }
        float wanted = Math.min(MAX_DISTANCE, Math.max(host.getBbWidth(), host.getBbHeight()) * 1.25F + 3.0F);
        event.setDistance(Math.max(event.getDistance(), wanted / event.getEntityScalingFactor()));
    }
}
