package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Духи Born in Chaos зникають під сонцем; одержимий дух лишається, бо інакше гравець утратив би тіло. */
@Pseudo
@Mixin(targets = {
        "net.mcreator.borninchaosv.procedures.DarcGonProcedure",
        "net.mcreator.borninchaosv.procedures.SpiritGonProcedure",
        "net.mcreator.borninchaosv.procedures.NightmareStalkerGonProcedure"
}, remap = false)
public abstract class BornInChaosSunlightMixin {

    @Redirect(method = "execute", require = 0, at = @At(value = "INVOKE",
            target = "canSeeSkyFromBelowWater(Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean requiemunofficial$keepPossessedSpirit(LevelAccessor sky, BlockPos pos, LevelAccessor world,
                                                                 double x, double y, double z, Entity entity) {
        return !(entity instanceof LivingEntity body && PossessionManager.getPossessorId(body) != null)
                && sky.canSeeSkyFromBelowWater(pos);
    }

    @Redirect(method = "execute", require = 0, at = @At(value = "INVOKE",
            target = "m_46861_(Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean requiemunofficial$keepPossessedSpiritSrg(LevelAccessor sky, BlockPos pos, LevelAccessor world,
                                                                 double x, double y, double z, Entity entity) {
        return !(entity instanceof LivingEntity body && PossessionManager.getPossessorId(body) != null)
                && sky.canSeeSkyFromBelowWater(pos);
    }
}
