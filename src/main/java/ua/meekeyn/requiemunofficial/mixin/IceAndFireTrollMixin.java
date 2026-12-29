package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Троль Ice and Fire кам'яніє на сонці; одержимий не кам'яніє, бо інакше гравець утратив би тіло. */
@Pseudo
@Mixin(targets = "com.iafenvoy.iceandfire.entity.EntityTroll", remap = false)
public abstract class IceAndFireTrollMixin {

    @Redirect(method = {"aiStep()V", "m_8107_()V"}, require = 0, at = @At(value = "INVOKE",
            target = "canSeeSky(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean requiemunofficial$keepPossessedTroll(Level level, BlockPos pos) {
        return PossessionManager.getPossessorId((LivingEntity) (Object) this) == null && level.canSeeSky(pos);
    }

    @Redirect(method = {"aiStep()V", "m_8107_()V"}, require = 0, at = @At(value = "INVOKE",
            target = "m_45527_(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean requiemunofficial$keepPossessedTrollSrg(Level level, BlockPos pos) {
        return PossessionManager.getPossessorId((LivingEntity) (Object) this) == null && level.canSeeSky(pos);
    }
}
