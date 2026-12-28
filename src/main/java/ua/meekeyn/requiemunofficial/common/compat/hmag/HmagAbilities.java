package ua.meekeyn.requiemunofficial.common.compat.hmag;

import com.google.gson.JsonParser;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.PossessionAbility;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityElement;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Власні здібності мобів Hostile Mobs and Girls (hmag). Викликається, лише якщо мод встановлено.
 *
 * <p>Поведінку взято з відкритого коду мода для 1.20.1; порт на 1.21.1 не перевірено, тому класи мода тут
 * не згадуються. Решта мобів описана у файлах hmag_*.json.
 */
public final class HmagAbilities {

    private static final int CHARGE_TICKS = 14;

    private HmagAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        // ChargeAttackGoal: літун мчить на ціль і б'є при зіткненні.
        registrar.ability("ghost", 60, 16.0D, ctx -> charge(ctx, 1.2D, SoundEvents.VEX_CHARGE))
                .ability("wither_ghost", 60, 16.0D, ctx -> charge(ctx, 1.2D, SoundEvents.VEX_CHARGE))
                .ability("banshee", 60, 16.0D, ctx -> charge(ctx, 1.3D, SoundEvents.VEX_CHARGE))
                .ability("hornet", 60, 16.0D, ctx -> charge(ctx, 1.3D, SoundEvents.PHANTOM_SWOOP));

        // LeapGoal / LeapAtTargetGoal: стрибок з укусом.
        registrar.ability("kasha", 50, 16.0D, ctx -> pounce(ctx, 1.2D, 0.45D, SoundEvents.CAT_HISS))
                .ability("snow_canine", 50, 16.0D, ctx -> pounce(ctx, 1.1D, 0.5D, SoundEvents.WOLF_GROWL))
                .ability("harpy", 50, 16.0D, ctx -> pounce(ctx, 1.2D, 0.55D, SoundEvents.PHANTOM_FLAP))
                .ability("jiangshi", 50, 16.0D, ctx -> pounce(ctx, 1.1D, 0.55D, SoundEvents.GOAT_LONG_JUMP))
                .ability("savagefang", 40, 16.0D, ctx -> pounce(ctx, 1.1D, 0.5D, SoundEvents.DOLPHIN_JUMP))
                .ability("slime_girl", 50, 16.0D, ctx -> pounce(ctx, 1.0D, 0.5D, SoundEvents.SLIME_JUMP))
                .ability("magical_slime", 50, 16.0D, ctx -> pounce(ctx, 1.0D, 0.5D, SoundEvents.SLIME_JUMP));

        registrar.ability("skeleton_girl", 30, 24.0D, ctx -> shootArrow(ctx, false))
                .ability("stray_girl", 30, 24.0D, ctx -> shootArrow(ctx, true));

