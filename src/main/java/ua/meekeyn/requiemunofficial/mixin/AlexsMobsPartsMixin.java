package ua.meekeyn.requiemunofficial.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import ua.meekeyn.requiemunofficial.common.compat.alexsmobs.AlexsMobsAbilities;

/**
 * Частини цих тіл мод розставляє лише без NoAi, а в одержимого тіла ШІ вимкнено: голова кита лишалася в точці 0, 0, 0,
 * і відлуння, без якого він не розганяється, вилітало звідти.
 */
@Pseudo
@Mixin(targets = {
        "com.github.alexthe666.alexsmobs.entity.EntityCachalotWhale",
        "com.github.alexthe666.alexsmobs.entity.EntityGiantSquid",
        "com.github.alexthe666.alexsmobs.entity.EntityLaviathan"
}, remap = false)
public abstract class AlexsMobsPartsMixin {

    @ModifyExpressionValue(method = {"aiStep()V", "tick()V"}, require = 0,
            at = @At(value = "INVOKE", target = "isNoAi()Z"))
    private boolean requiemunofficial$movePossessedParts(boolean noAi) {
        return noAi && !AlexsMobsAbilities.isPossessed((Mob) (Object) this);
    }
}
