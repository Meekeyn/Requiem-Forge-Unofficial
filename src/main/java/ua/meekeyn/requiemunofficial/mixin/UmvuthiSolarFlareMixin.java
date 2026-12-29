package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Сонячний спалах Умвуті відкидає всіх поруч, тож жбурляв і гравця, що сидить у самому Умвуті. */
@Pseudo
@Mixin(targets = "com.bobmowzie.mowziesmobs.server.entity.umvuthana.EntityUmvuthi$SolarFlareAbility", remap = false)
public abstract class UmvuthiSolarFlareMixin {

    @Redirect(method = "beginSection", require = 0, at = @At(value = "INVOKE",
            target = "setDeltaMovement(DDD)V"))
    private void requiemunofficial$doNotThrowPossessor(LivingEntity hit, double x, double y, double z) {
        if (!(CompatReflection.get(this, "getUser") instanceof Entity user)
                || !PossessionManager.isPossessorHostCollisionPair(hit, user)) {
            hit.setDeltaMovement(x, y, z);
        }
    }

    @Redirect(method = "beginSection", require = 0, at = @At(value = "INVOKE",
            target = "m_20334_(DDD)V"))
    private void requiemunofficial$doNotThrowPossessorSrg(LivingEntity hit, double x, double y, double z) {
        if (!(CompatReflection.get(this, "getUser") instanceof Entity user)
                || !PossessionManager.isPossessorHostCollisionPair(hit, user)) {
            hit.setDeltaMovement(x, y, z);
        }
    }
}
