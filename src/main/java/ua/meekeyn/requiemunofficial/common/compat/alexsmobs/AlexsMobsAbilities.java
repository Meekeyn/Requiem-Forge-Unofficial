package ua.meekeyn.requiemunofficial.common.compat.alexsmobs;

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import ua.meekeyn.requiemunofficial.common.hook.LivingPostTickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.TickEvent;
import ua.meekeyn.requiemunofficial.common.compat.CompatRules;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionSummons;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.util.ModTags;

/**
 * Атаки й здібності мобів Alex's Mobs (alexsmobs). Викликається, лише якщо мод встановлено.
 *
 * <p>Клавіші не імітують мод, а запускають його власні механіки: шкоду, дальність і паузи рахує сам моб.
 * ШІ одержимого тіла не працює, а tick() — працює. Тому те, що мод робить у tick(), досить увімкнути
 * (анімація, прапорець, ціль), а те, що він робить у цілях ШІ, виконує {@link #runGoal}.
 */
public final class AlexsMobsAbilities {

    private static final String MOD = "alexsmobs";
    private static final String BUSY = "RequiemAlexBusy";
    private static final int MAX_SEGMENTS = 64;
    /** Найбільша швидкість, якої кит сягає у власному розгоні. */
    private static final double MAX_FORWARDED_SPEED = 1.8D;

    private static final Set<String> SLEEPERS = Set.of("bunfungus", "cachalot_whale", "jerboa", "potoo",
            "snow_leopard", "tiger");
    private static final Set<String> SITTERS = Set.of("gelada_monkey", "seagull", "snow_leopard", "tasmanian_devil",
            "tiger");
    /** Моби з власним прапорцем польоту: від нього залежать анімація крил і частина механік. */
    private static final Set<String> FLYERS = Set.of("bald_eagle", "blue_jay", "crimson_mosquito", "crow",
            "enderiophage", "flutter", "potoo", "seagull", "shoebill", "soul_vulture", "tarantula_hawk", "toucan",
            "warped_mosco");
    /** Ці літають завжди, без окремого вмикання польоту. */
    private static final Set<String> ALWAYS_FLYING = Set.of("crimson_mosquito", "enderiophage", "flutter");

    /** Тіла, яким мод зараз сам задає швидкість; її треба передати гравцеві. */
    private static final Map<UUID, Forward> FORWARDED = new HashMap<>();

