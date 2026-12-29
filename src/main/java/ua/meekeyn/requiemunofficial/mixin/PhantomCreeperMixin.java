package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.meekeyn.requiemunofficial.common.compat.borninchaos.BornInChaosForms;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Поранений фантомний кріпер Born in Chaos зникає, лишаючи дві копії; гравець переходить в одну з них. */
@Pseudo
@Mixin(targets = "net.mcreator.borninchaosv.entity.PhantomCreeperEntity", remap = false)
public abstract class PhantomCreeperMixin {

    @Inject(method = {"hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z"}, at = @At("HEAD"), cancellable = true,
            require = 0)
    private void requiemunofficial$beginSplit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity body = (LivingEntity) (Object) this;
        // Від вибухів мод шкоди не завдає, але розпадається: власні копії гравця розбивали б його тіло.
        if (source.is(DamageTypeTags.IS_EXPLOSION) && PossessionManager.getPossessorId(body) != null) {
            cir.setReturnValue(false);
            return;
        }
        BornInChaosForms.begin(body);
    }

    @Inject(method = {"hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z"}, at = @At("RETURN"), require = 0)
    private void requiemunofficial$endSplit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        BornInChaosForms.end((LivingEntity) (Object) this);
    }
}
