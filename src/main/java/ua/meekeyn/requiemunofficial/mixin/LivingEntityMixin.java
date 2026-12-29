package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.meekeyn.requiemunofficial.common.effect.StickyEffectReapplicationManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionDetectionManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.soul.VagrantRules;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void requiemunofficial$vagrantsAreNotPushable(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (VagrantRules.isRestrictedVagrantEntity(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void requiemunofficial$cancelVagrantEntityPush(Entity other, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (VagrantRules.isRestrictedVagrantEntity(self) || VagrantRules.isRestrictedVagrantEntity(other)) {
            ci.cancel();
        }
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("RETURN"))
    private void requiemunofficial$detectPossessedBump(Entity other, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() && other instanceof Mob sensor) {
            PossessionDetectionManager.attemptDetection(
                    self,
                    sensor,
                    PossessionDetectionManager.DetectionReason.BUMP
            );
        }
    }

    @Inject(method = "onEffectRemoved", at = @At("RETURN"))
    private void requiemunofficial$reapplyStickyEffects(MobEffectInstance effect, CallbackInfo ci) {
        StickyEffectReapplicationManager.onEffectRemoved((LivingEntity) (Object) this, effect);
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void requiemunofficial$preparePossessedHostInput(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof net.minecraft.world.entity.player.Player player) {
            ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement.prepareStep(player);
        }
        if (!self.level().isClientSide()) {
            PossessionManager.preparePossessedHostForAiStep(self);
        }
    }

    @Inject(method = "aiStep", at = @At("RETURN"))
    private void requiemunofficial$restorePossessedHostLookAfterAi(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide()) {
            PossessionManager.finishPossessedHostAiStep(self);
        }
    }

    // Піглін/хоглін рахують час у верхньому світі в customServerAiStep, який одержиме тіло не виконує.
    @Inject(method = "aiStep", at = @At("RETURN"))
    private void requiemunofficial$tickPossessedHostConversion(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ua.meekeyn.requiemunofficial.common.transformation.PossessedConversionHost host
                && self.isAlive()
                && ua.meekeyn.requiemunofficial.common.possession.PossessedEnvironment.isPossessedHost(self)) {
            host.requiemunofficial$tickPossessedConversion();
        }
    }

    // Гравець у тілі дихає тілом: повітря витрачає саме тіло (ванільні правила виду).
    @Inject(method = "canBreatheUnderwater", at = @At("HEAD"), cancellable = true)
    private void requiemunofficial$breatheThroughPossessedBody(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof net.minecraft.world.entity.player.Player player
                && ua.meekeyn.requiemunofficial.common.possession.PossessedEnvironment.breathesThroughBody(player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "baseTick", at = @At("RETURN"))
    private void requiemunofficial$mirrorPossessedBodyAir(CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.world.entity.player.Player player) {
            ua.meekeyn.requiemunofficial.common.possession.PossessedEnvironment.mirrorBodyAir(player);
        }
    }

    @Redirect(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;travel(Lnet/minecraft/world/phys/Vec3;)V"))
    private void requiemunofficial$usePossessedTravelInput(LivingEntity self, Vec3 travelVector) {
        ua.meekeyn.requiemunofficial.common.possession.PossessionMovementController.travel(self, travelVector);
    }
    @Redirect(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;getValue()D"))
    private double requiemunofficial$bodyGravity(net.minecraft.world.entity.ai.attributes.AttributeInstance gravity) {
        double value = gravity.getValue();
        // Forge-подорожж travel також читає тут SWIM_SPEED, тому масштабування species-гравітації
        // має застосовуватися виключно до власного атрибута гравітації.
        if (gravity.getAttribute() == net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get()
                && (Object) this instanceof net.minecraft.world.entity.player.Player player) {
            LivingEntity host = ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement.host(player);
            // Слабка гравітація профілю літуна описує його політ, а без польоту тіло падає як звичайне.
            if (host != null && !ua.meekeyn.requiemunofficial.common.possession.EntityMobilityManager.get(host).canFly()) {
                value *= ua.meekeyn.requiemunofficial.common.possession.EntityMobilityManager.get(host).gravity() / 0.08D;
            }
        }
        return value;
    }

    @Inject(method = "getJumpPower", at = @At("RETURN"), cancellable = true)
    private void requiemunofficial$bodyJumpPower(CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof net.minecraft.world.entity.player.Player player) {
            cir.setReturnValue(ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement.jumpPower(player, cir.getReturnValue()));
        }
    }

    @Inject(method = "jumpFromGround", at = @At("RETURN"))
    private void requiemunofficial$bodyJumpAnimation(CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.world.entity.player.Player player) {
            ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement.afterJump(player);
        }
    }

    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void requiemunofficial$bodyClimbing(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof net.minecraft.world.entity.player.Player player
                && ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement.climbs(player)) {
            cir.setReturnValue(true);
        }
    }

    // Взмах руки игрока (добыча блоков, использование предметов) повторяет тело, которым он управляет:
    // иначе другие игроки и F5 видят «просто смотрящего» моба, а анимация есть только у скрытой души.
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"))
    private void requiemunofficial$mirrorSwingToPossessedBody(net.minecraft.world.InteractionHand hand,
                                                              boolean updateSelf, CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.server.level.ServerPlayer player) {
            LivingEntity host = PossessionManager.findPossessedHost(player);
            if (host != null && host != (Object) this && host.isAlive()) {
                host.swing(hand, true);
            }
        }
    }
}
