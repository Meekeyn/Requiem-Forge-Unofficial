package ua.meekeyn.requiemunofficial.common.compat.borninchaos;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityElement;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Власні здібності мобів Born in Chaos (born_in_chaos_v1). Викликається, лише якщо мод встановлено.
 *
 * <p>Прості стрибки, прикликання й удари по площі лежать у born_in_chaos_*.json; тут те, що потребує снарядів,
 * анімацій чи обходу власних обробників мода.
 */
public final class BornInChaosAbilities {

    private static final String MOD_ID = "born_in_chaos_v1";
    /** Creeper вибухає на 30-му тіку розпалу; наш вибух мусить статися раніше, щоб тіло вціліло. */
    private static final int PHANTOM_FUSE = 25;
    private static final int DETONATION_FUSE = 40;

    private BornInChaosAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registerSelfDiscarding(registrar);
        registerProjectiles(registrar);
        for (String entity : List.of("door_knight", "door_knight_not_despawn")) {
            registrar.ability(entity, 160, 4.5D, ctx -> block(ctx, "doorblokc"));
        }
        for (String entity : List.of("skeleton_thrasher", "skeleton_thrasher_not_despawn")) {
            registrar.ability(entity, 160, 4.5D, ctx -> block(ctx, "skeleton_trasher_block1"));
        }
        for (String entity : List.of("missioner", "missionary_raider")) {
            registrar.ability(entity, 100, 24.0D, BornInChaosAbilities::missionary);
        }
        registrar.ability("skeleton_demoman", 200, 16.0D, BornInChaosAbilities::detonate);
        registrar.ability("lifestealer_true_form", 300, 8.0D, ctx -> darkSplash(ctx, 50));
        registrar.ability("krampus", 500, 8.0D, BornInChaosAbilities::icyFury);
        registrar.ability("krampus_henchman", 200, 3.5D, BornInChaosAbilities::disarm);
        registrar.ability("nightmare_stalker", 400, 8.0D, BornInChaosAbilities::terrifyingPresence);
        registrar.ability("lord_pumpkinhead", 160, 16.0D, BornInChaosAbilities::pumpkinBomb);

        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, BornInChaosForms::onTickStart);
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, BornInChaosForms::onTickEnd);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, BornInChaosForms::onJoin);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Applicable.class, BornInChaosAbilities::spareOwnPlayer);
    }

    /** Снаряди й аури мода вражають усіх довкола, зокрема невидимого гравця у власному тілі. */
    private static void spareOwnPlayer(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getEffectInstance() != null
                && !event.getEffectInstance().getEffect().value().isBeneficial()
                && event.getEffectInstance().getEffect().unwrapKey()
                        .filter(key -> key.location().getNamespace().equals(MOD_ID)).isPresent()
                && PossessionManager.isPossessing(player)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    // ---------------------------------------------------------------- тіла, що зникають від власного удару

    private static void registerSelfDiscarding(CompatRegistrar registrar) {
        registrar.attack("lifestealer", 20, 3.5D, ctx -> {
            if (ctx.target() == null || !anonymousHit(ctx, ctx.target(), attackDamage(ctx))) {
                return false;
            }
            ctx.target().addEffect(effect("lifesteal", MobEffects.WITHER, 260, 0), ctx.host());
            return true;
        });
        registrar.ability("lifestealer", 300, 8.0D, ctx -> darkSplash(ctx, 10));

        registrar.attack("spiritof_chaos", 20, 3.5D,
                ctx -> ctx.target() != null && anonymousHit(ctx, ctx.target(), attackDamage(ctx)));
        registrar.ability("spiritof_chaos", 600, 16.0D, BornInChaosAbilities::haunt);

        registrar.attack("corpse_fly", 20, 3.5D, BornInChaosAbilities::infest);

        registrar.attack("phantom_creeper", 100, 4.5D, BornInChaosAbilities::phantomExplosion);
        registrar.ability("phantom_creeper", 300, 16.0D, BornInChaosAbilities::phantomCopies);
    }

    /**
     * Удар без винуватця в джерелі шкоди. Обробники мода знищують викрадача життя, духа хаосу й трупну муху, щойно
     * DamageSource#getEntity повертає саме їх; безпосереднім нападником тіло лишається.
     */
    private static boolean anonymousHit(AbilityContext ctx, LivingEntity victim, float damage) {
        LivingEntity host = ctx.host();
        DamageSource source = new DamageSource(host.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamageTypes.MOB_ATTACK), host, null);
        if (victim.isInvulnerableTo(source)) {
            return false;
        }
        // Джерело безіменне, тож помсту й авторство вбивства записуємо самі.
        victim.setLastHurtByMob(host);
        boolean hurt = victim.hurt(source, damage);
        PossessionManager.markProvokedByPossessedHost(host, victim);
        return hurt;
    }

    private static float attackDamage(AbilityContext ctx) {
        return (float) ctx.host().getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    /** Темний сплеск справжньої форми; тій самій шкоді від першої форми потрібне безіменне джерело. */
    private static boolean darkSplash(AbilityContext ctx, int delay) {
        LivingEntity host = ctx.host();
        animate(host, "splash");
        AbilityTasks.later(ctx, delay, () -> {
            AbilityEffects.playSound(host, sound("lifestealer_scream_ap", SoundEvents.EVOKER_CAST_SPELL));
            burst(host, particle("dim_long"), 40, 2.5D);
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 5.5D)) {
                if (anonymousHit(ctx, victim, 10.0F)) {
                    victim.addEffect(effect("lifesteal", MobEffects.WITHER, 260, 0), host);
                    victim.knockback(0.8D, host.getX() - victim.getX(), host.getZ() - victim.getZ());
                }
            }
            host.heal(10.0F);
        });
        return true;
    }

    /** Одержимість хаосом для чудовиська, на яке дивиться гравець; дух, на відміну від мода, не витрачається. */
    private static boolean haunt(AbilityContext ctx) {
        if (!(ctx.target() instanceof Monster target)) {
            return false;
        }
        target.addEffect(effect("obsession", MobEffects.DAMAGE_BOOST, 600, 0), ctx.host());
        AbilityEffects.playSound(ctx.host(), sound("chaos_spirit_haunt", SoundEvents.EVOKER_CAST_SPELL));
        burst(target, particle("dimlarg"), 12, 0.5D);
        return true;
    }

    private static boolean infest(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (type.equals(id("decaying_zombie")) || type.equals(id("decaying_zombie_not_despawn"))) {
            if (!anonymousHit(ctx, target, attackDamage(ctx))) {
                return false;
            }
            target.addEffect(effect("infestationof_flies", MobEffects.INFESTED, 400, 0), ctx.host());
            return true;
        }
        if (!ctx.host().doHurtTarget(target)) {
            return false;
        }
        target.addEffect(new MobEffectInstance(MobEffects.INFESTED, 100), ctx.host());
        return true;
    }

    private static boolean phantomExplosion(AbilityContext ctx) {
        if (!(ctx.host() instanceof Creeper creeper)) {
            return false;
        }
        AbilityTasks.whilePossessed(ctx, PHANTOM_FUSE + 1, 1, elapsed -> {
            if (elapsed < PHANTOM_FUSE) {
                creeper.setSwellDir(1);
                return true;
            }
            AbilityEffects.explosion(ctx, creeper.position(), 3.0F, true, false);
            return false;
        }, () -> creeper.setSwellDir(-1));
        return true;
    }

    private static boolean phantomCopies(AbilityContext ctx) {
        if (!summon(ctx, "phantom_creeper_copy", 2, 300)) {
            return false;
        }
        AbilityEffects.playSound(ctx.host(), SoundEvents.ENDERMAN_TELEPORT);
        burst(ctx.host(), ParticleTypes.PORTAL, 30, 0.5D);
        return true;
    }

    // ---------------------------------------------------------------- снаряди

    private static void registerProjectiles(CompatRegistrar registrar) {
        registrar.ability("dark_vortex", 50, 24.0D,
                ctx -> shoot(ctx, "staffof_blindness_projectile", 1.1D, 1, "vortex_hurt21"));
        for (String entity : List.of("pumpkinhead", "sir_pumpkinhead_without_horse", "mrs_pumpkin")) {
            registrar.ability(entity, 50, 24.0D,
                    ctx -> shoot(ctx, "pumpkin_staff_2_projectile", 2.0D, 0, "pumpkin_staff_shoot"));
        }
        for (String entity : List.of("lord_pumpkinhead_withouta_horse", "lord_pumpkinhead_head")) {
            registrar.ability(entity, 80, 32.0D,
                    ctx -> shoot(ctx, "pumpkin_pistol_2_projectile", 7.0D, 2, "pumpkinhead_gun_fire"));
        }
    }

    /** Снаряд мода з його власною швидкістю 2, шкодою й відкиданням, але за поглядом гравця і поза тілом. */
    private static boolean shoot(AbilityContext ctx, String projectile, double damage, int knockback, String sound) {
        LivingEntity host = ctx.host();
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getOptional(id(projectile))
                .<Entity>map(type -> type.create(host.level())).orElse(null);
        if (!(entity instanceof AbstractArrow arrow)) {
            return false;
        }
        Vec3 look = ctx.player().getLookAngle();
        Vec3 start = AbilityEffects.mouth(host, look);
        arrow.setOwner(host);
        arrow.setPos(start.x, start.y - arrow.getBbHeight() * 0.5D, start.z);
        arrow.shoot(look.x, look.y, look.z, 2.0F, 0.0F);
        arrow.setSilent(true);
        arrow.setBaseDamage(damage);
        if (knockback > 0) {
            CompatReflection.call(arrow, "setKnockback", knockback);
        }
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        if (!host.level().addFreshEntity(arrow)) {
            return false;
        }
        animate(host, "attack");
        AbilityEffects.playSound(host, sound(sound, SoundEvents.EVOKER_CAST_SPELL));
        return true;
    }

    /** Здалеку заряд зі щелепами, зблизька (або без цілі) оглушливий удар. */
    private static boolean missionary(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() != null && host.distanceTo(ctx.target()) > 4.5F) {
            return shoot(ctx, "missionary_charge", 6.0D, 1, "missionary_shoot");
        }
        animate(host, "stun");
        AbilityEffects.Style style = AbilityEffects.Style.of(AbilityElement.GENERIC)
                .withParticle(particle("cloudsofdust"))
                .withSound(sound("missionary_stun", SoundEvents.RAVAGER_ROAR))
                .withEffect(effect("stun", MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        AbilityTasks.later(ctx, 20, () -> AbilityEffects.slam(ctx, style, host.position(), 4.5D, 9.0F, 0.6D, 0.3D));
        return true;
    }

    // ---------------------------------------------------------------- вибухи

    private static boolean detonate(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        AbilityEffects.playSound(host, SoundEvents.CREEPER_PRIMED);
        AbilityTasks.whilePossessed(ctx, DETONATION_FUSE + 1, 1, elapsed -> {
            if (elapsed < DETONATION_FUSE) {
                if (elapsed % 4 == 0) {
                    burst(host, ParticleTypes.SMOKE, 3, 0.3D);
                }
                return true;
            }
            AbilityEffects.explosion(ctx, host.position(), 3.0F, true, false);
            return false;
        });
        return true;
    }

    /**
     * Гарбузова бомба без сутності мода: та вибухає без власника, тож поранила б і самого лорда з гравцем.
     */
    private static boolean pumpkinBomb(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Vec3 center = AbilityEffects.lookPoint(ctx, ctx.reach());
        AbilityEffects.playSound(host, SoundEvents.TNT_PRIMED);
        AbilityTasks.whilePossessed(ctx, 31, 1, elapsed -> {
            if (!(host.level() instanceof ServerLevel level)) {
                return false;
            }
            if (elapsed < 30) {
                if (elapsed % 3 == 0) {
                    AbilityEffects.particles(level, particle("soul_fire"), center.add(0.0D, 0.5D, 0.0D), 4,
                            new Vec3(0.4D, 0.4D, 0.4D), 0.02D);
                }
                return true;
            }
            List<LivingEntity> victims = AbilityEffects.inRadius(ctx, center, 3.5D);
            AbilityEffects.explosion(ctx, center.add(0.0D, 0.5D, 0.0D), 3.0F, true, false);
            for (LivingEntity victim : victims) {
                victim.addEffect(effect("infernal_flame", MobEffects.WITHER, 240, 0), host);
            }
            return false;
        });
        return true;
    }

    // ---------------------------------------------------------------- аури та захист

    private static boolean icyFury(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        animate(host, "rage");
        AbilityEffects.playSound(host, sound("krampus_roar", SoundEvents.RAVAGER_ROAR));
        AbilityEffects.Style style = AbilityEffects.Style.of(AbilityElement.GENERIC);
        Holder<MobEffect> chilling = effectType("bone_chilling", MobEffects.MOVEMENT_SLOWDOWN);
        AbilityTasks.whilePossessed(ctx, 240, 5, elapsed -> {
            burst(host, particle("snowcloud"), 6, 2.0D);
            burst(host, particle("littlesnowflake"), 8, 2.0D);
            if (elapsed % 40 == 0) {
                for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 4.5D)) {
                    if (AbilityEffects.hit(ctx, victim, 4.0F, style)) {
                        MobEffectInstance current = victim.getEffect(chilling);
                        int amplifier = current == null ? 0 : Math.min(6, current.getAmplifier() + 1);
                        victim.addEffect(new MobEffectInstance(chilling, 80, amplifier), host);
                    }
                }
            }
            return true;
        });
        return true;
    }

    private static boolean terrifyingPresence(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        animate(host, "rage");
        AbilityEffects.playSound(host, sound("stalker_roar", SoundEvents.RAVAGER_ROAR));
        AbilityEffects.Style style = AbilityEffects.Style.of(AbilityElement.GENERIC)
                .withEffect(new MobEffectInstance(MobEffects.WITHER, 60));
        AbilityTasks.whilePossessed(ctx, 150, 30, elapsed -> {
            burst(host, particle("roarsplash"), 6, 1.5D);
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 7.0D)) {
                AbilityEffects.hit(ctx, victim, 3.0F, style);
            }
            return true;
        });
        return true;
    }

    private static boolean block(AbilityContext ctx, String sound) {
        animate(ctx.host(), "block");
        ctx.host().addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 3));
        AbilityEffects.playSound(ctx.host(), sound(sound, SoundEvents.SHIELD_BLOCK));
        return true;
    }

    private static boolean disarm(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null || !AbilityEffects.hit(ctx, target, 5.0F, AbilityEffects.Style.of(AbilityElement.GENERIC))) {
            return false;
        }
        animate(ctx.host(), "attack");
        AbilityEffects.playSound(ctx.host(), sound("minion_blow", SoundEvents.PLAYER_ATTACK_STRONG));
        ItemStack held = target.getMainHandItem();
        // Предмети чужого одержимого тіла належать гравцеві в ньому: забирання могло б їх подвоїти.
        if (!held.isEmpty() && target.isAlive() && PossessionManager.getPossessorId(target) == null) {
            ItemEntity dropped = new ItemEntity(target.level(), target.getX(), target.getY() + 1.0D, target.getZ(),
                    held.copy());
            dropped.setPickUpDelay(45);
            if (target.level().addFreshEntity(dropped)) {
                target.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                burst(target, particle("stunstars"), 3, 0.25D);
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- допоміжне

    private static boolean summon(AbilityContext ctx, String entity, int count, int lifetime) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id(entity)).orElse(null);
        return type != null && AbilityEffects.summon(ctx, type, ctx.host().position(), count, lifetime) > 0;
    }

    /** Анімації є не в кожного тіла; у першої форми викрадача лише стояння й ходьба, тож її не чіпаємо. */
    private static void animate(LivingEntity host, String animation) {
        if (!BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).equals(id("lifestealer"))) {
            CompatReflection.call(host, "setAnimation", animation);
        }
    }

    private static void burst(LivingEntity around, ParticleOptions particle, int count, double spread) {
        if (around.level() instanceof ServerLevel level) {
            AbilityEffects.particles(level, particle, around.position().add(0.0D, around.getBbHeight() * 0.5D, 0.0D),
                    count, new Vec3(spread, around.getBbHeight() * 0.3D, spread), 0.05D);
        }
    }

    private static Holder<MobEffect> effectType(String path, Holder<MobEffect> fallback) {
        return BuiltInRegistries.MOB_EFFECT.getHolder(id(path)).<Holder<MobEffect>>map(holder -> holder)
                .orElse(fallback);
    }

    private static MobEffectInstance effect(String path, Holder<MobEffect> fallback, int duration, int amplifier) {
        return new MobEffectInstance(effectType(path, fallback), duration, amplifier);
    }

    private static SoundEvent sound(String path, SoundEvent fallback) {
        return BuiltInRegistries.SOUND_EVENT.getOptional(id(path)).orElse(fallback);
    }

    private static ParticleOptions particle(String path) {
        return BuiltInRegistries.PARTICLE_TYPE.getOptional(id(path)).orElse(null) instanceof SimpleParticleType simple
                ? simple : ParticleTypes.SMOKE;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
