package ua.meekeyn.requiemunofficial.common.compat.grimoireofgaia;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.PossessionAbility;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityElement;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/** Власні здібності мобів Grimoire of Gaia (grimoireofgaia). Викликається, лише якщо мод встановлено. */
public final class GrimoireOfGaiaAbilities {

    private static final String MOD_ID = "grimoireofgaia";
    private static final String INVISIBLE_UNTIL = "RequiemGaiaInvisibleUntil";
    private static final int HOLD_TICKS = 20;
    private static final int BUFF_TICKS = 300;
    private static final int BUFF_COOLDOWN = 900;
    private static final int SUMMON_LIFETIME = 600;
    /** Бонусні ефекти снаряда з Behender.performRangedAttack. */
    private static final List<Holder<MobEffect>> BEHENDER_EFFECTS = List.of(MobEffects.MOVEMENT_SLOWDOWN,
            MobEffects.DIG_SPEED, MobEffects.CONFUSION, MobEffects.BLINDNESS, MobEffects.HUNGER,
            MobEffects.WEAKNESS, MobEffects.POISON, MobEffects.WITHER, MobEffects.LEVITATION);
    /** Аури тіл, які в моді діють і на гравця поруч, і (дехто) на самого моба. */
    private static final Map<String, Holder<MobEffect>> OWN_AURAS = Map.of(
            "mandragora", MobEffects.CONFUSION,
            "mimic", MobEffects.HUNGER,
            "wither_cow", MobEffects.MOVEMENT_SLOWDOWN,
            "gelatinous_slime", MobEffects.MOVEMENT_SLOWDOWN);

    @Nullable
    private static volatile Map<EntityType<?>, Consumer<Mob>> tickGuards;

    private GrimoireOfGaiaAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registerProjectiles(registrar);
        registerSummons(registrar);
        registerBuffs(registrar);
        registerMovement(registrar);
        for (String entity : List.of("ant", "dryad", "mermaid", "sporeling", "yuki_onna")) {
            registrar.ability(entity, 100, 24.0D, GrimoireOfGaiaAbilities::rally);
        }
        registrar.ability("cobble_golem", 100, 8.0D, ctx -> golemSmash(ctx, 2.5D, 7.0F));
        registrar.ability("cobblestone_golem", 120, 8.0D, ctx -> golemSmash(ctx, 3.5D, 11.0F));
        registrar.ability("succubus", 80, 5.0D, GrimoireOfGaiaAbilities::drainLife);
        registrar.ability("sphinx", 300, 16.0D, GrimoireOfGaiaAbilities::sphinxHeal);
        registrar.ability("spriggan", 400, 16.0D, GrimoireOfGaiaAbilities::vanish);