    private AlexsMobsAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar.sameBody(AlexsMobsAbilities::isOwnSegment);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingEvent.LivingTickEvent.class, AlexsMobsAbilities::beforeEntityTick);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingPostTickEvent.class, AlexsMobsAbilities::afterEntityTick);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, TickEvent.PlayerTickEvent.class, AlexsMobsAbilities::syncFlight);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingAttackEvent.class, AlexsMobsAbilities::onIncomingDamage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, MobEffectEvent.Applicable.class, AlexsMobsAbilities::onEffect);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerStoppedEvent.class, event -> FORWARDED.clear());
        registerStrikes(registrar);
        registerGoalAttacks(registrar);
        registerRangedAttacks(registrar);
        registerCharges(registrar);
        registerGrabs(registrar);
        registerRangedAbilities(registrar);
        registerUtility(registrar);
    }

    // ---------------------------------------------------------------- реєстрація

    /** Удари, які мод починає в doHurtTarget() чи анімацією, а шкоду завдає пізніше у tick(). */
    private static void registerStrikes(CompatRegistrar registrar) {
        registrar.attack("moose", 20, 4.5D, ctx -> strike(ctx, 12))
                .attack("tusklin", 20, 4.5D, ctx -> strike(ctx, 10))
                .attack("bison", 20, 4.5D, ctx -> strike(ctx, 14))
                .attack("elephant", 25, 6.5D, ctx -> strike(ctx, 20))
                .attack("rhinoceros", 25, 6.5D, ctx -> strike(ctx, 23))
                .attack("gorilla", 20, 4.5D, ctx -> strike(ctx, 14))
                .attack("frilled_shark", 20, 4.5D, ctx -> strike(ctx, 15))
                .attack("emu", 20, 4.5D, ctx -> strike(ctx, 18))
                .attack("gelada_monkey", 20, 4.5D, ctx -> strike(ctx, 10))
                .attack("raccoon", 20, 4.5D, ctx -> strike(ctx, 8))
                .attack("leafcutter_ant", 20, 3.0D, ctx -> strike(ctx, 14))
                .attack("tasmanian_devil", 20, 4.5D, ctx -> strike(ctx, 8))
                .attack("shoebill", 20, 4.5D, ctx -> strike(ctx, 12))
                .attack("capuchin_monkey", 20, 4.5D, ctx -> strike(ctx, 13))
                .attack("froststalker", 20, 4.5D, ctx -> strike(ctx, 11))
                .attack("orca", 20, 6.5D, ctx -> strike(ctx, 9))
                .attack("rattlesnake", 20, 3.0D, ctx -> strike(ctx, 11))
                .attack("dropbear", 20, 4.5D, ctx -> strike(ctx, 12))
                .attack("crocodile", 25, 5.0D, ctx -> strike(ctx, 11))
                .attack("grizzly_bear", 20, 4.5D, ctx -> strike(ctx, 9, "ANIMATION_SWIPE_L", "ANIMATION_SWIPE_R"))
                .attack("kangaroo", 20, 4.5D, ctx -> strike(ctx, 10, "ANIMATION_KICK", "ANIMATION_PUNCH_L",
                        "ANIMATION_PUNCH_R"))
                .attack("anteater", 20, 4.5D, ctx -> strike(ctx, 9, "ANIMATION_SLASH_L", "ANIMATION_SLASH_R"))
                .attack("snow_leopard", 20, 4.5D, ctx -> strike(ctx, 9, "ANIMATION_ATTACK_L", "ANIMATION_ATTACK_R"))
                .attack("skelewag", 25, 4.5D, ctx -> strike(ctx, 25, "ANIMATION_SLASH", "ANIMATION_STAB"))
                .attack("bunfungus", 20, 4.5D, ctx -> strike(ctx, 7, "ANIMATION_SLAM", "ANIMATION_BELLY"))
                .attack("mantis_shrimp", 20, 3.5D, ctx -> hurt(ctx, 8))
                .attack("cosmaw", 20, 4.5D, ctx -> hurt(ctx, 10))
                .attack("alligator_snapping_turtle", 25, 3.5D, AlexsMobsAbilities::snap)
                .attack("warped_mosco", 30, 4.5D, AlexsMobsAbilities::moscoAttack)
                .attack("void_worm", 20, 7.5D, AlexsMobsAbilities::wormBite)
                .attack("crimson_mosquito", 20, 3.0D, AlexsMobsAbilities::sip);
        // Звичайний укус без додаткових ефектів, яких немає в моді; отруту комодо й багатоніжка додають самі.
        for (String biter : new String[]{"anaconda", "cachalot_whale", "centipede_head", "endergrade", "enderiophage",
                "gazelle", "giant_squid", "komodo_dragon", "laviathan", "mimic_octopus", "rocky_roller", "skreecher",
                "skunk", "soul_vulture", "spectre", "sunbird"}) {
            registrar.attack(biter, 20, biter.equals("laviathan") || biter.equals("cachalot_whale")
                    || biter.equals("giant_squid") ? 6.5D : 4.5D, ctx -> hurt(ctx, 0));
        }
    }

    /** Удари, шкоду яких мод завдає прямо в цілі ШІ. */
    private static void registerGoalAttacks(CompatRegistrar registrar) {
        registrar.attack("tiger", 20, 5.0D, AlexsMobsAbilities::tigerPaw)
                .attack("caiman", 20, 4.5D, ctx -> {
                    Goal goal = goal(ctx, "CaimanAIMelee");
                    return goal != null && CompatReflection.setField(goal, "grabTime", 0)
                            && runGoal(ctx, goal, 6, null, elapsed -> intField(goal, "grabTime") >= 0, null);
                })
                .attack("sea_bear", 15, 4.5D, ctx -> {
                    Goal goal = goal(ctx, "AttackAI");
                    return goal != null && CompatReflection.setField(ctx.host(), "circleCooldown", 0)
                            && runGoal(ctx, goal, 10, null, elapsed -> true, null);
                })
                .attack("tarantula_hawk", 20, 4.5D, AlexsMobsAbilities::sting)
                .attack("farseer", 15, 4.5D, ctx -> {
                    Goal goal = goal(ctx, "AttackGoal");
                    return goal != null && CompatReflection.setField(goal, "attackDecision", false)
                            && CompatReflection.setField(goal, "timeSinceLastSuccessfulAttack", 0)
                            && runGoal(ctx, goal, 9, null, elapsed -> true,
                            () -> setData(ctx.host(), "MELEEING", false));
                });
    }

    /** Моби, чия єдина атака в моді — дальня: вона й висить на клавіші атаки. */
    private static void registerRangedAttacks(CompatRegistrar registrar) {
        registrar.attack("warped_toad", 20, 8.0D, AlexsMobsAbilities::tongue)
                .attack("mudskipper", 15, 8.0D, ctx -> {
                    Goal goal = ctx.target() != null && ctx.host().distanceTo(ctx.target()) < 8.0F
                            ? goal(ctx, "MudskipperAIAttack") : null;
                    return goal != null && CompatReflection.setField(goal, "shootCooldown", 0)
                            && runGoal(ctx, goal, 1, null, elapsed -> true, null);
                })
                .attack("straddler", 30, 24.0D, ctx -> strike(ctx, 23, "ANIMATION_LAUNCH"))
                .attack("guster", 60, 16.0D, ctx -> ctx.target() != null && !isBusy(ctx.host())
                        && CompatReflection.call(ctx.host(), "spit", ctx.target()))
                .attack("flutter", 15, 24.0D, ctx -> {
                    if (ctx.target() == null || CompatRules.blocks(ctx.host().isBaby())) {
                        return false;
                    }
                    hold(ctx, 10);
                    return CompatReflection.call(ctx.host(), "setupShooting");
                });
    }

    private static void registerCharges(CompatRegistrar registrar) {
        registrar.ability("tiger", 70, 12.0D, AlexsMobsAbilities::tigerLeap)
                .ability("snow_leopard", 20, 10.0D, AlexsMobsAbilities::leopardLeap)
                .ability("elephant", 400, 20.0D, AlexsMobsAbilities::elephantCharge)
                .ability("bison", 40, 20.0D, AlexsMobsAbilities::bisonCharge)
                .ability("orca", 80, 12.0D, ctx -> breach(ctx, "OrcaAIMeleeJump"))
                .ability("bone_serpent", 80, 12.0D, ctx -> breach(ctx, "BoneSerpentAIMeleeJump"))
                .ability("bunfungus", 10, 16.0D, AlexsMobsAbilities::bunfungusLeap)
                .ability("cachalot_whale", 100, 48.0D, AlexsMobsAbilities::whaleCharge)
                .ability("rocky_roller", 20, 20.0D, AlexsMobsAbilities::roll)
                .ability("terrapin", 100, 8.0D, AlexsMobsAbilities::spin)
                .ability("bald_eagle", 60, 20.0D, AlexsMobsAbilities::eagleDive)
                .ability("soul_vulture", 200, 20.0D, AlexsMobsAbilities::vultureDive);
    }

    private static void registerGrabs(CompatRegistrar registrar) {
        registrar.ability("anaconda", 20, 4.0D, AlexsMobsAbilities::strangle)
                .ability("giant_squid", 40, 7.0D, ctx -> {
                    Goal goal = ctx.target() != null && ctx.host().distanceTo(ctx.target()) < 7.0F
                            ? goal(ctx, "AIMelee") : null;
                    return goal != null && runGoal(ctx, goal, 200, null,
                            elapsed -> flag(ctx.host(), "isGrabbing"), null);
                })
                .ability("crocodile", 40, 5.0D, AlexsMobsAbilities::deathRoll)
                .ability("catfish", 60, 4.0D, AlexsMobsAbilities::swallow)
                .ability("guster", 65, 4.0D, AlexsMobsAbilities::lift);
    }

    private static void registerRangedAbilities(CompatRegistrar registrar) {
        registrar.ability("farseer", 100, 32.0D, AlexsMobsAbilities::laser)
                .ability("froststalker", 80, 8.0D, AlexsMobsAbilities::shakeSpikes)
                .ability("void_worm", 40, 48.0D, AlexsMobsAbilities::wormVolley)
                .ability("warped_mosco", 60, 20.0D, AlexsMobsAbilities::moscoAbility)
                .ability("crimson_mosquito", 20, 16.0D, ctx -> {
                    LivingEntity host = ctx.host();
                    if (ctx.target() == null || CompatRules.blocks(flag(host, "isSick") || intValue(host, "getBloodLevel") <= 0)) {
                        return false;
                    }
                    hold(ctx, 8);
                    return CompatReflection.call(host, "setupShooting");
                })
                .ability("capuchin_monkey", 20, 15.0D, AlexsMobsAbilities::throwItem)
                .ability("mimicube", 30, 15.0D, ctx -> {
                    // Стріляти з лука мімікуб мода не вміє: з ним він сам падає з помилкою.
                    if (ctx.target() == null || !(ctx.host() instanceof RangedAttackMob ranged)
                            || !(ctx.host().getMainHandItem().getItem() instanceof TridentItem)) {
                        return false;
                    }
                    ranged.performRangedAttack(ctx.target(), 1.0F);
                    return true;
                })
                .ability("skunk", 300, 8.0D, AlexsMobsAbilities::spray)
                .ability("murmur", 60, 16.0D, AlexsMobsAbilities::sendHead);
    }

    private static void registerUtility(CompatRegistrar registrar) {
        registrar.ability("sunbird", 100, 8.0D, ctx -> {
                    // Мод палить лише нежить поблизу, тож без неї промені не вмикаються.
                    return !flag(ctx.host(), "isScorching")
                            && CompatReflection.get(ctx.host(), "getScorchingMobs") instanceof List<?> mobs
                            && !mobs.isEmpty() && CompatReflection.call(ctx.host(), "setScorching", true);
                })
                .ability("tasmanian_devil", 80, 4.0D, ctx -> {
                    if (isBusy(ctx.host()) || takeFood(ctx, "tasmanian_devil_howling_foods").isEmpty()) {
                        return false;
                    }
                    AbilityEffects.playSound(ctx.host(), SoundEvents.FOX_EAT);
                    setBusy(ctx.host(), 40);
                    return animate(ctx.host(), "ANIMATION_HOWL");
                })
                .ability("maned_wolf", 130, 4.0D, ctx -> {
                    ItemStack food = takeFood(ctx, "maned_wolf_stench_foods");
                    if (food.isEmpty()) {
                        return false;
                    }
                    CompatReflection.call(ctx.host(), "eatItemEffect", food);
                    return CompatReflection.call(ctx.host(), "setShakingTime",
                            100 + ctx.host().getRandom().nextInt(30));
                })
                .ability("blue_jay", 40, 4.0D, ctx -> {
                    if (intValue(ctx.host(), "getSingTime") > 0 || takeFood(ctx, "blue_jay_alert_foods").isEmpty()) {
                        return false;
                    }
                    ctx.host().heal(3.0F);
                    return CompatReflection.call(ctx.host(), "setSingTime", 40);
                })
                .ability("platypus", 100, 4.0D, AlexsMobsAbilities::digForItems)
                .ability("anteater", 40, 4.0D, AlexsMobsAbilities::lickAnts)
                .ability("shoebill", 200, 4.0D, AlexsMobsAbilities::fish)
                .ability("hummingbird", 200, 4.0D, AlexsMobsAbilities::pollinate)
                .ability("mungus", 1200, 20.0D, AlexsMobsAbilities::fungalBeam)
                .ability("mimic_octopus", 200, 7.0D, AlexsMobsAbilities::mimic);
    }

    // ---------------------------------------------------------------- удари

    /** Мод сам вибирає анімацію удару в doHurtTarget() і б'є того, хто в getTarget(). */
    private static boolean strike(AbilityContext ctx, int ticks) {
        if (ctx.target() == null || isBusy(ctx.host())) {
            return false;
        }
        clearIdleAnimation(ctx.host());
        return hurt(ctx, ticks);
    }

    /** Те саме для мобів, яким анімацію удару вибирає ціль ШІ, а не doHurtTarget(). */
    private static boolean strike(AbilityContext ctx, int ticks, String... animations) {
        if (ctx.target() == null || isBusy(ctx.host())) {
            return false;
        }
        hold(ctx, ticks);
        return animate(ctx.host(), animations[ctx.host().getRandom().nextInt(animations.length)]);
    }

    private static boolean hurt(AbilityContext ctx, int holdTicks) {
        if (ctx.target() == null || isBusy(ctx.host()) || !(ctx.host() instanceof Mob mob)) {
            return false;
        }
        if (holdTicks > 0) {
            hold(ctx, holdTicks);
        }
        // Частина мобів повертає тут false, хоча удар уже почато.
        mob.doHurtTarget(ctx.target());
        return true;
    }

    /** Черепаха сама розкриває пащу, щойно має ціль, і клацає нею за мить. */
    private static boolean snap(AbilityContext ctx) {
        if (ctx.target() == null || CompatRules.blocks(ctx.host().distanceTo(ctx.target()) >= 2.3F)) {
            return false;
        }
        hold(ctx, 20);
        return true;
    }

    private static boolean moscoAttack(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (!flag(host, "isFlying")) {
            return strike(ctx, 15, "ANIMATION_PUNCH_L", "ANIMATION_PUNCH_R");
        }
        if (ctx.target() == null || isBusy(host)) {
            return false;
        }
        ctx.target().hurt(host.damageSources().mobAttack(host), 5.0F);
        return CompatReflection.call(host, "knockbackRidiculous", ctx.target(), 1.0F);
    }

    private static boolean wormBite(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null) {
            return false;
        }
        CompatReflection.call(host, "openMouth", 15);
        CompatReflection.call(host, "launch", ctx.target(), true);
        return CompatReflection.call(host, "wormAttack", ctx.target(), host.damageSources().mobAttack(host),
                8.0F + host.getRandom().nextFloat() * 8.0F);
    }

    /** Один ковток комара: у моді він робить їх щосекунди, сидячи на жертві; тіло гравця нікуди не сідає. */
    private static boolean sip(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || CompatRules.blocks(flag(host, "isSick"))) {
            return false;
        }
        int blood = intValue(host, "getBloodLevel");
        if (ctx.target().hurt(host.damageSources().mobAttack(host), 2.0F) && blood <= 3) {
            CompatReflection.call(host, "setBloodLevel", blood + 1);
            AbilityEffects.playSound(host, SoundEvents.HONEY_DRINK);
        }
        return true;
    }

    private static boolean tigerPaw(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = ctx.target() == null ? null : goal(ctx, "AIMelee");
        if (goal == null) {
            return false;
        }
        clearIdleAnimation(host);
        // Поки триває пауза стрибка, тигр б'є лапами.
        return CompatReflection.setField(goal, "jumpAttemptCooldown", 70)
                && runGoal(ctx, goal, 13, null, elapsed -> true, null);
    }

    private static boolean sting(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null) {
            return false;
        }
        // Уже паралізовану здобич оса в моді не жалить, а тягне в нору: тілу гравця лишаємо звичайний укус.
        boolean stung = ctx.target().getActiveEffects().stream()
                .anyMatch(effect -> id("debilitating_sting").equals(BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect())));
        Goal goal = stung ? null : goal(ctx, "AIMelee");
        if (goal == null) {
            return stung && hurt(ctx, 0);
        }
        return CompatReflection.setField(goal, "orbitCooldown", 0)
                && runGoal(ctx, goal, 12, null, elapsed -> intField(goal, "orbitCooldown") == 0, null);
    }

    private static boolean tongue(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = ctx.target() == null || host.distanceTo(ctx.target()) >= 8.0F || flag(host, "isTongueOut")
                || floatField(host, "attackProgress") > 0.0F ? null : goal(ctx, "TongueAttack");
        // Язик тягне й б'є сам tick(), доки ціль утримується; ціль ШІ лише викидає його.
        return goal != null && CompatReflection.setField(goal, "spitCooldown", 0)
                && runGoal(ctx, goal, 30, null, elapsed -> {
                    CompatReflection.setField(goal, "spitCooldown", 10);
                    return elapsed < 3 || floatField(host, "attackProgress") > 0.0F;
                }, null);
    }

    // ---------------------------------------------------------------- стрибки й розгони

    /** Стрибок тигра: збиває здобич і до п'яти секунд рве її під собою. Присідання відпускає. */
    private static boolean tigerLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = ctx.target() == null || CompatRules.blocks(!host.onGround()) || flag(host, "isHolding") ? null : goal(ctx, "AIMelee");
        if (goal == null) {
            return false;
        }
        clearIdleAnimation(host);
        return CompatReflection.setField(goal, "jumpAttemptCooldown", 0)
                && runGoal(ctx, goal, 130, null, elapsed -> flag(host, "isHolding")
                ? !ctx.player().isShiftKeyDown() : isAnimation(host, "ANIMATION_LEAP"), null);
    }

    private static boolean leopardLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = ctx.target() == null || CompatRules.blocks(!host.onGround() || host.distanceTo(ctx.target()) <= 4.0F)
                ? null : goal(ctx, "SnowLeopardAIMelee");
        return goal != null && runGoal(ctx, goal, 30, () -> {
            // Підкрадається гравець сам, тож одразу друга частина стрибка.
            CompatReflection.setField(goal, "stalk", true);
            CompatReflection.setField(goal, "secondPartOfLeap", true);
            CompatReflection.setField(goal, "jumpCooldown", 0);
        }, elapsed -> Boolean.TRUE.equals(CompatReflection.field(goal, "stalk"))
                && (elapsed < 6 || !host.onGround()), null);
    }

    /** Розгін бивня рахує tick() слона, доки є ціль: замах, швидкість, удари всім поруч і фінальний кидок. */
    private static boolean elephantCharge(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || isBusy(host)
                || CompatRules.blocks(host.isBaby() || !flag(host, "isTusked") || intField(host, "chargeCooldown") > 0)) {
            return false;
        }
        setBusy(host, 125);
        hold(ctx, 125);
        animate(host, "ANIMATION_CHARGE_PREPARE");
        AbilityTasks.whilePossessed(ctx, 120, 1, elapsed -> elapsed < 25
                || Boolean.TRUE.equals(CompatReflection.field(host, "charging")), () -> {
            CompatReflection.setField(host, "charging", false);
            CompatReflection.setField(host, "chargeCooldown", 400);
            release(ctx);
        });
        return true;
    }

    private static boolean bisonCharge(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || isBusy(host)
                || CompatRules.blocks(host.isBaby() || host.isInWaterOrBubble()
                || host.distanceTo(target) < host.getBbWidth() + 3.0F)) {
            return false;
        }
        setBusy(host, 165);
        hold(ctx, 165);
        animate(host, "ANIMATION_PREPARE_CHARGE");
        AbilityTasks.whilePossessed(ctx, 160, 1, elapsed -> {
            boolean charging = flag(host, "isCharging");
            if (charging && host.distanceTo(target) < host.getBbWidth() + 3.0F && host instanceof Mob mob) {
                mob.doHurtTarget(target);
            }
            return target.isAlive() && (charging || elapsed < 45);
        }, () -> {
            CompatReflection.call(host, "setCharging", false);
            release(ctx);
        });
        return true;
    }

    /** Стрибок із води чи лави на здобич; кістяний змій і косатка мають для нього окрему ціль ШІ. */
    private static boolean breach(AbilityContext ctx, String goalName) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        // Далі за цю відстань мод не стрибає, а лише підпливає.
        Goal goal = target == null || host.distanceToSqr(target.getX(), host.getY(), target.getZ()) >= 150.0D
                ? null : goal(ctx, goalName);
        return goal != null && runGoal(ctx, goal, 60, null, elapsed -> elapsed < 10
                || !host.isInWater() && !host.isInLava(), null);
    }

    private static boolean bunfungusLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        Goal goal = target == null || CompatRules.blocks(!host.onGround() || host.isInWaterOrBubble()
                || host.distanceTo(target) - target.getBbWidth() < 5.0F) ? null : goal(ctx, "BunfungusAIMelee");
        return goal != null && CompatReflection.setField(goal, "jumpCooldown", 0)
                && runGoal(ctx, goal, 30, null, elapsed -> {
                    // Другого стрибка поспіль ціль ШІ не робить: одне натискання — один стрибок.
                    CompatReflection.setField(goal, "jumpCooldown", 10);
                    return Boolean.TRUE.equals(CompatReflection.field(goal, "hasJumped"))
                            && (elapsed < 6 || !host.onGround());
                }, null);
    }

    /** Кит розганяється в aiStep(), доки має ціль і дивиться просто на неї. */
    private static boolean whaleCharge(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || isBusy(host) || CompatRules.blocks(!host.isInWater() || !target.isInWater() || flag(host, "isBeached")
                || intField(host, "chargeCooldown") > 0)) {
            return false;
        }
        setBusy(host, 105);
        hold(ctx, 105);
        forward(ctx, false, () -> flag(host, "isCharging"));
        AbilityTasks.whilePossessed(ctx, 100, 1, elapsed -> target.isAlive()
                && (elapsed < 2 || intField(host, "chargeCooldown") <= 0), () -> {
            CompatReflection.call(host, "setCharging", false);
            stopForward(host);
            release(ctx);
        });
        return true;
    }

    /** Кочення: шкоду мод завдає, лише коли моб сердитий, тобто має ціль поблизу. */
    private static boolean roll(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host) || flag(host, "isRolling") || CompatRules.blocks(intField(host, "rollCooldown") > 0 || !host.onGround())) {
            return false;
        }
        setBusy(host, 75);
        hold(ctx, 75);
        CompatReflection.call(host, "rollFor", 30 + host.getRandom().nextInt(40));
        forward(ctx, true, () -> flag(host, "isRolling"));
        AbilityTasks.whilePossessed(ctx, 72, 1, elapsed -> flag(host, "isRolling"), () -> {
            CompatReflection.call(host, "setRolling", false);
            stopForward(host);
            release(ctx);
        });
        return true;
    }

    private static boolean spin(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host) || flag(host, "isSpinning") || CompatRules.blocks(host.isInWaterOrBubble())) {
            return false;
        }
        int ticks = 100 + host.getRandom().nextInt(100);
        setBusy(host, ticks);
        // Інакше мод приписав би шкоду тому, хто востаннє стрибнув на панцир.
        CompatReflection.setField(host, "lastLauncher", null);
        CompatReflection.setField(host, "spinCounter", 0);
        CompatReflection.call(host, "spinFor", ticks);
        forward(ctx, true, () -> flag(host, "isSpinning"));
        AbilityTasks.whilePossessed(ctx, ticks + 2, 1, elapsed -> flag(host, "isSpinning"), () -> {
            CompatReflection.call(host, "setSpinning", false);
            CompatReflection.setField(host, "spinCounter", 0);
            stopForward(host);
            release(ctx);
        });
        return true;
    }

    /** Пікірування орла: удар або дрібна здобич у кігтях. Ведений гравцем політ замінює рух цілі ШІ. */
    private static boolean eagleDive(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (host.isVehicle()) {
            host.ejectPassengers();
            return true;
        }
        Goal goal = ctx.target() == null || CompatRules.blocks(!flag(host, "isFlying")) ? null : goal(ctx, "AITackle");
        return goal != null && runGoal(ctx, goal, 60, null, elapsed -> !host.isVehicle()
                        && CompatReflection.field(host, "orbitPos") == null,
                () -> CompatReflection.call(host, "setTackling", false));
    }

    private static boolean vultureDive(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = ctx.target() == null || CompatRules.blocks(!flag(host, "isFlying") || intField(host, "tackleCooldown") > 0)
                ? null : goal(ctx, "AITackleMelee");
        return goal != null && runGoal(ctx, goal, 60, null, elapsed -> intField(host, "tackleCooldown") == 0, null);
    }

    // ---------------------------------------------------------------- захвати

    /** Анаконда обвиває жертву й душить її; присідання відпускає. */
    private static boolean strangle(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        Goal goal = target == null || target.getBbWidth() > 2.0F || target.getType() == host.getType()
                || host.distanceTo(target) >= 1.0F + target.getBbWidth() ? null : goal(ctx, "AIMelee");
        if (goal == null) {
            return false;
        }
        CompatReflection.setField(goal, "jumpAttemptCooldown", 0);
        CompatReflection.setField(host, "strangleTimer", 0);
        forward(ctx, false, () -> flag(host, "isStrangling"));
        boolean started = runGoal(ctx, goal, 200, null,
                elapsed -> flag(host, "isStrangling") && !ctx.player().isShiftKeyDown(), () -> stopForward(host));
        if (!started) {
            stopForward(host);
        }
        return started;
    }

    /** Смертельне обертання: мод виконує його у воді з тим, кого крокодил уже тримає в пащі. */
    private static boolean deathRoll(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (CompatRules.blocks(!host.isInWater()) || isBusy(host) || !(host.getFirstPassenger() instanceof LivingEntity prey)) {
            return false;
        }
        setBusy(host, 40);
        PossessionManager.holdTarget(host, prey, 40);
        return animate(host, "ANIMATION_DEATHROLL");
    }

    /** Великий сом ковтає дрібного моба, менші — предмети; якщо ковтати нічого, випльовує проковтнуте. */
    private static boolean swallow(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (!CompatRules.blocks(!host.isInWaterOrBubble() || flag(host, "isFull") || intField(host, "eatCooldown") > 0)) {
            float reach = host.getBbWidth() * 0.65F;
            if (intValue(host, "getCatfishSize") == 2) {
                if (ctx.target() instanceof Mob prey && canSwallow(host, prey)
                        && host.distanceTo(prey) < reach + prey.getBbWidth() + 3.0F
                        && flag(host, "swallowEntity", prey)) {
                    prey.discard();
                    return true;
                }
            } else {
                for (ItemEntity item : host.level().getEntitiesOfClass(ItemEntity.class,
                        host.getBoundingBox().inflate(reach), item -> item.isAlive() && item.getAge() > 35)) {
                    CompatReflection.call(host, "swallowEntity", item);
                    if (!item.isAlive()) {
                        return true;
                    }
                }
            }
        }
        return flag(host, "canSpit") && CompatReflection.call(host, "spit");
    }

    private static boolean canSwallow(LivingEntity host, Mob prey) {
        // Мод зберігає лише власні дані моба, тож одержимих, прикликаних, приручених і названих не чіпаємо.
        return flag(host, "isFood", prey) && !prey.getType().is(ModTags.POSSESSABLE_BOSSES) && !prey.hasCustomName()
                && !prey.isPersistenceRequired() && !prey.isVehicle() && !prey.isPassenger()
                && !(prey instanceof OwnableEntity owned && owned.getOwnerUUID() != null)
                && PossessionManager.getPossessorId(prey) == null && !PossessionSummons.isSummon(prey);
    }

    /** Піщаний вихор підіймає й крутить впритул спійману ціль; рух жертви рахує aiStep() гастера. */
    private static boolean lift(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || isBusy(host) || target.getType() == host.getType()
                || host.distanceTo(target) >= host.getBbWidth() + 1.0F) {
            return false;
        }
        int ticks = 30 + host.getRandom().nextInt(30);
        setBusy(host, ticks);
        CompatReflection.setField(host, "liftingTime", 0);
        CompatReflection.setField(host, "maxLiftTime", ticks);
        PossessionManager.markProvokedByPossessedHost(host, target);
        return CompatReflection.call(host, "setLiftedEntity", target.getId());
    }

    // ---------------------------------------------------------------- дальні здібності

    /** Черга лазера: ціль ШІ сама рахує заряджання, шість пострілів і паузу. */
    private static boolean laser(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = ctx.target() == null || CompatRules.blocks(host.distanceTo(ctx.target()) <= 2.0F)
                || host.hasEffect(MobEffects.BLINDNESS) ? null : goal(ctx, "AttackGoal");
        if (goal == null) {
            return false;
        }
        CompatReflection.setField(goal, "attackDecision", true);
        CompatReflection.setField(goal, "timeSinceLastSuccessfulAttack", 0);
        CompatReflection.setField(goal, "laserCooldown", 0);
        CompatReflection.setField(goal, "laserUseTime", 0);
        CompatReflection.setField(goal, "lasersShot", 0);
        return runGoal(ctx, goal, 90, null, elapsed -> intField(goal, "laserCooldown") == 0, () -> {
            setData(host, "MELEEING", false);
            setData(host, "LASER_ATTACK_LVL", 0);
        });
    }

    /** Те саме, чим морозний сталкер відповідає на удар: трясе шипами й може їх утратити. */
    private static boolean shakeSpikes(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (CompatRules.blocks(!flag(host, "hasSpikes")) || flag(host, "isSpikeShaking")) {
            return false;
        }
        int time = 20 + host.getRandom().nextInt(60);
        CompatReflection.call(host, "setSpikeShaking", true);
        CompatReflection.setField(host, "shakeTime", time);
        return CompatReflection.call(host, "standFor", time + 10);
    }

    private static boolean wormVolley(AbilityContext ctx) {
        if (ctx.target() == null) {
            return false;
        }
        // Снаряди наводяться на getTarget() тіла.
        hold(ctx, 60);
        for (int x = -3; x <= 3; x += 6) {
            for (int y = -3; y <= 3; y += 6) {
                CompatReflection.call(ctx.host(), "spit", new Vec3(x, y, 0.0D), false);
            }
        }
        return true;
    }

    /** На землі — удар об землю; поранений нижче чверті здоров'я моско, як і в моді, плюється. */
    private static boolean moscoAbility(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || isBusy(host)) {
            return false;
        }
        if (host.getHealth() < Math.floor(host.getMaxHealth() * 0.25F)
                || CompatRules.free() && (flag(host, "isFlying") || host.distanceTo(target) >= 4.0F + target.getBbWidth())) {
            setBusy(host, 42);
            hold(ctx, 42);
            animate(host, "ANIMATION_SPIT");
            AbilityTasks.whilePossessed(ctx, 42, 1, elapsed -> {
                if (elapsed > 0 && elapsed % 10 == 0 && AbilityEffects.targetValid(ctx)) {
                    CompatReflection.call(host, "spit", target);
                }
                if (elapsed % 30 == 29) {
                    host.heal(1.0F);
                }
                return true;
            });
            return true;
        }
        if (flag(host, "isFlying") || host.distanceTo(target) >= 4.0F + target.getBbWidth()) {
            return false;
        }
        setBusy(host, 22);
        hold(ctx, 22);
        return animate(host, "ANIMATION_SLAM");
    }

    private static boolean throwItem(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || isBusy(host)) {
            return false;
        }
        setBusy(host, 12);
        // Без дротика мод кидає камінь у getTarget(), а не в ціль дротика.
        hold(ctx, 12);
        CompatReflection.call(host, "setDartTarget", ctx.target());
        animate(host, "ANIMATION_THROW");
        AbilityTasks.whilePossessed(ctx, 10, 1, elapsed -> true,
                () -> CompatReflection.call(host, "setDartTarget", (Object) null));
        return true;
    }

    /** Скунс бризкає назад, тож до ворога треба повернутися спиною. */
    private static boolean spray(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = CompatRules.blocks(host.isBaby() || intField(host, "sprayCooldown") > 0) || intValue(host, "getSprayTime") > 0
                ? null : goal(ctx, "SprayGoal");
        if (goal == null) {
            return false;
        }
        int time = 60 + host.getRandom().nextInt(60);
        CompatReflection.setField(host, "sprayCooldown", 200 + host.getRandom().nextInt(200));
        CompatReflection.call(host, "setSprayTime", time);
        return runGoal(ctx, goal, time + 1, null, elapsed -> true, null);
    }

    /** Голова мурмура — окремий моб із власним ШІ: даємо їй ціль, далі вона нападає сама. */
    private static boolean sendHead(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || isBusy(host) || !(CompatReflection.get(host, "getHead") instanceof Mob head)
                || !head.isAlive()) {
            return false;
        }
        setBusy(host, 160);
        hold(ctx, 160);
        head.setTarget(target);
        PossessionManager.markProvokedByPossessedHost(host, target);
        AbilityTasks.whilePossessed(ctx, 160, 1, elapsed -> AbilityEffects.targetValid(ctx) && head.isAlive(), () -> {
            if (head.getTarget() == target) {
                head.setTarget(null);
            }
            release(ctx);
        });
        return true;
    }

    // ---------------------------------------------------------------- решта механік

    /** Качкодіб, з'ївши редстоун, відчуває й викопує речі з дна; копає там, де його тримає гравець. */
    private static boolean digForItems(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = goal(ctx, "PlatypusAIDigForItems");
        BlockPos bottom = host.blockPosition().below();
        for (int i = 0; i < 2 && host.level().getFluidState(bottom).is(FluidTags.WATER); i++) {
            bottom = bottom.below();
        }
        if (goal == null || !host.level().getFluidState(bottom.above()).is(FluidTags.WATER)
                || !host.level().getBlockState(bottom).is(TagKey.create(Registries.BLOCK, id("platypus_digables")))) {
            return false;
        }
        if (!flag(host, "isSensing")) {
            ItemStack charge = takeFood(ctx, "platypus_chargeables");
            if (charge.isEmpty()) {
                return false;
            }
            CompatReflection.setField(host, "superCharged",
                    charge.is(TagKey.create(Registries.ITEM, id("platypus_super_chargeables"))));
            CompatReflection.call(host, "setSensing", true);
        }
        BlockPos digPos = bottom.immutable();
        RandomSource random = host.getRandom();
        CompatReflection.setField(goal, "digPos", digPos);
        CompatReflection.setField(goal, "digTime", 0);
        CompatReflection.setField(goal, "maxDroppedItems", 2 + random.nextInt(5));
        setBusy(host, 120);
        AbilityTasks.whilePossessed(ctx, 120, 1, elapsed -> {
            // Старий кривдник у моді скасовує копання; тілом керує гравець, тож він вирішує сам.
            host.setLastHurtByMob(null);
            if (!goal.canContinueToUse() || host.distanceToSqr(Vec3.atCenterOf(digPos.above())) > 9.0D) {
                return false;
            }
            goal.tick();
            return true;
        }, () -> {
            goal.stop();
            setBusy(host, 0);
        });
        return true;
    }

    /** Мурахоїд висуває язик і злизує мурах-листорізів; після трьох мод дає йому перепочити. */
    private static boolean lickAnts(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        ResourceLocation ant = id("leafcutter_ant");
        if (isBusy(host) || CompatRules.blocks(intField(host, "antsEatenRecently") >= 3)
                || host.level().getEntitiesOfClass(Mob.class, host.getBoundingBox().inflate(2.6D), mob ->
                BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).equals(ant)).isEmpty()) {
            return false;
        }
        return animate(host, "ANIMATION_TOUNGE_IDLE");
    }

    /** Китоголов рибалить, стоячи у воді; рух зриває спробу. */
    private static boolean fish(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = CompatRules.blocks(flag(host, "isFlying") || !host.isInWater() || intField(host, "fishingCooldown") > 0)
                ? null : goal(ctx, "ShoebillAIFish");
        if (goal == null) {
            return false;
        }
        BlockPos water = host.blockPosition();
        CompatReflection.setField(host, "revengeCooldown", 0);
        CompatReflection.setField(goal, "waterPos", water);
        CompatReflection.setField(goal, "targetPos", water);
        CompatReflection.setField(goal, "idleTime", 0);
        setBusy(host, 60);
        AbilityTasks.whilePossessed(ctx, 60, 1, elapsed -> {
            if (!goal.canContinueToUse() || host.distanceToSqr(Vec3.atCenterOf(water)) > 1.0D && elapsed > 5) {
                return false;
            }
            goal.tick();
            return true;
        }, () -> {
            goal.stop();
            setBusy(host, 0);
        });
        return true;
    }

    /** Колібрі секунду висить над квіткою; кожне четверте запилення мод підганяє ріст культури. */
    private static boolean pollinate(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Goal goal = CompatRules.blocks(host.isBaby() || intField(host, "pollinateCooldown") > 0) ? null
                : goal(ctx, "HummingbirdAIPollinate");
        BlockPos flower = lookedAtBlock(ctx, 4.0D);
        if (goal == null || flower == null || !flag(goal, "isValidTarget", host.level(), flower)) {
            return false;
        }
        setBusy(host, 22);
        AbilityTasks.whilePossessed(ctx, 22, 1, elapsed -> {
            if (host.distanceToSqr(Vec3.atCenterOf(flower)) > 9.0D
                    || !flag(goal, "isValidTarget", host.level(), flower)) {
                return false;
            }
            if (elapsed < 20) {
                return true;
            }
            CompatReflection.setField(goal, "blockPos", flower);
            CompatReflection.call(goal, "pollinate");
            return false;
        });
        return true;
    }

    /** Промінь мунгуса: десять секунд світить на гриб свого виду, розрощує його й утрачає один гриб із себе. */
    private static boolean fungalBeam(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        BlockPos mushroom = lookedAtBlock(ctx, 20.0D);
        if (mushroom == null || isBusy(host) || CompatRules.blocks(intValue(host, "getMushroomCount") <= 0
                || intField(host, "beamCounter") < 0) || !flag(host, "isMushroomTarget", mushroom)
                || !flag(host, "hasLineOfSightMushroom", mushroom)) {
            return false;
        }
        setBusy(host, 210);
        CompatReflection.setField(host, "beamCounter", 0);
        CompatReflection.call(host, "setBeamTarget", mushroom);
        AbilityTasks.whilePossessed(ctx, 210, 1,
                elapsed -> CompatReflection.get(host, "getBeamTarget") != null, () -> {
                    CompatReflection.call(host, "setBeamTarget", (Object) null);
                    setBusy(host, 0);
                });
        return true;
    }

    /** Приручений восьминіг лякає ціль чужою подобою (покращений ще й б'є); інакше маскується під блок під собою. */
    private static boolean mimic(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (flag(host, "isStopChange")) {
            return false;
        }
        if (ctx.target() != null && host instanceof TamableAnimal pet && pet.isTame()) {
            Goal goal = goal(ctx, "AIAttack");
            return goal != null && CompatReflection.setField(goal, "executionCooldown", 0)
                    && runGoal(ctx, goal, 130, null, elapsed -> intField(goal, "executionCooldown") == 0, null);
        }
        // Нижче y=1 мод блока під собою не шукає, і маскування не вмикається.
        return !isBusy(host) && CompatReflection.call(host, "mimicEnvironment")
                && CompatReflection.get(host, "getMimickedBlock") != null;
    }

    // ---------------------------------------------------------------- цілі ШІ мода

    /** Ціль ШІ за простим іменем класу; null, якщо тіло зайняте іншою механікою. */
    @Nullable
    private static Goal goal(AbilityContext ctx, String simpleName) {
        if (ctx.host() instanceof Mob mob && !isBusy(mob)) {
            for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
                if (wrapped.getGoal().getClass().getSimpleName().equals(simpleName)) {
                    return wrapped.getGoal();
                }
            }
        }
        return null;
    }

    /**
     * Виконує ціль ШІ мода замість її вимкненого селектора: з її власними умовами, шкодою і паузами.
     * Швидкість, яку ціль задає тілу, передаємо гравцеві.
     *
     * @param afterStart викликається одразу після start()
     * @param keep       отримує лічильник тіків; false завершує механіку (перший тік не перевіряється)
     */
    private static boolean runGoal(AbilityContext ctx, Goal goal, int ticks, @Nullable Runnable afterStart,
                                   IntPredicate keep, @Nullable Runnable onEnd) {
        LivingEntity host = ctx.host();
        hold(ctx, ticks + 2);
        if (!goal.canUse()) {
            release(ctx);
            return false;
        }
        setBusy(host, ticks + 2);
        Vec3 initial = host.getDeltaMovement();
        goal.start();
        forwardChange(ctx, initial);
        if (afterStart != null) {
            afterStart.run();
        }
        AbilityTasks.whilePossessed(ctx, ticks, 1, elapsed -> {
            if (elapsed > 0 && !(goal.canContinueToUse() && keep.test(elapsed))) {
                return false;
            }
            Vec3 before = host.getDeltaMovement();
            goal.tick();
            forwardChange(ctx, before);
            return true;
        }, () -> {
            goal.stop();
            if (onEnd != null) {
                onEnd.run();
            }
            release(ctx);
        });
        return true;
    }

    // ---------------------------------------------------------------- рух

    /** ground — моб котиться по землі: вертикальну швидкість рахуємо самі, бо сервер не знає швидкості падіння гравця. */
    private static final class Forward {
        private final ServerPlayer player;
        private final boolean ground;
        private final BooleanSupplier active;
        private boolean started;

        private Forward(ServerPlayer player, boolean ground, BooleanSupplier active) {
            this.player = player;
            this.ground = ground;
            this.active = active;
        }
    }

    private static void forward(AbilityContext ctx, boolean ground, BooleanSupplier active) {
        if (PossessionManager.usesBeta16PlayerBody(ctx.host())) {
            FORWARDED.put(ctx.host().getUUID(), new Forward(ctx.player(), ground, active));
        }
    }

    private static void stopForward(LivingEntity host) {
        FORWARDED.remove(host.getUUID());
    }

    /** Одержимим тілом рухає гравець, тож швидкість, яку мод задав тілу у своєму tick(), віддаємо йому. */
    private static void forwardMotion(Mob host) {
        Forward forward = FORWARDED.get(host.getUUID());
        if (forward == null || !forward.active.getAsBoolean()) {
            return;
        }
        Vec3 motion = host.getDeltaMovement();
        if (forward.ground) {
            double y = !forward.started ? motion.y : forward.player.onGround() ? 0.0D
                    : (ua.meekeyn.requiemunofficial.common.compat.PlayerMovement.of(forward.player).y - 0.08D) * 0.98D;
            motion = new Vec3(motion.x, y, motion.z);
        } else if (motion.length() > MAX_FORWARDED_SPEED) {
            motion = motion.normalize().scale(MAX_FORWARDED_SPEED);
        }
        forward.started = true;
        setMotion(forward.player, motion);
    }

    private static void forwardChange(AbilityContext ctx, Vec3 before) {
        Vec3 motion = ctx.host().getDeltaMovement();
        if (!motion.equals(before) && PossessionManager.usesBeta16PlayerBody(ctx.host())) {
            setMotion(ctx.player(), motion);
        }
    }

    private static void setMotion(ServerPlayer player, Vec3 motion) {
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        player.fallDistance = 0.0F;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    // ---------------------------------------------------------------- доступ до мода

    private static void hold(AbilityContext ctx, int ticks) {
        if (ctx.target() != null) {
            PossessionManager.holdTarget(ctx.host(), ctx.target(), ticks);
        }
    }

    /** Механіка скінчилася: тіло більше не зайняте й не має цілі. */
    private static void release(AbilityContext ctx) {
        setBusy(ctx.host(), 0);
        if (ctx.target() != null && AbilityEffects.stillPossessed(ctx)) {
            PossessionManager.holdTarget(ctx.host(), ctx.target(), 0);
        } else if (ctx.host() instanceof Mob mob) {
            mob.setTarget(null);
        }
    }

    private static boolean isBusy(LivingEntity host) {
        return host.getPersistentData().getLong(BUSY) > host.level().getGameTime();
    }

    private static void setBusy(LivingEntity host, int ticks) {
        host.getPersistentData().putLong(BUSY, host.level().getGameTime() + ticks);
    }

    private static boolean animate(LivingEntity host, String field) {
        Object animation = CompatReflection.field(host, field);
        if (animation == null || !CompatReflection.call(host, "setAnimation", animation)) {
            return false;
        }
        CompatReflection.call(host, "setAnimationTick", 0);
        return true;
    }

    private static boolean isAnimation(LivingEntity host, String field) {
        return CompatReflection.get(host, "getAnimation") == CompatReflection.field(host, field);
    }

    /** Позіхання чи помахування хвостом не повинні блокувати удар: мод б'є лише без іншої анімації. */
    private static void clearIdleAnimation(LivingEntity host) {
        animate(host, "NO_ANIMATION");
    }

    @SuppressWarnings("unchecked")
    private static <T> void setData(LivingEntity host, String field, T value) {
        if (CompatReflection.field(host, field) instanceof EntityDataAccessor<?> accessor) {
            host.getEntityData().set((EntityDataAccessor<T>) accessor, value);
        }
    }

    private static boolean flag(Object owner, String method, Object... args) {
        return Boolean.TRUE.equals(CompatReflection.get(owner, method, args));
    }

    private static int intValue(Object owner, String method) {
        return CompatReflection.get(owner, method) instanceof Number number ? number.intValue() : 0;
    }

    private static int intField(Object owner, String name) {
        return CompatReflection.field(owner, name) instanceof Number number ? number.intValue() : 0;
    }

    private static float floatField(Object owner, String name) {
        return CompatReflection.field(owner, name) instanceof Number number ? number.floatValue() : 0.0F;
    }

    /** Забирає одну штуку їжі, якою мод запускає механіку: з рук гравця чи тіла або з землі поруч. */
    private static ItemStack takeFood(AbilityContext ctx, String tagPath) {
        TagKey<Item> tag = TagKey.create(Registries.ITEM, id(tagPath));
        for (LivingEntity holder : new LivingEntity[]{ctx.player(), ctx.host()}) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = holder.getItemInHand(hand);
                if (stack.is(tag)) {
                    ItemStack food = stack.copyWithCount(1);
                    if (!ctx.player().isCreative()) {
                        stack.shrink(1);
                    }
                    return food;
                }
            }
        }
        for (ItemEntity item : ctx.host().level().getEntitiesOfClass(ItemEntity.class,
                ctx.host().getBoundingBox().inflate(1.5D), item -> item.isAlive() && item.getItem().is(tag))) {
            ItemStack left = item.getItem().copy();
            ItemStack food = left.split(1);
            if (left.isEmpty()) {
                item.discard();
            } else {
                item.setItem(left);
            }
            return food;
        }
        if (CompatRules.free()) {
            // Без умов їжа не потрібна: механіці досить будь-якого предмета з її тегу.
            return BuiltInRegistries.ITEM.getTag(tag).flatMap(items -> items.stream().findFirst())
                    .map(ItemStack::new).orElse(ItemStack.EMPTY);
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    private static BlockPos lookedAtBlock(AbilityContext ctx, double range) {
        Vec3 eye = ctx.host().getEyePosition();
        BlockHitResult hit = ctx.host().level().clip(new ClipContext(eye,
                eye.add(ctx.player().getLookAngle().scale(range)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                ctx.host()));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().immutable() : null;
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(MOD, path);
    }

    // ---------------------------------------------------------------- події одержимих тіл

    /** Удари мода б'ють усіх навколо, тож PvP, команди й прикликаних помічників перевіряємо тут. */
    private static void onIncomingDamage(LivingAttackEvent event) {
        if (!(event.getSource().getEntity() instanceof Mob attacker) || !(attacker.level() instanceof ServerLevel level)
                || !MOD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).getNamespace())) {
            return;
        }
        // Відіслана голова мурмура б'є від імені тіла.
        Mob host = BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).equals(id("murmur_head"))
                && PossessionManager.getPossessorId(attacker) == null
                && CompatReflection.get(attacker, "getBody") instanceof Mob body ? body : attacker;
        UUID possessorId = PossessionManager.getPossessorId(host);
        ServerPlayer player = possessorId == null ? null : PossessionManager.getActivePossessor(level, possessorId);
        if (player == null || PossessionManager.findPossessedHost(player) != host) {
            return;
        }
        LivingEntity victim = event.getEntity();
        // Здобич у пащі чи кігтях їде на тілі верхи, але лишається здобиччю.
        boolean prey = victim.getVehicle() == host && victim != player
                && (!(victim instanceof Player other) || player.canHarmPlayer(other));
        if (prey || PossessionAbilityManager.canAffect(player, host, victim)) {
            PossessionManager.markProvokedByPossessedHost(host, victim);
        } else {
            event.setCanceled(true);
        }
    }

    /** Власний сморід скунса й землетрус кочуна мод не накладає на них самих; гравець — це те саме тіло. */
    private static void onEffect(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getEffectInstance() == null) {
            return;
        }
        LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(player);
        if (host == null) {
            return;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
        var effect = event.getEffectInstance().getEffect();
        if (type.equals(id("skunk")) && effect == MobEffects.CONFUSION
                || type.equals(id("rocky_roller")) && id("earthquake").equals(BuiltInRegistries.MOB_EFFECT.getKey(effect))) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static void syncFlight(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(player);
        if (host == null) {
            return;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
        if (type.getNamespace().equals(MOD) && FLYERS.contains(type.getPath())) {
            boolean airborne = !player.onGround() && !player.isInWater()
                    && (ALWAYS_FLYING.contains(type.getPath()) || PlayerBodyMovement.isFlying(player));
            if (flag(host, "isFlying") != airborne) {
                CompatReflection.call(host, "setFlying", airborne);
            }
        }
    }

    /** Працює з обох боків: гастер підхоплює гравця і на клієнті, який рухає одержиме тіло. */
    private static void beforeEntityTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!key.getNamespace().equals(MOD)) {
            return;
        }
        boolean client = mob.level().isClientSide();
        String path = key.getPath();
        if (!client) {
            keepAwake(mob, path);
        }
        if (path.equals("crocodile") && !client && possessor(mob) != null) {
            // Від'ємний лічильник означає, що крокодил щойно грівся на сонці: сам він більше не лягає.
            CompatReflection.setField(mob, "baskingTimer", -20);
        } else if (path.equals("guster")) {
            guardGuster(mob, client);
        } else if (path.equals("void_worm") && !client && possessor(mob) != null) {
            // Без наказу гравця хробак не відкриває порталів: вони переносили б тіло разом із ним.
            CompatReflection.setField(mob, "makePortalCooldown", 100);
            CompatReflection.setField(mob, "makeIdlePortalCooldown", 100);
        } else if (path.equals("murmur_head") && !client && possessor(mob) == null) {
            // Вільна голова сама кидається на найближчого гравця, а це завжди той, хто в її тілі.
            if (mob.getTarget() != null && CompatReflection.get(mob, "getBody") instanceof Mob body
                    && possessor(body) != null && !isBusy(body)) {
                mob.setTarget(null);
            }
        } else if (path.equals("murmur_head") && !client) {
            CompatReflection.call(mob, "setPulledIn", false);
            // Голова без тіла зникає після 20-го тіка життя.
            if (mob.tickCount > 20) {
                mob.tickCount = mob.tickCount % 20 + 1;
            }
        }
    }

    private static void afterEntityTick(LivingPostTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!FORWARDED.isEmpty()) {
            forwardMotion(mob);
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (key.getNamespace().equals(MOD)) {
            // Мод міг приспати тіло в цьому ж тіку, і клієнт побачив би його сплячим.
            keepAwake(mob, key.getPath());
        }
        // Андермайнер ховається від найближчого гравця, а це завжди той, хто в його тілі.
        if (key.equals(id("underminer")) && possessor(mob) != null) {
            CompatReflection.call(mob, "setHiding", false);
        }
    }

    /** Моба без цілі мод присипляє й саджає сам, а тілом під гравцем керує лише гравець. */
    private static void keepAwake(Mob mob, String path) {
        boolean sleeper = SLEEPERS.contains(path);
        boolean sitter = SITTERS.contains(path);
        if ((sleeper || sitter) && possessor(mob) != null) {
            if (sleeper) {
                CompatReflection.call(mob, "setSleeping", false);
            }
            if (sitter) {
                CompatReflection.call(mob, "setSitting", false);
            }
        }
    }

    /** Гастер підіймає все поряд, зокрема власного гравця; лишаємо тільки те, що підняла здібність. */
    private static void guardGuster(Mob mob, boolean client) {
        Player player = possessor(mob);
        if (player == null) {
            return;
        }
        Object lifted = CompatReflection.get(mob, "getLiftedEntity");
        if (client ? lifted != null && lifted != player : lifted != null && isBusy(mob)) {
            return;
        }
        // Від'ємний час у моді означає паузу між підйомами.
        CompatReflection.setField(mob, "liftingTime", -20);
        if (!client && lifted != null) {
            CompatReflection.call(mob, "setLiftedEntity", 0);
        }
    }

    /** Працює з обох боків. */
    public static boolean isPossessed(Mob mob) {
        return possessor(mob) != null;
    }

    @Nullable
    private static Player possessor(Mob mob) {
        for (Player player : mob.level().players()) {
            if (mob.getUUID().equals(SoulManager.getPossessedEntityId(player))) {
                return player;
            }
        }
        return null;
    }

    /** Сегменти хробака порожнечі, багатоніжки тощо — окремі LivingEntity, з'єднані ланцюжком getParent(). */
    private static boolean isOwnSegment(LivingEntity host, LivingEntity entity) {
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (type.equals(id("murmur_head"))) {
            return CompatReflection.get(entity, "getBody") == host;
        }
        if (type.equals(id("murmur"))) {
            return CompatReflection.get(entity, "getHead") == host;
        }
        Object current = entity;
        for (int i = 0; i < MAX_SEGMENTS && current instanceof LivingEntity segment && isSegment(segment); i++) {
            current = CompatReflection.get(segment, "getParent");
            if (current == host) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSegment(LivingEntity entity) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id.getNamespace().equals(MOD)
                && (id.getPath().endsWith("_part") || id.getPath().equals("centipede_body")
                || id.getPath().equals("centipede_tail"));
    }
}
