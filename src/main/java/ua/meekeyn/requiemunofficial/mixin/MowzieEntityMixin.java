package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Боси Mowzie's Mobs щотіку відштовхують усіх поруч, тож тіло тягло власного гравця вбік (Frostmaw має свою версію).
 * Без мода класів немає, тому Pseudo і require = 0.
 */
@Pseudo
@Mixin(targets = {
        "com.bobmowzie.mowziesmobs.server.entity.MowzieEntity",
        "com.bobmowzie.mowziesmobs.server.entity.frostmaw.EntityFrostmaw"
}, remap = false)
public abstract class MowzieEntityMixin {

    @Redirect(method = "repelEntities(FFFF)V", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(DDD)V"))
    private void requiemunofficial$doNotRepelPossessor(Entity other, double x, double y, double z) {
        if (!PossessionManager.isPossessorHostCollisionPair(other, (Entity) (Object) this)) {
            other.setDeltaMovement(x, y, z);
        }
    }

    @Redirect(method = "repelEntities(FFFF)V", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;m_20334_(DDD)V"))
    private void requiemunofficial$doNotRepelPossessorSrg(Entity other, double x, double y, double z) {
        if (!PossessionManager.isPossessorHostCollisionPair(other, (Entity) (Object) this)) {
            other.setDeltaMovement(x, y, z);
        }
    }

    /** MowzieEntity перевизначає push без super, тому загальна заборона з EntityMixin тут не діє. */
    @Inject(method = {"push(Lnet/minecraft/world/entity/Entity;)V", "m_7334_(Lnet/minecraft/world/entity/Entity;)V"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void requiemunofficial$doNotPushPossessor(Entity other, CallbackInfo ci) {
        if (PossessionManager.isPossessorHostCollisionPair((Entity) (Object) this, other)) {
            ci.cancel();
        }
    }
}
