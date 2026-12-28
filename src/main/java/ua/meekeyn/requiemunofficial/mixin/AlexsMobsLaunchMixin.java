package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Удари цих тіл по площі підкидають усіх поруч, зокрема й гравця, що сидить у самому тілі. */
@Pseudo
@Mixin(targets = {
        "com.github.alexthe666.alexsmobs.entity.EntityCachalotWhale",
        "com.github.alexthe666.alexsmobs.entity.EntityDropBear",
        "com.github.alexthe666.alexsmobs.entity.EntityElephant",
        "com.github.alexthe666.alexsmobs.entity.EntityRhinoceros",
        "com.github.alexthe666.alexsmobs.entity.EntityRockyRoller",
        "com.github.alexthe666.alexsmobs.entity.EntityVoidWorm",
        "com.github.alexthe666.alexsmobs.entity.EntityWarpedMosco"
}, remap = false)
public abstract class AlexsMobsLaunchMixin {

    @Inject(method = "launch(Lnet/minecraft/world/entity/Entity;Z)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void requiemunofficial$doNotLaunchPossessor(Entity hit, boolean huge, CallbackInfo ci) {
        requiemunofficial$spare(hit, ci);
    }

    @Inject(method = "launch(Lnet/minecraft/world/entity/Entity;FF)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void requiemunofficial$doNotFlingPossessor(Entity hit, float angle, float scale, CallbackInfo ci) {
        requiemunofficial$spare(hit, ci);
    }

    /** Зілля з рога носоріг накладає, навіть якщо сам удар скасовано. */
    @Inject(method = "attackWithPotion", at = @At("HEAD"), cancellable = true, require = 0)
    private void requiemunofficial$doNotPoisonPossessor(LivingEntity hit, float damage, CallbackInfo ci) {
        requiemunofficial$spare(hit, ci);
    }

    private void requiemunofficial$spare(Entity hit, CallbackInfo ci) {
        if (PossessionManager.isPossessorHostCollisionPair((Entity) (Object) this, hit)) {
            ci.cancel();
        }
    }
}