        PossessionAbility blink = blink();
        registrar.ability("ender_executor", 60, 24.0D, ctx -> executorBeamOrBlink(ctx, blink));
        registrar.ability("monolith", 120, 16.0D, HmagAbilities::monolithRoar);
        registrar.attack("dyssomnia", 50, 24.0D,
                ctx -> shootMagicBullet(ctx, registrar.id("magic_bullet"), 1, 5.0F));
    }

    private static boolean charge(AbilityContext ctx, double speed, SoundEvent sound) {
        return lunge(ctx, ctx.player().getLookAngle().scale(speed), sound);
    }

    private static boolean pounce(AbilityContext ctx, double horizontal, double vertical, SoundEvent sound) {
        Vec3 flat = ctx.player().getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        if (flat.lengthSqr() < 1.0E-4D) {
            return false;
        }
        return lunge(ctx, flat.normalize().scale(horizontal).add(0.0D, vertical, 0.0D), sound);
    }

    /** Ривок; перша зачеплена дорогою ціль отримує власний удар моба разом з його ефектами. */
    private static boolean lunge(AbilityContext ctx, Vec3 motion, SoundEvent sound) {
        LivingEntity host = ctx.host();
        if (host.isPassenger()) {
            return false;
        }
        // Одержимим тілом рухає гравець, тож швидкість задаємо йому.
        ServerPlayer player = ctx.player();
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        player.fallDistance = 0.0F;
        host.fallDistance = 0.0F;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        AbilityEffects.playSound(host, sound);
        AbilityTasks.whilePossessed(ctx, CHARGE_TICKS, 1, elapsed -> {
            for (LivingEntity victim : AbilityEffects.victims(ctx, host.getBoundingBox().inflate(0.6D))) {
                if (strike(host, victim)) {
                    return false;
                }
            }
            return true;
        });
        return true;
    }

    private static boolean strike(LivingEntity host, LivingEntity victim) {
        if (!(host instanceof Mob mob) || host.getAttribute(Attributes.ATTACK_DAMAGE) == null
                || !mob.doHurtTarget(victim)) {
            return false;
        }
        host.swing(InteractionHand.MAIN_HAND, true);
        PossessionManager.markProvokedByPossessedHost(host, victim);
        return true;
    }

    /** Не performRangedAttack: у 1.21.1 він кидає виняток, коли в руках скелета немає лука. */
    private static boolean shootArrow(AbilityContext ctx, boolean slowing) {
        Arrow arrow = EntityType.ARROW.create(ctx.host().level());
        if (arrow == null) {
            return false;
        }
        if (slowing) {
            arrow.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600));
        }
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        return shoot(ctx, arrow, 1.6F, 2.0F, SoundEvents.SKELETON_SHOOT);
    }

    /**
     * Куля мода; вигляд, ефект і шкода задаються її збереженими даними. Невідомі порту ключі нічого не ламають:
     * лишаються типові значення.
     */
    private static boolean shootMagicBullet(AbilityContext ctx, ResourceLocation id, int variant, float damage) {
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getOptional(id)
                .map(type -> (Entity) type.create(ctx.host().level())).orElse(null);
        if (!(entity instanceof Projectile bullet)) {
            return false;
        }
        CompoundTag data = new CompoundTag();
        data.putInt("Variant", variant);
        data.putFloat("Damage", damage);
        data.putByte("EffectLevel", (byte) 1);
        bullet.load(data);
        return shoot(ctx, bullet, 1.0F, 1.0F, SoundEvents.WITHER_SHOOT);
    }

    private static boolean shoot(AbilityContext ctx, Projectile projectile, float speed, float inaccuracy,
                                 SoundEvent sound) {
        LivingEntity host = ctx.host();
        Vec3 look = ctx.player().getLookAngle();
        Vec3 eye = host.getEyePosition();
        Vec3 spawn = eye.add(look.scale((host.getBbWidth() + projectile.getBbWidth()) * 0.5D + 0.25D));
        if (host.level().clip(new ClipContext(eye, spawn, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, host)).getType() != HitResult.Type.MISS) {
            spawn = eye;
        }
        projectile.setOwner(host);
        projectile.setPos(spawn.x, spawn.y - projectile.getBbHeight() * 0.5D, spawn.z);
        projectile.shoot(look.x, look.y, look.z, speed, inaccuracy);
        if (!host.level().addFreshEntity(projectile)) {
            return false;
        }
        host.swing(InteractionHand.MAIN_HAND, true);
        AbilityEffects.playSound(host, sound);
        return true;
    }

    /** IBeamAttackMob: промінь на 24 блоки з шкодою 6; без цілі — звичайна телепортація ендермена. */
    private static boolean executorBeamOrBlink(AbilityContext ctx, PossessionAbility blink) {
        if (ctx.target() == null) {
            return blink.use(ctx);
        }
        AbilityEffects.beam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC)
                .withParticle(ParticleTypes.WITCH).withSound(SoundEvents.ENCHANTMENT_TABLE_USE),
                24.0D, 0.4D, 3.0F, 20, 10, false);
        return true;
    }

    /** Телепортація є лише JSON-дією, тому беремо готовий обробник, а не копію її коду. */
    private static PossessionAbility blink() {
        return PossessionAbilityManager.parse("hmag blink", JsonParser.parseString("""
                {"entities": ["hmag:ender_executor"],
                 "ability": {"actions": [{"type": "teleport", "distance": 16}]}}
                """)).abilities().get(AbilityKey.ABILITY).handler();
    }

    /** RoarAttackGoal: шкода 6, відкидання та чотири ефекти всім поруч. */
    private static boolean monolithRoar(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Vec3 center = host.position();
        double radius = 4.0D;
        for (LivingEntity victim : AbilityEffects.inRadius(ctx, center, radius)) {
            victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 70), host);
            victim.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 140, 1), host);
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 140, 1), host);
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 140, 1), host);
        }
        AbilityEffects.slam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC)
                .withParticle(ParticleTypes.LARGE_SMOKE).withSound(SoundEvents.SHULKER_SHOOT),
                center, radius, 6.0F, 1.5D, 0.3D);
        return true;
    }
}