        registrar.attack("creep", 20, 3.0D, GrimoireOfGaiaAbilities::plainHit);
        registrar.ability("creep", 10, 16.0D, GrimoireOfGaiaAbilities::toggleFuse);
        registrar.attack("goblin_feral", 20, 3.5D, GrimoireOfGaiaAbilities::feralGoblinHit);

        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, GrimoireOfGaiaAbilities::onEntityTick);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Applicable.class, GrimoireOfGaiaAbilities::onEffectApplicable);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Remove.class, GrimoireOfGaiaAbilities::onEffectRemove);
    }

    // ---------------------------------------------------------------- снаряди

    private static void registerProjectiles(CompatRegistrar registrar) {
        Map<String, String> casters = Map.of(
                "ant_salvager", "poison", "bee", "poison",
                "arachne", "web",
                "behender", "random_magic", "wizard_harpy", "random_magic",
                "cecaelia", "bubble",
                "flesh_lich", "small_fireball", "nine_tails", "small_fireball",
                "goblin", "bomb",
                "orc", "magic");
        casters.forEach((entity, projectile) -> registrar.ability(entity, 40, 24.0D,
                ctx -> cast(ctx, registrar.id(projectile), 1.0F)));
        for (String archer : List.of("centaur", "dwarf", "goblin_feral", "hunter", "kobold", "minotaurus", "siren")) {
            registrar.ability(archer, 40, 24.0D,
                    ctx -> cast(ctx, ResourceLocation.withDefaultNamespace("arrow"), 1.6F));
        }
    }

    /** З ціллю стріляє сам моб (з анімацією), без цілі — той самий снаряд летить за поглядом. */
    private static boolean cast(AbilityContext ctx, ResourceLocation projectile, float speed) {
        LivingEntity host = ctx.host();
        // Чарівна гарпія без книги у власному методі нічого не випускає.
        boolean ownAttack = !is(host, "wizard_harpy") || !host.getOffhandItem().isEmpty();
        if (ownAttack && ctx.target() != null && host instanceof RangedAttackMob ranged) {
            PossessionManager.holdTarget(host, ctx.target(), HOLD_TICKS);
            ranged.performRangedAttack(ctx.target(), 1.0F);
            PossessionManager.markProvokedByPossessedHost(host, ctx.target());
            return true;
        }
        return shoot(ctx, projectile, speed);
    }

    private static boolean shoot(AbilityContext ctx, ResourceLocation id, float speed) {
        LivingEntity host = ctx.host();
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getOptional(id).<Entity>map(type -> type.create(host.level()))
                .orElse(null);
        if (!(entity instanceof Projectile projectile)) {
            return false;
        }
        Vec3 look = ctx.player().getLookAngle();
        Vec3 start = AbilityEffects.mouth(host, look);
        projectile.setOwner(host);
        projectile.setPos(start.x, start.y - projectile.getBbHeight() * 0.5D, start.z);
        projectile.shoot(look.x, look.y, look.z, speed, 1.0F);
        if (projectile instanceof AbstractArrow arrow) {
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        }
        if (is(host, "behender")) {
            CompatReflection.call(projectile, "setEffect",
                    BEHENDER_EFFECTS.get(host.getRandom().nextInt(BEHENDER_EFFECTS.size())));
        }
        if (!host.level().addFreshEntity(projectile)) {
            return false;
        }
        AbilityEffects.playSound(host, projectile instanceof AbstractArrow ? SoundEvents.ARROW_SHOOT
                : BuiltInRegistries.SOUND_EVENT.getOptional(gaia("gaia_shoot")).orElse(SoundEvents.BLAZE_SHOOT));
        return true;
    }

    // ---------------------------------------------------------------- прикликання

    private static void registerSummons(CompatRegistrar registrar) {
        registrar.ability("anubis", 600, 16.0D,
                ctx -> summonUndead(ctx, EntityType.SKELETON, "headgear_mob"));
        registrar.ability("shaman", 600, 16.0D,
                ctx -> summonUndead(ctx, EntityType.ZOMBIE, "headgear_bolt"));
        registrar.ability("deathword", 600, 16.0D, ctx -> {
            List<EntityType<?>> choices = List.of(EntityType.SKELETON, EntityType.SPIDER, EntityType.ZOMBIE);
            int summoned = 0;
            for (int i = 0; i < 2; i++) {
                EntityType<?> type = choices.get(ctx.host().getRandom().nextInt(choices.size()));
                summoned += AbilityEffects.summon(ctx, type, ctx.host().position(), 1, SUMMON_LIFETIME,
                        mob -> wearHeadgear(mob, type == EntityType.SPIDER ? null : "headgear_mob"));
            }
            return summoned > 0;
        });
        registrar.ability("mummy", 400, 16.0D, ctx -> summonGaia(ctx, "gravemite", 2));
        registrar.ability("matango", 500, 16.0D, ctx -> {
            if (!summonGaia(ctx, "sporeling", 2)) {
                return false;
            }
            ctx.host().heal(ctx.host().getMaxHealth() * 0.1F);
            return true;
        });
    }

    private static boolean summonUndead(AbilityContext ctx, EntityType<?> type, String headgear) {
        if (AbilityEffects.summon(ctx, type, ctx.host().position(), 2, SUMMON_LIFETIME,
                mob -> wearHeadgear(mob, headgear)) == 0) {
            return false;
        }
        pose(ctx, "setAnimationState", 2, 0, 20);
        return true;
    }

    private static boolean summonGaia(AbilityContext ctx, String path, int count) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(gaia(path))
                .map(type -> AbilityEffects.summon(ctx, type, ctx.host().position(), count, SUMMON_LIFETIME) > 0)
                .orElse(false);
    }

    /** Як і в моді: головний убір ще й рятує нежить від сонця. */
    private static void wearHeadgear(Mob mob, @Nullable String item) {
        if (item != null) {
            BuiltInRegistries.ITEM.getOptional(gaia(item))
                    .ifPresent(headgear -> mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(headgear)));
        }
    }

    // ---------------------------------------------------------------- підсилення

    /** Ефекти з setBuff() моба, але коротші: у моді це одноразова лють на межі смерті. */
    private static void registerBuffs(CompatRegistrar registrar) {
        registrar.ability("minotaur", BUFF_COOLDOWN, 16.0D,
                ctx -> buff(ctx, MobEffects.DAMAGE_BOOST, MobEffects.DAMAGE_RESISTANCE));
        registrar.ability("valkyrie", BUFF_COOLDOWN, 16.0D, ctx -> {
            pose(ctx, "setAnimationState", 1, 0, 15);
            return buff(ctx, MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST);
        });
        registrar.ability("naga", BUFF_COOLDOWN, 16.0D, ctx -> {
            pose(ctx, "setAnimationState", 1, 0, 15);
            return buff(ctx, MobEffects.DAMAGE_BOOST);
        });
        registrar.ability("sharko", BUFF_COOLDOWN, 16.0D, ctx -> {
            pose(ctx, "setAnimationState", 1, 0, 15);
            return buff(ctx, MobEffects.MOVEMENT_SPEED);
        });
        registrar.ability("oni", BUFF_COOLDOWN, 16.0D, ctx -> {
            pose(ctx, "setBuffed", true, false, 15);
            return buff(ctx, MobEffects.DAMAGE_BOOST);
        });
        registrar.ability("cyclops", BUFF_COOLDOWN, 16.0D, ctx -> {
            pose(ctx, "setFleeing", true, false, 15);
            return buff(ctx, MobEffects.MOVEMENT_SPEED);
        });
    }

    @SafeVarargs
    private static boolean buff(AbilityContext ctx, Holder<MobEffect>... effects) {
        for (Holder<MobEffect> effect : effects) {
            ctx.host().addEffect(new MobEffectInstance(effect, BUFF_TICKS, 0));
        }
        return true;
    }

    /** Вмикає позу моба і повертає звичайну, навіть якщо гравець вийде раніше. */
    private static void pose(AbilityContext ctx, String setter, Object active, Object idle, int ticks) {
        CompatReflection.call(ctx.host(), setter, active);
        AbilityTasks.whilePossessed(ctx, ticks, 1, elapsed -> true,
                () -> CompatReflection.call(ctx.host(), setter, idle));
    }

    // ---------------------------------------------------------------- стрибки

    private static void registerMovement(CompatRegistrar registrar) {
        PossessionAbility pounce = ctx -> lunge(ctx, 1.2D, 0.5D, false);
        for (String entity : List.of("gryphon", "harpy", "toad", "werecat")) {
            registrar.ability(entity, 60, 16.0D, pounce);
        }
        registrar.ability("banshee", 60, 16.0D, ctx -> {
            if (!lunge(ctx, 1.4D, 0.0D, true)) {
                return false;
            }
            pose(ctx, "setIsCharging", true, false, 16);
            AbilityEffects.playSound(ctx.host(), SoundEvents.VEX_CHARGE);
            return true;
        });
    }

    /** Ривок; перша істота на шляху отримує звичайний удар моба з його ефектами. */
    private static boolean lunge(AbilityContext ctx, double speed, double lift, boolean flying) {
        LivingEntity host = ctx.host();
        ServerPlayer player = ctx.player();
        if (host.isPassenger()) {
            return false;
        }
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        if (!flying && flat.lengthSqr() < 1.0E-4D) {
            return false;
        }
        Vec3 motion = flying ? look.scale(speed) : flat.normalize().scale(speed).add(0.0D, lift, 0.0D);
        // Тілом рухає гравець, тож швидкість потрібна йому.
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        host.setDeltaMovement(motion);
        host.fallDistance = 0.0F;
        AbilityTasks.whilePossessed(ctx, 16, 1, elapsed -> {
            List<LivingEntity> touched = AbilityEffects.victims(ctx, host.getBoundingBox().inflate(0.6D));
            if (touched.isEmpty()) {
                return true;
            }
            mobHit(host, touched.getFirst());
            return false;
        });
        return true;
    }

    // ---------------------------------------------------------------- інше

    /** HurtByTargetGoal.setAlertOthers цих мобів: родичі поруч нападають на ту саму ціль. */
    private static boolean rally(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        List<Mob> called = new ArrayList<>();
        for (Mob ally : host.level().getEntitiesOfClass(Mob.class, host.getBoundingBox().inflate(24.0D, 10.0D, 24.0D),
                mob -> mob.getType() == host.getType() && mob != host && mob != target && mob.isAlive()
                        && PossessionManager.getPossessorId(mob) == null && mob.canAttack(target)
                        && !mob.isAlliedTo(target))) {
            ally.setTarget(target);
            if (ally.getTarget() == target) {
                called.add(ally);
            }
        }
        if (called.isEmpty()) {
            return false;
        }
        // Мурахи й споровики водночас вишукують гравців, і скасований пошук скидає їм ціль.
        AbilityTasks.whilePossessed(ctx, 200, 1, elapsed -> {
            for (Mob ally : called) {
                if (ally.isAlive() && ally.getTarget() == null && PossessionManager.getPossessorId(ally) == null) {
                    ally.setTarget(target);
                }
            }
            return target.isAlive() && target.level() == host.level();
        });
        return true;
    }

    /** Удар голема підкидає ціль на 0.6; тут те саме з усіма навколо. */
    private static boolean golemSmash(AbilityContext ctx, double radius, float damage) {
        ctx.host().level().broadcastEntityEvent(ctx.host(), (byte) 4);
        AbilityEffects.slam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC), ctx.host().position(), radius,
                damage, 0.3D, 0.6D);
        return true;
    }

    private static boolean drainLife(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || !AbilityEffects.hit(ctx, ctx.target(), 6.0F,
                AbilityEffects.Style.of(AbilityElement.GENERIC)
                        .withEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 200, 0)))) {
            return false;
        }
        host.heal(host.getMaxHealth() * 0.2F);
        if (host.level() instanceof ServerLevel level) {
            AbilityEffects.particles(level, ParticleTypes.HEART, host.getEyePosition(), 5,
                    new Vec3(0.4D, 0.3D, 0.4D), 0.02D);
        }
        return true;
    }

    private static boolean sphinxHeal(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (host.getHealth() >= host.getMaxHealth()) {
            return false;
        }
        host.heal(host.getMaxHealth() * 0.1F);
        if (host.level() instanceof ServerLevel level) {
            AbilityEffects.particles(level, ParticleTypes.HAPPY_VILLAGER, host.position().add(0.0D, 1.0D, 0.0D), 16,
                    new Vec3(0.6D, 0.5D, 0.6D), 0.02D);
        }
        return true;
    }

    private static boolean vanish(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        host.getPersistentData().putLong(INVISIBLE_UNTIL, host.level().getGameTime() + 200L);
        host.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200, 0));
        return true;
    }

    /** Creep.doHurtTarget порожній: атакує мод лише вибухом. */
    private static boolean plainHit(AbilityContext ctx) {
        if (ctx.target() == null) {
            return false;
        }
        LivingEntity host = ctx.host();
        ctx.target().hurt(host.damageSources().mobAttack(host),
                (float) host.getAttributeValue(Attributes.ATTACK_DAMAGE));
        return true;
    }

    /** Гніт кріпа: повторне натискання гасить, інакше через 30 тіків вибух і загибель тіла. */
    private static boolean toggleFuse(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        boolean burning = CompatReflection.get(host, "getSwellDir") instanceof Integer direction && direction > 0;
        // Невидимий кріп гніту не рахує.
        host.setInvisible(false);
        return CompatReflection.call(host, "setSwellDir", burning ? -1 : 1);
    }

    /** Різновид 2 (підривник) після удару підпалює себе й гине; в одержимого тіла це звичайний удар. */
    private static boolean feralGoblinHit(AbilityContext ctx) {
        if (ctx.target() == null) {
            return false;
        }
        if (CompatReflection.get(ctx.host(), "getVariant") instanceof Integer variant && variant == 2) {
            return plainHit(ctx);
        }
        mobHit(ctx.host(), ctx.target());
        return true;
    }

    private static void mobHit(LivingEntity host, LivingEntity victim) {
        if (host instanceof Mob mob) {
            PossessionManager.holdTarget(host, victim, HOLD_TICKS);
            mob.doHurtTarget(victim);
            PossessionManager.markProvokedByPossessedHost(host, victim);
        }
    }

    // ---------------------------------------------------------------- власна поведінка мода проти гравця в тілі

    /**
     * Моби Gaia реагують на гравця поруч, а той, хто в тілі, завжди поруч: ховаються, телепортуються, міняють
     * зброю. Обидві сторони: aiStep мода робить це й на клієнті.
     */
    private static void onEntityTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Mob mob) {
            Consumer<Mob> guard = tickGuards().get(mob.getType());
            if (guard != null && isPossessed(mob)) {
                guard.accept(mob);
            }
        }
    }

    private static Map<EntityType<?>, Consumer<Mob>> tickGuards() {
        Map<EntityType<?>, Consumer<Mob>> guards = tickGuards;
        if (guards == null) {
            guards = new HashMap<>();
            putGuard(guards, "ant_salvager", GrimoireOfGaiaAbilities::keepSalvagerAlive);
            putGuard(guards, "behender", mob -> CompatReflection.setField(mob, "teleportTimer", 0));
            putGuard(guards, "deathword", mob -> CompatReflection.setField(mob, "spawnTimer", 0));
            putGuard(guards, "valkyrie", mob -> CompatReflection.setField(mob, "aggression", 0));
            for (String switcher : List.of("bee", "cecaelia", "hunter", "kobold", "siren")) {
                putGuard(guards, switcher, mob -> CompatReflection.setField(mob, "timer", 0));
            }
            tickGuards = guards;
        }
        return guards;
    }

    private static void putGuard(Map<EntityType<?>, Consumer<Mob>> guards, String path, Consumer<Mob> guard) {
        BuiltInRegistries.ENTITY_TYPE.getOptional(gaia(path)).ifPresent(type -> guards.put(type, guard));
    }

    /**
     * AntSalvager.aiStep видаляє мурашку, щойно вона в повітрі після 40 тіків життя, а кожні 60 тіків дозволяє
     * сховатися (невразливість), якщо поруч гравець.
     */
    private static void keepSalvagerAlive(Mob mob) {
        if (mob.tickCount > 40 && (!mob.onGround() || mob.tickCount % 60 == 0)) {
            mob.tickCount = 1;
        }
        CompatReflection.setField(mob, "canHide", false);
        if (!mob.level().isClientSide && Boolean.TRUE.equals(CompatReflection.get(mob, "isHiding"))) {
            CompatReflection.call(mob, "setGoals", 0);
            CompatReflection.call(mob, "setHiding", false);
            mob.removeEffect(MobEffects.INVISIBILITY);
        }
    }

    /** Аури накладають ефекти з ambient = true; удари й зілля цього не роблять. */
    private static void onEffectApplicable(MobEffectEvent.Applicable event) {
        MobEffectInstance effect = event.getEffectInstance();
        LivingEntity entity = event.getEntity();
        if (effect == null || !effect.isAmbient() || entity.level().isClientSide) {
            return;
        }
        LivingEntity host = entity instanceof ServerPlayer player ? PossessionManager.findPossessedHost(player)
                : PossessionManager.getPossessorId(entity) != null ? entity : null;
        if (host == null) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
        Holder<MobEffect> aura = id.getNamespace().equals(MOD_ID) ? OWN_AURAS.get(id.getPath()) : null;
        if (aura != null && effect.is(aura)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    /** Spriggan.aiStep знімає невидимість, коли гравець поруч, тобто й через самого гравця в тілі. */
    private static void onEffectRemove(MobEffectEvent.Remove event) {
        LivingEntity entity = event.getEntity();
        if (event.getCure() == null && event.getEffect().is(MobEffects.INVISIBILITY)
                && !entity.level().isClientSide && is(entity, "spriggan")
                && PossessionManager.getPossessorId(entity) != null
                && entity.getPersistentData().getLong(INVISIBLE_UNTIL) > entity.level().getGameTime()) {
            event.setCanceled(true);
        }
    }

    private static boolean isPossessed(Mob mob) {
        return mob.level().isClientSide
                ? mob.level().players().stream().anyMatch(player -> PossessionManager.isBeta16HostForPlayer(player, mob))
                : PossessionManager.getPossessorId(mob) != null;
    }

    private static boolean is(LivingEntity entity, String path) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).equals(gaia(path));
    }

    private static ResourceLocation gaia(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
