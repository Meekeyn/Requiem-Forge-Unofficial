package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Ці тіла Alex's Mobs перевизначають push без super і щотіку додавали власну швидкість гравцеві всередині:
 * він розганявся без кінця. Загальна заборона з EntityMixin тут не діє.
 */
@Pseudo
@Mixin(targets = {
        "com.github.alexthe666.alexsmobs.entity.EntityRockyRoller",
        "com.github.alexthe666.alexsmobs.entity.EntityTerrapin",
        "com.github.alexthe666.alexsmobs.entity.EntityLaviathan"
}, remap = false)
public abstract class AlexsMobsPushMixin {

    @Inject(method = {"push(Lnet/minecraft/world/entity/Entity;)V", "m_7334_(Lnet/minecraft/world/entity/Entity;)V"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void requiemunofficial$doNotPushPossessor(Entity other, CallbackInfo ci) {
        if (PossessionManager.isPossessorHostCollisionPair((Entity) (Object) this, other)) {
            ci.cancel();
        }
    }
}
