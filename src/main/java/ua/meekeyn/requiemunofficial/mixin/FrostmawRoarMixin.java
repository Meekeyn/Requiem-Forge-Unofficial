package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Рев фростмо здуває всіх попереду, зокрема й гравця, що сидить у самому фростмо. */
@Pseudo
@Mixin(targets = "com.bobmowzie.mowziesmobs.server.entity.frostmaw.EntityFrostmaw", remap = false)
public abstract class FrostmawRoarMixin {

    @Redirect(method = "doRoarEffects", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void requiemunofficial$doNotBlowPossessor(LivingEntity hit, Vec3 motion) {
        if (!PossessionManager.isPossessorHostCollisionPair(hit, (Entity) (Object) this)) {
            hit.setDeltaMovement(motion);
        }
    }

    @Redirect(method = "doRoarEffects", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;m_20256_(Lnet/minecraft/world/phys/Vec3;)V"))
    private void requiemunofficial$doNotBlowPossessorSrg(LivingEntity hit, Vec3 motion) {
        if (!PossessionManager.isPossessorHostCollisionPair(hit, (Entity) (Object) this)) {
            hit.setDeltaMovement(motion);
        }
    }
}
