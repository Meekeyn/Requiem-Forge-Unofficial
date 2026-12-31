package ua.meekeyn.requiemunofficial.api.client;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import ua.meekeyn.requiemunofficial.client.ClientPossessionRenderHelper;

/** Client side part of the API. Never load this class on a dedicated server. */
public final class RequiemClientApi {

    private RequiemClientApi() {
    }

    /** The mob possessed by the local player, or {@code null} if there is none or it is not loaded yet. */
    @Nullable
    public static LivingEntity getPossessedHost() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : ClientPossessionRenderHelper.getPossessedHost(player);
    }
}
