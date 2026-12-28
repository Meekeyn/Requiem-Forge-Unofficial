package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/** Стихія здібності: типові частинки, звук, невразливість і наслідок влучання. */
public enum AbilityElement {
    GENERIC(ParticleTypes.CLOUD, SoundEvents.RAVAGER_ROAR),
    FIRE(ParticleTypes.FLAME, SoundEvents.BLAZE_SHOOT),
    FROST(ParticleTypes.SNOWFLAKE, SoundEvents.PLAYER_HURT_FREEZE),
    LIGHTNING(ParticleTypes.ELECTRIC_SPARK, SoundEvents.LIGHTNING_BOLT_IMPACT),
    POISON(ParticleTypes.SNEEZE, SoundEvents.LLAMA_SPIT),
    WATER(ParticleTypes.SPLASH, SoundEvents.GENERIC_SPLASH);

    private final ParticleOptions particle;
    private final SoundEvent sound;

    AbilityElement(ParticleOptions particle, SoundEvent sound) {
        this.particle = particle;
        this.sound = sound;
    }

    public ParticleOptions particle() {
        return particle;
    }

    public SoundEvent sound() {
        return sound;
    }

    /** Множник шкоди: вогнетривкі не горять, водобоязкі страждають від води вдвічі. */
    float damageMultiplier(LivingEntity victim) {
        return switch (this) {
            case FIRE -> victim.fireImmune() || victim.hasEffect(MobEffects.FIRE_RESISTANCE) ? 0.0F : 1.0F;
            case WATER -> victim.isSensitiveToWater() ? 2.0F : 1.0F;
            default -> 1.0F;
        };
    }

    void afterHit(LivingEntity victim, LivingEntity host) {
        switch (this) {
            case FIRE -> {
                if (!victim.fireImmune()) {
                    victim.igniteForSeconds(4.0F);
                }
            }
            case FROST -> {
                if (victim.canFreeze()) {
                    victim.setTicksFrozen(Math.min(victim.getTicksRequiredToFreeze() + 100,
                            victim.getTicksFrozen() + 60));
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), host);
                }
            }
            case LIGHTNING -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3), host);
            case POISON -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), host);
            case WATER -> victim.clearFire();
            case GENERIC -> {
            }
        }
    }
}
