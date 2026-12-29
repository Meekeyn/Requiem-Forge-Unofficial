package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;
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

    @Redirect(method = {"aiStep()V", "tick()V", "m_8107_()V", "m_8119_()V"}, require = 0,
            at = @At(value = "INVOKE", target = "isNoAi()Z"))
    private boolean requiemunofficial$movePossessedParts(@Coerce Mob self) {
        return self.isNoAi() && !AlexsMobsAbilities.isPossessed(self);
    }

    @Redirect(method = {"aiStep()V", "tick()V", "m_8107_()V", "m_8119_()V"}, require = 0,
            at = @At(value = "INVOKE", target = "m_21525_()Z"))
    private boolean requiemunofficial$movePossessedPartsSrg(@Coerce Mob self) {
        return self.isNoAi() && !AlexsMobsAbilities.isPossessed(self);
    }
}
