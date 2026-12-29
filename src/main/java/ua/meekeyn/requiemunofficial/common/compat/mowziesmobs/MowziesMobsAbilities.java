package ua.meekeyn.requiemunofficial.common.compat.mowziesmobs;

import net.minecraftforge.eventbus.api.EventPriority;
import ua.meekeyn.requiemunofficial.common.hook.LivingPostTickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import ua.meekeyn.requiemunofficial.common.compat.CompatRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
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

/**
 * Власні здібності мобів Mowzie's Mobs (mowziesmobs). Викликається, лише якщо мод встановлено.
 *
 * <p>Клавіші запускають лише механіки самого мода за його ж умовами, дальністю та перезарядкою. У моді дві системи.
 * Старші моби (LLibrary) програють анімацію, а шкоду завдає ціль ШІ цієї анімації; цілі одержимого тіла не тікають,
 * тож їх крутить {@link GoalDriver}. Новіші (GeckoLib) мають AbilityHandler, який тікає сам. Рух, який мод надає
 * тілу, доводиться передавати гравцеві: тіло лише повторює його позицію.
 */
public final class MowziesMobsAbilities {

    private static final String MOD_ID = "mowziesmobs";
    private static final String MOD_PACKAGE = "com.bobmowzie.mowziesmobs.";
    private static final String GOAL_PACKAGE = "com.bobmowzie.mowziesmobs.server.ai.animation";
    /** Цілі ШІ, що не нападають самі: обернення елокоси за місяцем і захист скульптора від снарядів. */
    private static final Set<String> REFLEX_GOALS = Set.of("ChangeFormGoal", "GuardBehaviorGoal");
    /** Балачки та ознаки настрою, які мод запускає сам; їх можна перервати заради удару. */
    private static final Set<String> AMBIENT = Set.of("roar", "belly", "talk", "alert", "sit", "scream");
    private static final String ANIMATION_HANDLER = "com.ilexiconn.llibrary.server.animation.AnimationHandler";
    private static final String ANIMATED_ENTITY = "com.ilexiconn.llibrary.server.animation.IAnimatedEntity";
    private static final String ABILITY_HANDLER = "com.bobmowzie.mowziesmobs.server.ability.AbilityHandler";

    /** До якого ігрового часу триває розпочата дія; сам спливає, якщо сервер зупинили посеред неї. */
    private static final String BUSY_UNTIL = "RequiemMowzieBusyUntil";
    /** Змінна перезарядка удару умвутан: вона залежить від розміру зграї. */
    private static final String ATTACK_READY = "RequiemMowzieAttackReady";
    /** Найдовша анімація (удар фростмо об землю) — 113 тіків, ланцюжок замахів лицаря — 145. */
    private static final int MAX_ANIMATION_TICKS = 160;
    /** Перезарядку веде власний лічильник мода, тож наша лише не дає клавіші спрацювати двічі. */
    private static final int MOD_COOLDOWN = 20;
    /** Частка швидкості, яку гравець зберігає за тік на звичайній землі. */
    private static final double GROUND_DRAG = 0.546D;

    private static final Map<UUID, GoalDriver> DRIVERS = new HashMap<>();

    private static final IntConsumer NOTHING = tick -> {
    };

    private MowziesMobsAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar.attack("foliaath", 14, 4.0D, MowziesMobsAbilities::foliaathBite)
                .ability("foliaath", 30, 10.5D, MowziesMobsAbilities::foliaathHide);

        registrar.attack("ferrous_wroughtnaut", MOD_COOLDOWN, 5.0D, MowziesMobsAbilities::wroughtnautSwing)
                .ability("ferrous_wroughtnaut", 200, 6.0D,
                        ctx -> animate(ctx, "STOMP_ATTACK_ANIMATION", false, NOTHING));

        registrar.attack("frostmaw", MOD_COOLDOWN, 6.5D, MowziesMobsAbilities::frostmawSwipe)
                .ability("frostmaw", MOD_COOLDOWN, 50.0D, MowziesMobsAbilities::frostmawPower);

        registrar.attack("umvuthi", MOD_COOLDOWN, 32.0D, MowziesMobsAbilities::umvuthiAttack)
                .ability("umvuthi", MOD_COOLDOWN, 30.0D, MowziesMobsAbilities::umvuthiPower);

