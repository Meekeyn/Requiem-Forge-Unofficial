package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Одержимий дракон Ice and Fire не засинає під гравцем, а його рев не послаблює самого гравця. */
@Pseudo
@Mixin(targets = "com.iafenvoy.iceandfire.entity.EntityDragonBase", remap = false)
public abstract class IceAndFireDragonMixin {

    @Inject(method = {"setInSittingPose(Z)V", "m_21837_(Z)V"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void requiemunofficial$stayAwake(boolean sleeping, CallbackInfo ci) {
        if (sleeping && PossessionManager.getPossessorId((LivingEntity) (Object) this) != null) {
            ci.cancel();
        }
    }

    @Redirect(method = "roar()V", require = 0, at = @At(value = "INVOKE",
            target = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private boolean requiemunofficial$sparePossessor(LivingEntity listener, MobEffectInstance effect) {
        return !PossessionManager.isPossessorHostCollisionPair(listener, (Entity) (Object) this)
                && listener.addEffect(effect);
    }

    @Redirect(method = "roar()V", require = 0, at = @At(value = "INVOKE",
            target = "m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private boolean requiemunofficial$sparePossessorSrg(LivingEntity listener, MobEffectInstance effect) {
        return !PossessionManager.isPossessorHostCollisionPair(listener, (Entity) (Object) this)
                && listener.addEffect(effect);
    }
}
