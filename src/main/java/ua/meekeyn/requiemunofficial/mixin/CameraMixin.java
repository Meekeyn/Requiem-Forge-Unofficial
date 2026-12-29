package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ua.meekeyn.requiemunofficial.client.ClientPossessionCamera;

/** Forge 1.20.1 не має події відстані камери. */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    private Entity entity;

    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private double requiemunofficial$zoomForLargeBody(double requested) {
        return ClientPossessionCamera.distance(entity, requested);
    }
}