        registrar.attack("umvuthana", MOD_COOLDOWN, 3.75D, MowziesMobsAbilities::umvuthanaAttack)
                .attack("umvuthana_raptor", MOD_COOLDOWN, 3.75D, MowziesMobsAbilities::umvuthanaAttack)
                .attack("umvuthana_follower_raptor", MOD_COOLDOWN, 3.75D, MowziesMobsAbilities::umvuthanaAttack)
                .attack("umvuthana_crane", MOD_COOLDOWN, 3.75D, MowziesMobsAbilities::umvuthanaAttack)
                .ability("umvuthana_crane", 100, 32.0D, MowziesMobsAbilities::craneSunblock);

        for (String elokosa : List.of("elokosa_howler", "elokosa_follower_howler")) {
            registrar.attack(elokosa, 30, 4.75D, MowziesMobsAbilities::elokosaAttack)
                    .ability(elokosa, 100, 24.0D, MowziesMobsAbilities::elokosaDodgeOrLeap);
        }

        registrar.attack("naga", 20, 3.5D, MowziesMobsAbilities::nagaBite)
                .ability("naga", MOD_COOLDOWN, 29.5D, MowziesMobsAbilities::nagaPower)
                .ability("bluff", 70, 12.0D, MowziesMobsAbilities::bluffSlam);

        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingAttackEvent.class, MowziesMobsAbilities::onIncomingDamage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingPostTickEvent.class, MowziesMobsAbilities::onBodyTick);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerStoppedEvent.class, event -> DRIVERS.clear());
    }

    /** Удари мода б'ють усіх навколо, тож захист PvP, команди та прикликаних помічників перевіряємо тут. */
    private static void onIncomingDamage(LivingAttackEvent event) {
        if (!(event.getSource().getEntity() instanceof Mob host)) {
            return;
        }
        ServerPlayer player = possessor(host);
        if (player == null) {
            return;
        }
        if (PossessionAbilityManager.canAffect(player, host, event.getEntity())) {
            PossessionManager.markProvokedByPossessedHost(host, event.getEntity());
        } else {
            event.setCanceled(true);
        }
    }

    @Nullable
    private static ServerPlayer possessor(Mob host) {
        if (!(host.level() instanceof ServerLevel level) || !host.getClass().getName().startsWith(MOD_PACKAGE)) {
            return null;
        }
        UUID possessorId = PossessionManager.getPossessorId(host);
        ServerPlayer player = possessorId == null ? null : PossessionManager.getActivePossessor(level, possessorId);
        return player != null && PossessionManager.findPossessedHost(player) == host ? player : null;
    }

    // ---------------------------------------------------------------- стан тіла щотіку

    private static void onBodyTick(LivingPostTickEvent event) {
        if (!(event.getEntity() instanceof Mob host) || host.level().isClientSide()
                || !host.getClass().getName().startsWith(MOD_PACKAGE)) {
            return;
        }
        ServerPlayer player = host.isAlive() ? possessor(host) : null;
        if (player == null) {
            GoalDriver driver = DRIVERS.remove(host.getUUID());
            if (driver != null && host.isAlive()) {
                driver.stop();
            }
            return;
        }
        GoalDriver driver = DRIVERS.get(host.getUUID());
        if (driver == null || driver.host != host) {
            DRIVERS.values().removeIf(old -> old.host.isRemoved());
            driver = new GoalDriver(host);
            DRIVERS.put(host.getUUID(), driver);
        }
        driver.tick(player);
        syncBody(player, host);
    }

    /** Прапорці, які мод виставляє зі свого ШІ, а в одержимого тіла їх має задавати гравець. */
    private static void syncBody(ServerPlayer player, Mob host) {
        switch (BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getPath()) {
            // 31 вимикає лічильник, за яким фоліат без цілі сам ховається.
            case "foliaath" -> CompatReflection.setField(host, "lastTimeDecrease", 31);
            case "ferrous_wroughtnaut" -> {
                // Без цілі біля місця відпочинку лицар засинає, тож такого місця в нього немає.
                wake(host);
                forgetRestPosition(host);
            }
            case "frostmaw" -> {
                wake(host);
                CompatReflection.setField(host, "timeWithoutTarget", 0);
            }
            case "naga" -> syncNaga(player, host);
            case "bluff" -> {
                if (!isBusy(host)) {
                    CompatReflection.call(host, "setFlying", PlayerBodyMovement.isFlying(player) && !player.onGround());
                }
            }
            case "elokosa_howler", "elokosa_follower_howler" -> {
                // Гравець не висить на стінах, а мод чіпляв би до них саме тіло.
                if (CompatReflection.get(host, "getClingDirection") != Direction.DOWN) {
                    CompatReflection.call(host, "stopClinging");
                }
            }
            default -> {
            }
        }
    }

    /** Нага ширяє на швидкості, а на місці висить; пірнання та падіння збитої наги рухають гравця. */
    private static void syncNaga(ServerPlayer player, Mob host) {
        boolean gliding = PlayerBodyMovement.isFlying(player)
                && ua.meekeyn.requiemunofficial.common.compat.PlayerMovement.of(player).horizontalDistanceSqr() > 0.01D;
        CompatReflection.call(host, "setAttacking", !gliding);
        Object movement = CompatReflection.field(host, "movement");
        if ("FALLING".equals(String.valueOf(movement)) && !player.onGround()) {
            push(player, host, new Vec3(0.0D, -0.8D, 0.0D));
        } else if (animation(host) == CompatReflection.field(host, "SWOOP_ANIMATION")
                && !Boolean.TRUE.equals(CompatReflection.field(host, "interrupted"))
                && CompatReflection.get(host, "getAnimationTick") instanceof Integer tick && tick >= 1 && tick < 44) {
            push(player, host, host.getDeltaMovement());
        }
    }

    /** Сплячий бос нерухомий для своєї моделі й лікується; під гравцем він має бути розбуджений. */
    private static void wake(LivingEntity host) {
        CompatReflection.call(host, "setActive", true);
        CompatReflection.setField(host, "active", true);
    }

    @SuppressWarnings("unchecked")
    private static void forgetRestPosition(LivingEntity host) {
        if (CompatReflection.field(host, "REST_POSITION") instanceof EntityDataAccessor<?> restPosition) {
            host.getEntityData().set((EntityDataAccessor<Optional<?>>) restPosition, Optional.empty());
        }
    }

    // ---------------------------------------------------------------- фоліат

    /** Як і в моді, кусає лише той, хто вже виринув; прихований спершу виринає. */
    private static boolean foliaathBite(AbilityContext ctx) {
        if (!Boolean.TRUE.equals(CompatReflection.field(ctx.host(), "active"))) {
            CompatReflection.call(ctx.host(), "setActivateTarget", 30);
            return false;
        }
        return ctx.target() != null && animate(ctx, "ATTACK_ANIMATION", true, NOTHING);
    }

    /** Засідка: схований фоліат невразливий; виринувши, мод сам кусає ціль, щойно та опиниться в межах 4 блоків. */
    private static boolean foliaathHide(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host)) {
            return false;
        }
        boolean hidden = !(CompatReflection.get(host, "getActivateTarget") instanceof Integer target) || target == 0;
        CompatReflection.call(host, "setActivateTarget", hidden ? 30 : 0);
        if (hidden && ctx.target() != null) {
            PossessionManager.holdTarget(host, ctx.target(), 45);
            setBusy(host, 45);
            AbilityTasks.whilePossessed(ctx, 45, 1, elapsed -> true, () -> finish(host));
        }
        return true;
    }

    // ---------------------------------------------------------------- лицар

    /** Вибір мода: що довше без вертикального удару, то певніше він буде наступним; після нього спина вразлива. */
    private static boolean wroughtnautSwing(AbilityContext ctx) {
        if (!(ctx.host() instanceof Mob host)) {
            return false;
        }
        Goal choice = null;
        for (WrappedGoal wrapped : host.goalSelector.getAvailableGoals()) {
            if ("WroughtnautAttackAI".equals(wrapped.getGoal().getClass().getSimpleName())) {
                choice = wrapped.getGoal();
            }
        }
        int swings = choice == null ? 0 : counter(choice, "attacksSinceVertical");
        boolean vertical = swings > 3.0F + 2.0F * (1.0F - healthRatio(host)) || host.getRandom().nextFloat() < 0.18F;
        if (!animate(ctx, vertical ? "VERTICAL_ATTACK_ANIMATION" : "ATTACK_ANIMATION", true, NOTHING)) {
            return false;
        }
        if (choice != null) {
            CompatReflection.setField(choice, "attacksSinceVertical", vertical ? 0 : swings + 1);
        }
        return true;
    }

    // ---------------------------------------------------------------- фростмо

    private static boolean frostmawSwipe(AbilityContext ctx) {
        stopRoar(ctx.host());
        return animate(ctx, ctx.host().getRandom().nextInt(4) == 0 ? "SWIPE_TWICE_ANIMATION" : "SWIPE_ANIMATION",
                true, NOTHING);
    }

    /**
     * Морозний подих до 13,5 блока й крижана куля від 14,5 потребують кристала та опори; удар об землю мод дозволяє
     * лише пораненому. Кожна атака має власну перезарядку мода.
     */
    private static boolean frostmawPower(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        stopRoar(host);
        if (ctx.player().isShiftKeyDown()) {
            return !CompatRules.blocks(healthRatio(host) >= 0.6F) && animateOnCooldown(ctx, "SLAM_ANIMATION", false, "slamCooldown", 500);
        }
        if (CompatRules.blocks(!Boolean.TRUE.equals(CompatReflection.get(host, "getHasCrystal"))
                || !host.onGround() && !host.isInWater())) {
            return false;
        }
        return ctx.target() != null && host.distanceTo(ctx.target()) >= 14.5F
                ? animateOnCooldown(ctx, "ICE_BALL_ANIMATION", true, "iceBallCooldown", 200)
                // Без утриманої цілі подих іде за поглядом гравця.
                : animateOnCooldown(ctx, "ICE_BREATH_ANIMATION", false, "iceBreathCooldown", 260);
    }

    /** Рев фростмо — лише звук настрою; у моді він однаково не заважає обрати наступний удар. */
    private static void stopRoar(LivingEntity host) {
        if (animation(host) == CompatReflection.field(host, "ROAR_ANIMATION")) {
            sendAnimation(host, noAnimation());
        }
    }

    // ---------------------------------------------------------------- Умвуті

    private static boolean umvuthiAttack(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        double distance = host.distanceTo(target);
        Vec3 motion = target.getDeltaMovement();
        boolean approaching = motion.lengthSqr() > 0.015D
                && motion.dot(host.position().subtract(target.position())) > 0.0D;
        // Утримана ціль змусила б мод одразу почати наступну атаку, а спалаху вона й не потрібна.
        if (distance < 4.0D || distance <= 6.0D && approaching) {
            return useAbility(ctx, "SOLAR_FLARE_ABILITY", false, 40, NOTHING);
        }
        // Сонячний удар падає з неба: під дахом він одразу зникає.
        if (counter(host, "timeUntilSunstrike") > 0
                || CompatRules.blocks(!target.level().canSeeSkyFromBelowWater(target.blockPosition()))
                || !useAbility(ctx, "SUNSTRIKE_ABILITY", true, 40, NOTHING)) {
            return false;
        }
        // Ціль удару здібність запам'ятала на старті.
        releaseTarget(host);
        if (CompatReflection.get(host, "getTimeUntilSunstrike") instanceof Integer cooldown) {
            CompatReflection.setField(host, "timeUntilSunstrike", cooldown);
        }
        return true;
    }

    /** Промінь і наднова з'являються в пораненого (60% здоров'я); інакше Умвуті кличе прислужників. */
    private static boolean umvuthiPower(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        boolean sunblock = BuiltInRegistries.MOB_EFFECT.getOptional(id("sunblock")).map(host::hasEffect).orElse(false);
        if (CompatRules.free() || healthRatio(host) <= 0.6F) {
            if (ctx.player().isShiftKeyDown()) {
                return !sunblock && !CompatRules.blocks(AbilityEffects.inRadius(ctx, host.position(), 10.5D).isEmpty())
                        && useOnCooldown(ctx, "SUPERNOVA_ABILITY", 110, "timeUntilSupernova", 230, tick -> {
                            if (tick < 30) {
                                // Чорна діра втягує всіх поруч, тож тягнула б угору й гравця в самому Умвуті.
                                push(ctx.player(), host, new Vec3(0.0D, -0.2D, 0.0D));
                            }
                        });
            }
            if (counter(host, "timeUntilLaser") <= 0) {
                return useOnCooldown(ctx, "SOLAR_BEAM_ABILITY", 110, "timeUntilLaser", 230, NOTHING);
            }
        }
        int servants = host.level().getEntitiesOfClass(Mob.class, host.getBoundingBox().inflate(50.0D), mob -> {
            ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
            return MOD_ID.equals(type.getNamespace()) && type.getPath().startsWith("umvuthana");
        }).size();
        boolean cornered = ctx.target() != null && host.distanceTo(ctx.target()) <= 5.5F && !sunblock;
        return !CompatRules.blocks(servants >= 4 || cornered)
                && useOnCooldown(ctx, "SPAWN_ABILITY", 60, "timeUntilUmvuthana", 200, NOTHING);
    }

    // ---------------------------------------------------------------- умвутани

    /** Перезарядка мода: 80 тіків, у зграї яструба — 40 і ще 8 за кожного. Блок і контрудар мод робить сам. */
    private static boolean umvuthanaAttack(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        long now = host.level().getGameTime();
        if (ctx.target() == null || host.getPersistentData().getLong(ATTACK_READY) > now
                || !useAbility(ctx, "ATTACK_ABILITY", true, 30, tick -> lunge(ctx, tick, 5, 5, 0.5D))) {
            return false;
        }
        int cooldown = CompatReflection.get(host, "getAttackCooldown") instanceof Integer value ? value : 80;
        host.getPersistentData().putLong(ATTACK_READY, now + cooldown);
        return true;
    }

    /** Мод дозволяє журавлю захищати лише Умвуті. */
    private static boolean craneSunblock(AbilityContext ctx) {
        return ctx.target() != null && !CompatRules.blocks(!Boolean.TRUE.equals(CompatReflection.get(ctx.host(), "canHeal", ctx.target())))
                && useAbility(ctx, "HEAL_ABILITY", true, 100, NOTHING);
    }

    // ---------------------------------------------------------------- елокоси

    /** Нічна подоба б'є одним ударом або серією (чверть серій — із ревом); денна в моді не б'ється, а тікає. */
    private static boolean elokosaAttack(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || CompatRules.blocks(!isNightForm(host))) {
            return false;
        }
        CompatReflection.call(host, "setStalking", false);
        if (host.getRandom().nextFloat() > 0.5F) {
            Object scythe = CompatReflection.field(host, "SCYTHE_ATTACK_ABILITY");
            return useAbility(ctx, host.getRandom().nextFloat() < 0.25F
                    ? "ATTACK_COMBO_ROAR_ABILITY" : "ATTACK_COMBO_ABILITY", true, 70, tick -> {
                        if (activeType(host) == scythe) {
                            lunge(ctx, tick, 6, 9, 0.3D);
                        }
                    });
        }
        Vec3 offset = ctx.target().position().subtract(host.position());
        double strength = Mth.clampedMap(offset.horizontalDistanceSqr(), 4.0D, 12.0D, 0.01D, 1.0D);
        return useAbility(ctx, "ATTACK_ABILITY", true, 40, tick -> {
            lunge(ctx, tick, 3, 3, 0.65D * strength);
            lunge(ctx, tick, 9, 11, 0.15D * strength);
        });
    }

    /** Упритул — сальто назад, здалеку — стрибок до цілі; обидва в моді лише для нічної подоби. */
    private static boolean elokosaDodgeOrLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || CompatRules.blocks(!isNightForm(host) || !host.onGround() && !host.isInWater())) {
            return false;
        }
        CompatReflection.call(host, "setStalking", false);
        return host.distanceTo(ctx.target()) <= 4.5F ? elokosaBackflip(ctx) : elokosaLeap(ctx);
    }

    private static boolean elokosaBackflip(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Object cooldown = CompatReflection.field(host, "dodgeCooldown");
        if (cooldown == null || !Boolean.TRUE.equals(CompatReflection.get(cooldown, "isFinished"))) {
            return false;
        }
        boolean[] jumped = new boolean[1];
        boolean started = useAbility(ctx, "BACKFLIP_ABILITY", true, 60, tick -> {
            if (tick < 4) {
                leaveGround(ctx);
            }
            if (tick >= 1 && !jumped[0]) {
                jumped[0] = true;
                push(ctx.player(), host, flatLook(ctx).scale(-2.0D).add(0.0D, 0.75D, 0.0D));
            }
        });
        if (started) {
            CompatReflection.call(cooldown, "startCooldown");
        }
        return started;
    }

    /** Дугу рахує сам мод; якщо її немає (задалеко чи заважає стіна), стрибка не буде. Приземлившись, він б'є сам. */
    private static boolean elokosaLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        Vec3 toTarget = target.position().subtract(host.position()).multiply(1.0D, 0.0D, 1.0D).normalize();
        Vec3 landing = target.position().subtract(toTarget.scale(2.0D));
        if (isBusy(host)
                || !(CompatReflection.get(host, "calculateOptimalJumpVector", host, landing) instanceof Vec3 jump)) {
            return false;
        }
        CompatReflection.setField(host, "jumpGoalPos", landing);
        CompatReflection.setField(host, "jumpVel", jump);
        Object leap = CompatReflection.field(host, "LEAP_TO_TARGET_ABILITY");
        double gravity = host.getAttributeValue(net.minecraftforge.common.ForgeMod.ENTITY_GRAVITY.get());
        boolean[] landed = new boolean[1];
        return useAbility(ctx, "LEAP_TO_TARGET_ABILITY", true, 100, tick -> {
            // Перші 2 тіки мод присідає, а далі летить без опору повітря.
            int air = tick - 2;
            if (air < 0 || landed[0]) {
                return;
            }
            if (air < 4) {
                leaveGround(ctx);
            }
            if (activeType(host) != leap || air >= 4 && ctx.player().onGround()) {
                landed[0] = true;
                push(ctx.player(), host, Vec3.ZERO);
            } else {
                push(ctx.player(), host, jump.scale(1.05D).add(0.0D, -gravity * air, 0.0D));
            }
        });
    }

    /** Клієнт відірветься від землі із затримкою, а мод приземлив би стрибок одразу. */
    private static void leaveGround(AbilityContext ctx) {
        ctx.player().setOnGround(false);
        ctx.host().setOnGround(false);
    }

    private static boolean isNightForm(LivingEntity host) {
        return Boolean.TRUE.equals(CompatReflection.get(host, "getNightForm"));
    }

    // ---------------------------------------------------------------- нага й утес

    /** Звичайний удар, але без утриманої цілі: побачивши її, нага сама почала б плювати й пірнати. */
    private static boolean nagaBite(AbilityContext ctx) {
        return ctx.target() != null && !isGrounded(ctx.host()) && ctx.host() instanceof Mob host
                && host.doHurtTarget(ctx.target());
    }

    /**
     * Плювок отрутою або (навпочіпки) пірнання; обидва лише по цілі, що нижче. Поранена під час замаху нага падає,
     * лежить три секунди й підводиться — це теж робить мод.
     */
    private static boolean nagaPower(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || isBusy(host) || isGrounded(host)) {
            return false;
        }
        double height = host.getY() - target.getY();
        CompatReflection.setField(host, "interrupted", false);
        if (ctx.player().isShiftKeyDown()) {
            return height > 0.0D && animateOnCooldown(ctx, "SWOOP_ANIMATION", true, "swoopCooldown", 90);
        }
        // Час польоту кулі мод рахує як падіння від пащі до цілі, а паща до двох блоків нижче за саму нагу.
        return height > 1.75D && animateOnCooldown(ctx, "SPIT_ANIMATION", true, "spitCooldown", 120);
    }

    private static boolean isGrounded(LivingEntity host) {
        return String.valueOf(CompatReflection.field(host, "movement")).startsWith("FALL");
    }

    /** Утес завмирає на 11 тіків, а потім дедалі швидше падає; тріщину пускає, торкнувшись землі. */
    private static boolean bluffSlam(AbilityContext ctx) {
        return useAbility(ctx, "ATTACK_ABILITY", true, 100, tick -> {
            if (tick < 11) {
                push(ctx.player(), ctx.host(), Vec3.ZERO);
            } else if (!ctx.player().onGround()) {
                push(ctx.player(), ctx.host(), new Vec3(0.0D, Math.max(-7.0D, -2.0D * (tick - 10)), 0.0D));
            }
        });
    }

    // ---------------------------------------------------------------- дві системи мода

    /**
     * Анімація LLibrary; шкоду завдає її ціль ШІ, яку крутить {@link GoalDriver}. Як і в моді, починається, лише
     * коли тіло не зайняте іншою.
     *
     * @param chase тримати ціль натискання: більшість ударів мода читає getTarget()
     * @param step  отримує поточний тік анімації
     */
    private static boolean animate(AbilityContext ctx, String name, boolean chase, IntConsumer step) {
        LivingEntity host = ctx.host();
        Object animation = CompatReflection.field(host, name);
        Object none = noAnimation();
        if (animation == null || none == null || isBusy(host) || animation(host) != none) {
            return false;
        }
        if (chase && ctx.target() != null) {
            PossessionManager.holdTarget(host, ctx.target(), MAX_ANIMATION_TICKS);
        }
        sendAnimation(host, animation);
        setBusy(host, MAX_ANIMATION_TICKS);
        AbilityTasks.whilePossessed(ctx, MAX_ANIMATION_TICKS, 1, elapsed -> {
            if (animation(host) == none) {
                return false;
            }
            if (CompatReflection.get(host, "getAnimationTick") instanceof Integer tick) {
                step.accept(tick);
            }
            return true;
        }, () -> {
            // Анімація без своєї цілі ШІ інакше не скінчилася б ніколи.
            if (animation(host) == animation) {
                sendAnimation(host, none);
            }
            finish(host);
        });
        return true;
    }

    /** Атака з перезарядкою в полі самого мода: він її й зменшує. */
    private static boolean animateOnCooldown(AbilityContext ctx, String name, boolean chase, String field, int ticks) {
        if (counter(ctx.host(), field) > 0 || !animate(ctx, name, chase, NOTHING)) {
            return false;
        }
        CompatReflection.setField(ctx.host(), field, ticks);
        return true;
    }

    @Nullable
    private static Object animation(LivingEntity host) {
        return CompatReflection.get(host, "getAnimation");
    }

    @Nullable
    private static Object noAnimation() {
        return CompatReflection.staticField(ANIMATED_ENTITY, "NO_ANIMATION");
    }

    private static void sendAnimation(LivingEntity host, Object animation) {
        Object handler = CompatReflection.staticField(ANIMATION_HANDLER, "INSTANCE");
        if (handler != null) {
            CompatReflection.call(handler, "sendAnimationMessage", host, animation);
        }
    }

    /**
     * Здібність GeckoLib-моба з AbilityHandler мода.
     *
     * @param step отримує тік активної здібності
     */
    private static boolean useAbility(AbilityContext ctx, String name, boolean chase, int maxTicks, IntConsumer step) {
        LivingEntity host = ctx.host();
        Object type = isBusy(host) ? null : CompatReflection.field(host, name);
        if (type == null || !stopAmbient(host)) {
            return false;
        }
        if (chase && ctx.target() != null) {
            PossessionManager.holdTarget(host, ctx.target(), maxTicks);
        }
        CompatReflection.call(host, "sendAbilityMessage", type);
        if (activeType(host) != type) {
            // Заморожене тіло або власна перезарядка здібності.
            finish(host);
            return false;
        }
        setBusy(host, maxTicks);
        AbilityTasks.whilePossessed(ctx, maxTicks, 1, elapsed -> {
            Object active = CompatReflection.get(host, "getActiveAbility");
            if (active == null) {
                return false;
            }
            if (CompatReflection.get(active, "getTicksInUse") instanceof Integer tick) {
                step.accept(tick);
            }
            return true;
        }, () -> {
            finish(host);
            // Лікування журавля без цілі завершує себе саме, з власною анімацією.
            if (activeType(host) == type
                    && !("HEAL_ABILITY".equals(name) && AbilityEffects.stillPossessed(ctx))) {
                interrupt(host, type);
            }
        });
        return true;
    }

    private static boolean useOnCooldown(AbilityContext ctx, String name, int maxTicks, String field, int ticks,
                                         IntConsumer step) {
        if (counter(ctx.host(), field) > 0 || !useAbility(ctx, name, false, maxTicks, step)) {
            return false;
        }
        CompatReflection.setField(ctx.host(), field, ticks);
        return true;
    }

    @Nullable
    private static Object activeType(LivingEntity host) {
        return CompatReflection.get(host, "getActiveAbilityType");
    }

    /** true, якщо тіло вільне: удар, біль, блок чи обернення мод теж не дав би перервати. */
    private static boolean stopAmbient(LivingEntity host) {
        Object type = activeType(host);
        if (type == null) {
            return true;
        }
        String name = String.valueOf(CompatReflection.get(type, "getName"));
        return !name.contains("attack") && AMBIENT.contains(name.substring(name.lastIndexOf('_') + 1))
                && interrupt(host, type);
    }

    private static boolean interrupt(LivingEntity host, Object type) {
        Object handler = CompatReflection.staticField(ABILITY_HANDLER, "INSTANCE");
        return handler != null && CompatReflection.call(handler, "sendInterruptAbilityMessage", host, type);
    }

    private static void finish(LivingEntity host) {
        setBusy(host, 0);
        releaseTarget(host);
    }

    private static void releaseTarget(LivingEntity host) {
        if (host instanceof Mob mob && mob.getTarget() != null) {
            PossessionManager.holdTarget(host, mob.getTarget(), 0);
            mob.setTarget(null);
        }
    }

    private static boolean isBusy(LivingEntity host) {
        return host.getPersistentData().getLong(BUSY_UNTIL) > host.level().getGameTime();
    }

    private static void setBusy(LivingEntity host, int ticks) {
        if (ticks > 0) {
            host.getPersistentData().putLong(BUSY_UNTIL, host.level().getGameTime() + ticks);
        } else {
            host.getPersistentData().remove(BUSY_UNTIL);
        }
    }

    /**
     * Крутить цілі ШІ анімацій мода замість goalSelector, який в одержимого тіла стоїть: інакше ані удари, ані біль,
     * падіння чи приземлення не завершувалися б.
     */
    private static final class GoalDriver {
        private final Mob host;
        private final List<Goal> goals = new ArrayList<>();
        @Nullable
        private Goal active;

        private GoalDriver(Mob host) {
            this.host = host;
            for (WrappedGoal wrapped : host.goalSelector.getAvailableGoals()) {
                if (isDriven(wrapped.getGoal())) {
                    goals.add(wrapped.getGoal());
                }
            }
        }

        private static boolean isDriven(Goal goal) {
            for (Class<?> type = goal.getClass(); type != null; type = type.getSuperclass()) {
                if (GOAL_PACKAGE.equals(type.getPackageName()) || REFLEX_GOALS.contains(type.getSimpleName())) {
                    return true;
                }
            }
            return false;
        }

        private void tick(ServerPlayer player) {
            if (active != null && !active.canContinueToUse()) {
                stop();
            }
            if (active == null) {
                for (Goal goal : goals) {
                    if (goal.canUse()) {
                        active = goal;
                        goal.start();
                        break;
                    }
                }
            }
            if (active == null) {
                return;
            }
            // Тупіт лицаря підкидає всіх, хто стоїть на землі, зокрема й гравця в самому лицарі.
            boolean grounded = player.onGround();
            player.setOnGround(false);
            try {
                active.tick();
            } finally {
                player.setOnGround(grounded);
            }
        }

        private void stop() {
            if (active != null) {
                active.stop();
                active = null;
            }
        }
    }

    // ---------------------------------------------------------------- спільне

    private static float healthRatio(LivingEntity host) {
        return host.getHealth() / host.getMaxHealth();
    }

    private static int counter(Object owner, String field) {
        return CompatReflection.field(owner, field) instanceof Integer value ? value : 0;
    }

    private static Vec3 flatLook(AbilityContext ctx) {
        return Vec3.directionFromRotation(0.0F, ctx.player().getYRot());
    }

    /** Мод щотіку з from до to додає тілу швидкість уперед, а тертя її гасить; гравець отримує ту саму суму. */
    private static void lunge(AbilityContext ctx, int tick, int from, int to, double power) {
        if (tick >= from && tick <= to) {
            double sum = (1.0D - Math.pow(GROUND_DRAG, tick - from + 1)) / (1.0D - GROUND_DRAG);
            Vec3 fall = new Vec3(0.0D, Math.min(0.0D, ua.meekeyn.requiemunofficial.common.compat.PlayerMovement.of(ctx.player()).y), 0.0D);
            push(ctx.player(), ctx.host(), flatLook(ctx).scale(power * sum).add(fall));
        }
    }

    /** Одержимим тілом рухає гравець, тож швидкість задаємо йому. */
    private static void push(ServerPlayer player, LivingEntity host, Vec3 motion) {
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        player.fallDistance = 0.0F;
        host.fallDistance = 0.0F;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
