package ua.meekeyn.requiemunofficial.common.compat.hmag;

import net.minecraftforge.eventbus.api.Event;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.event.PossessionStartedEvent;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionSummons;

/**
 * Власні здібності мобів Hostile Mobs and Girls (hmag). Викликається, лише якщо мод встановлено.
 *
 * <p>Нічого не імітуємо: клавіша запускає AI-ціль або метод самого мода з його умовами, тривалістю і шкодою.
 * Одержиме тіло має NoAi, тож його цілі самі не працюють і їх тікаємо ми. Моби, в яких мод не має нічого,
 * крім удару з ефектом у doHurtTarget, здібності не мають. Назви членів звірено з портом на 1.21.1.
 */
public final class HmagAbilities {

    private static final String MOD = "hmag";
    private static final String CONFIG = "com.github.mechalopa.hmag.ModConfigs$cachedServer";
    /** canUse цілей мода кидає кубик щотіку; натискання клавіші замінює очікування вдалого кидка. */
    private static final int ROLLS = 100;
    private static final int LICH_MAX_VEXES = 3;

    /** Тіла, чия здібність ще триває: друга ціль поверх першої зіпсувала б фазу атаки. */
    private static final Set<UUID> BUSY = new HashSet<>();
    /** Чий код мода виконується просто зараз; лише серверний потік. */
    @Nullable
    private static AbilityContext running;
    /** Гравець, чиє власне отруйне насіння лопнуло в цьому тіку. */
    @Nullable
    private static UUID seedOwner;
    private static long seedTick;

    private HmagAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        // ChargeAttackGoal; після удару мод чекає 20 тіків.
        registrar.ability("ghost", 20, 32.0D, HmagAbilities::charge)
                .ability("wither_ghost", 20, 32.0D, HmagAbilities::charge)
                .ability("banshee", 20, 24.0D, HmagAbilities::charge)
                .ability("hornet", 20, 24.0D, HmagAbilities::charge);

        // Стрибок до цілі: кулдаун — середнє очікування з canUse, дальність перевіряє сама ціль.
        registrar.ability("kasha", 5, 5.0D, ctx -> leap(ctx, "LeapAtTargetGoal"))
                .ability("slime_girl", 6, 7.0D, ctx -> leap(ctx, "LeapGoal"))
                .ability("snow_canine", 8, 6.0D, ctx -> leap(ctx, "LeapAtTargetGoal2"))
                .ability("jiangshi", 12, 9.0D, ctx -> leap(ctx, "LeapGoal"))
                .ability("harpy", 24, 8.0D, ctx -> leap(ctx, "LeapAtTargetGoal2"));

        // performRangedAttack з кулдауном (найдовшим) і радіусом відповідної цілі.
        registrar.ability("alraune", 60, 9.0D, ctx -> ranged(ctx, 9.0F))
                .ability("jack_frost", 40, 15.0D, ctx -> ranged(ctx, 15.0F))
                .ability("melty_monster", 40, 8.0D, ctx -> ranged(ctx, 8.0F))
                .ability("nightwalker", 60, 6.0D, ctx -> ranged(ctx, 6.0F))
                .ability("swamper", 60, 8.0D, ctx -> ranged(ctx, 8.0F))
                .ability("drowned_girl", 40, 10.0D,
                        ctx -> ctx.host().getMainHandItem().is(Items.TRIDENT) && ranged(ctx, 10.0F))
                .ability("fortress_keeper", 60, 9.0D, HmagAbilities::magmaShot);

        registrar.attack("lich", 40, 15.0D, ctx -> ranged(ctx, 15.0F, 0.5F))
                .ability("lich", 40, 7.5D, HmagAbilities::lichSpell);
        registrar.attack("monolith", 90, 32.0D, HmagAbilities::monolithBeam)
                .ability("monolith", 30, 16.0D, HmagAbilities::monolithRoar);
        registrar.attack("dyssomnia", 80, 24.0D, HmagAbilities::dyssomniaShot)
                .ability("dyssomnia", 50, 16.0D, HmagAbilities::dyssomniaSummon);
        registrar.ability("ghastly_seeker", 70, 24.0D, HmagAbilities::seekerFireball)
                .ability("ender_executor", 55, 24.0D, HmagAbilities::executorBeam)
                .ability("spider_nest", 150, 10.0D, HmagAbilities::nestSummon)
                .ability("ogre", 12, 4.5D, HmagAbilities::ogreSmash);

        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PossessionStartedEvent.class, event -> stopOwnGoals(event.getHost()));
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerStoppedEvent.class, event -> BUSY.clear());
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingAttackEvent.class, HmagAbilities::onDamage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingKnockBackEvent.class, event -> {
            if (isSpared(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, MobEffectEvent.Applicable.class, HmagAbilities::onEffect);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ProjectileImpactEvent.class, HmagAbilities::onSeedImpact);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, EntityJoinLevelEvent.class, HmagAbilities::onJoin);
    }

    // ---------------------------------------------------------------- цілі мода

    /** ChargeAttackGoal: розганяється до цілі власним MoveControl і б'є її, щойно дістане. */
    private static boolean charge(AbilityContext ctx) {
        Goal goal = goal(ctx, "ChargeAttackGoal");
        if (goal == null || !(ctx.host() instanceof Mob mob)) {
            return false;
        }
        settle(mob);
        Vec3[] velocity = {ua.meekeyn.requiemunofficial.common.compat.PlayerMovement.of(ctx.player())};
        return drive(ctx, goal, 200, () -> {
        }, () -> {
            goal.tick();
            // Опір повітря — як у LivingEntity.travel: мод розраховує прискорення саме на нього.
            mob.setDeltaMovement(velocity[0].multiply(0.91D, 0.98D, 0.91D));
            mob.getMoveControl().tick();
            velocity[0] = mob.getDeltaMovement();
            push(ctx.player(), velocity[0]);
            return true;
        }, () -> settle(mob));
    }

    /** Стрибкові цілі лише кидають тіло до жертви, тож удар лишається за гравцем. */
    private static boolean leap(AbilityContext ctx, String name) {
        Goal goal = goal(ctx, name);
        if (goal == null) {
            return false;
        }
        int[] airborne = {0};
        return drive(ctx, goal, 40, () -> push(ctx.player(), ctx.host().getDeltaMovement()), () -> {
            goal.tick();
            // Гравець відривається від землі лише за кілька тіків після пакета зі швидкістю.
            return ++airborne[0] < 5 || goal.canContinueToUse();
        }, () -> {
        });
    }

    /** BeamAttackGoal: 20 тіків заряду, 60 тіків променя, шкода наприкінці, якщо ціль не сховалася. */
    private static boolean monolithBeam(AbilityContext ctx) {
        Goal goal = goal(ctx, "BeamAttackGoal");
        if (goal == null || !(ctx.host() instanceof Mob mob)) {
            return false;
        }
        // Дальність (зокрема надто близьку ціль) перевіряє canContinueToUse, а не canUse.
        PossessionManager.holdTarget(mob, ctx.target(), 2);
        if (!goal.canContinueToUse()) {
            release(ctx);
            return false;
        }
        return drive(ctx, goal, 90);
    }

    private static boolean monolithRoar(AbilityContext ctx) {
        Goal goal = goal(ctx, "RoarAttackGoal");
        return goal != null && drive(ctx, goal, 30);
    }

    /** ShotAttackGoal: перші 50 тіків його таймера — пауза між пострілами, її замінює кулдаун клавіші. */
    private static boolean dyssomniaShot(AbilityContext ctx) {
        Goal goal = goal(ctx, "ShotAttackGoal");
        if (goal == null) {
            return false;
        }
        LivingEntity host = ctx.host();
        return drive(ctx, goal, 60, () -> CompatReflection.setField(goal, "attackTimer", 0), () -> {
            // Мод тримає нахил цього тіла з протилежним знаком і від нього відлічує місце вильоту кулі.
            float pitch = host.getXRot();
            host.setXRot(-pitch);
            try {
                goal.tick();
            } finally {
                host.setXRot(pitch);
            }
            return true;
        }, () -> {
        });
    }

    /** FireballAttackGoal: 20 тіків підготовки; від'ємний таймер — уже пауза після пострілу. */
    private static boolean seekerFireball(AbilityContext ctx) {
        Goal goal = goal(ctx, "FireballAttackGoal");
        return goal != null && drive(ctx, goal, 45, () -> {
        }, () -> {
            goal.tick();
            return CompatReflection.field(goal, "attackTimer") instanceof Integer timer && timer >= 0;
        }, () -> {
        });
    }

    private static boolean drive(AbilityContext ctx, Goal goal, int maxTicks) {
        return drive(ctx, goal, maxTicks, () -> {
        }, () -> {
            goal.tick();
            return true;
        }, () -> {
        });
    }

    /** Проводить ціль мода через canUse, start, tick і stop, як це робив би GoalSelector. */
    private static boolean drive(AbilityContext ctx, Goal goal, int maxTicks, Runnable started, BooleanSupplier tick,
                                 Runnable ended) {
        LivingEntity host = ctx.host();
        PossessionManager.holdTarget(host, ctx.target(), maxTicks + 5);
        boolean ready = false;
        for (int i = 0; i < ROLLS && !ready; i++) {
            ready = goal.canUse();
        }
        if (!ready) {
            release(ctx);
            return false;
        }
        inside(ctx, () -> {
            goal.start();
            started.run();
            return true;
        });
        PossessionManager.markProvokedByPossessedHost(host, ctx.target());
        BUSY.add(host.getUUID());
        boolean leaping = goal.getFlags().contains(Goal.Flag.JUMP);
        AbilityTasks.whilePossessed(ctx, maxTicks, 1,
                elapsed -> (leaping || elapsed == 0 || goal.canContinueToUse()) && inside(ctx, tick),
                () -> {
                    goal.stop();
                    ended.run();
                    finish(ctx);
                });
        return true;
    }

    @Nullable
    private static Goal goal(AbilityContext ctx, String name) {
        if (!(ctx.host() instanceof Mob mob) || ctx.target() == null || mob.isPassenger() || BUSY.contains(mob.getUUID())) {
            return null;
        }
        // Вимкнені в налаштуваннях мода цілі просто не зареєстровані.
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal().getClass().getSimpleName().equals(name)) {
                return wrapped.getGoal();
            }
        }
        return null;
    }

    /** Ціль, перервана вселенням, лишила б тіло у фазі атаки: з NoAi її вже ніхто не зупинить. */
    private static void stopOwnGoals(LivingEntity host) {
        if (host instanceof Mob mob && isHmag(mob)) {
            BUSY.remove(mob.getUUID());
            mob.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning).toList()
                    .forEach(WrappedGoal::stop);
        }
    }

    // ---------------------------------------------------------------- методи мода

    private static boolean ranged(AbilityContext ctx, float radius) {
        return ranged(ctx, radius, 0.1F);
    }

    /** Другий аргумент performRangedAttack — частка радіуса атаки, як у RangedAttackGoal. */
    private static boolean ranged(AbilityContext ctx, float radius, float minFactor) {
        LivingEntity target = ctx.target();
        if (target == null || !(ctx.host() instanceof RangedAttackMob shooter)) {
            return false;
        }
        float factor = Mth.clamp(ctx.host().distanceTo(target) / radius, minFactor, 1.0F);
        inside(ctx, () -> {
            shooter.performRangedAttack(target, factor);
            return true;
        });
        PossessionManager.markProvokedByPossessedHost(ctx.host(), target);
        return true;
    }

    /** Ліч кличе набридників лише зблизька і тим рідше, чим більше їх поруч; невдалий кидок — звичайна куля. */
    private static boolean lichSpell(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        return enabled("LICH_SUMMON_VEX") && ctx.target() != null && host.distanceTo(ctx.target()) < 7.5F
                && countNear(ctx, EntityType.VEX, 16.0D) < LICH_MAX_VEXES && ranged(ctx, 15.0F);
    }

    /** За 20 тіків до пострілу мод піднімає вежі руку-гармату. */
    private static boolean magmaShot(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        return windUp(ctx, 20, 9.0F, elapsed -> CompatReflection.call(host, "setRangedAttacking", true),
                () -> ranged(ctx, 9.0F), () -> CompatReflection.call(host, "setRangedAttacking", false));
    }

    /** Промінь веде aiStep, який NoAi вимикає; лік, прапорці та удар — ті самі. Випадкову телепортацію пропускаємо. */
    private static boolean executorBeam(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || !enabled("ENDER_EXECUTOR_BEAM_ATTACK")
                || host.level().getDifficulty().getId() <= Difficulty.EASY.getId()
                || host.distanceToSqr(target) <= 1.0D) {
            return false;
        }
        int pause = 10 + host.getRandom().nextInt(6);
        int beam = CompatReflection.get(host, "getAttackDuration") instanceof Integer value ? value : 40;
        return windUp(ctx, pause + beam, 24.0F, elapsed -> {
            CompatReflection.call(host, "setAttackingTime", elapsed - pause);
            if (elapsed == pause) {
                CompatReflection.call(host, "setActiveAttackTarget", target.getId());
            }
        }, () -> CompatReflection.call(host, "attackEntityWithBeamAttack", target, 6.0F), () -> {
            CompatReflection.call(host, "setAttackingTime", -20);
            CompatReflection.call(host, "setActiveAttackTarget", 0);
        });
    }

    /**
     * SummonGoal вимагає, щоб ціллю був саме гравець, тому викликаємо його дію напряму; решта умов ті самі:
     * поруч немає фантомів і тіло не ховається від сонця.
     */
    private static boolean dyssomniaSummon(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level) || !enabled("DYSSOMNIA_SUMMON_PHANTOM")
                || hidesFromSun(host, level) || countNear(ctx, EntityType.PHANTOM, 32.0D) > 0) {
            return false;
        }
        String phases = host.getClass().getName() + "$AttackPhase";
        Object summon = CompatReflection.staticField(phases, "SUMMON");
        Object wait = CompatReflection.staticField(phases, "WAIT");
        if (summon == null || wait == null) {
            return false;
        }
        int count = 1 + host.getRandom().nextInt(level.getDifficulty() == Difficulty.HARD ? 3 : 2);
        return windUp(ctx, 20, 32.0F, elapsed -> {
            CompatReflection.call(host, "setAttackPhase", summon);
            CompatReflection.call(host, "setAttackingTime", elapsed);
        }, () -> CompatReflection.call(host, "summonPhantom", level, host, ctx.target(), host.getRandom(), count), () -> {
            CompatReflection.call(host, "setAttackingTime", -1);
            CompatReflection.call(host, "setAttackPhase", wait);
        });
    }

    /** Прапорець утечі від сонця мод оновлює в aiStep, який NoAi вимикає, тож підтримуємо його тут. */
    private static boolean hidesFromSun(LivingEntity host, ServerLevel level) {
        boolean hides = Boolean.TRUE.equals(CompatReflection.get(host, "isRetreating"));
        if (level.isDay() && level.canSeeSky(BlockPos.containing(host.getEyePosition()))) {
            hides = true;
        } else if (level.isNight()) {
            hides = false;
        }
        CompatReflection.call(host, "setRetreating", hides);
        return hides;
    }

    /** MeleeAttackAndSummonGoal: останні 20 тіків відліку гніздо роздувається, далі випускає павуків. */
    private static boolean nestSummon(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level) || !enabled("SPIDER_NEST_SUMMON_CAVE_SPIDER")
                || countNear(ctx, EntityType.CAVE_SPIDER, 12.0D) >= 6) {
            return false;
        }
        int count = 1 + host.getRandom().nextInt(2);
        return windUp(ctx, 20, 10.0F, elapsed -> CompatReflection.call(host, "setSummonDelay", 20 - elapsed),
                () -> CompatReflection.call(host, "summonSpider", level, host, ctx.target(), host.getRandom(), count),
                () -> CompatReflection.call(host, "setSummonDelay", 120 + host.getRandom().nextInt(60)));
    }

    /** destroyBlock сам перевіряє складність, mobGriefing, налаштування мода та міцність блоків. */
    private static boolean ogreSmash(AbilityContext ctx) {
        return Boolean.TRUE.equals(CompatReflection.get(ctx.host(), "destroyBlock"));
    }

    @FunctionalInterface
    private interface WindUpStep {
        void run(int elapsed);
    }

    /** Підготовка атаки; зривається, якщо ціль сховалася чи відійшла далі за range. Результат action не важливий. */
    private static boolean windUp(AbilityContext ctx, int ticks, float range, WindUpStep step, BooleanSupplier action,
                                  Runnable ended) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || BUSY.contains(host.getUUID()) || host.distanceTo(target) > range) {
            return false;
        }
        BUSY.add(host.getUUID());
        PossessionManager.holdTarget(host, target, ticks + 5);
        AbilityTasks.whilePossessed(ctx, ticks + 1, 1, elapsed -> {
            if (!AbilityEffects.targetValid(ctx) || host.distanceTo(target) > range || !host.hasLineOfSight(target)) {
                return false;
            }
            if (elapsed < ticks) {
                step.run(elapsed);
                return true;
            }
            inside(ctx, action);
            PossessionManager.markProvokedByPossessedHost(host, target);
            return false;
        }, () -> {
            ended.run();
            finish(ctx);
        });
        return true;
    }

    // ---------------------------------------------------------------- гравець усередині тіла

    /** Доки працює код мода, його шкода, ефекти й відкидання не зачіпають гравця, саме тіло та союзників. */
    private static boolean inside(AbilityContext ctx, BooleanSupplier action) {
        AbilityContext previous = running;
        running = ctx;
        try {
            return action.getAsBoolean();
        } finally {
            running = previous;
        }
    }

    private static boolean isSpared(LivingEntity entity) {
        return running != null && !running.canAffect(entity);
    }

    private static void onDamage(LivingAttackEvent event) {
        if (isSpared(event.getEntity())) {
            event.setCanceled(true);
        } else if (running != null && event.getSource().getEntity() == running.host()) {
            PossessionManager.markProvokedByPossessedHost(running.host(), event.getEntity());
        }
    }

    private static void onEffect(MobEffectEvent.Applicable event) {
        LivingEntity entity = event.getEntity();
        if (event.getEffectInstance() != null && (isSpared(entity) || entity.getUUID().equals(seedOwner)
                && entity.level().getGameTime() == seedTick
                && isSeedEffect(event.getEffectInstance().getEffect()))) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static boolean isSeedEffect(MobEffect effect) {
        return effect == MobEffects.POISON || effect == MobEffects.WEAKNESS
                || effect == MobEffects.MOVEMENT_SLOWDOWN;
    }

    /** Насіння альрауни труїть усіх довкола місця влучання, зокрема невидимого гравця у її тілі. */
    private static void onSeedImpact(ProjectileImpactEvent event) {
        if (event.getProjectile().level() instanceof ServerLevel level
                && event.getProjectile().getOwner() instanceof LivingEntity owner && isHmag(owner)
                && PossessionManager.getPossessorId(owner) != null
                && BuiltInRegistries.ENTITY_TYPE.getKey(event.getProjectile().getType()).getPath().equals("poison_seed")) {
            seedOwner = PossessionManager.getPossessorId(owner);
            seedTick = level.getGameTime();
        }
    }

    /** Моби, яких прикликав код мода, стають союзними гравцеві; термін життя лишається таким, як у моді. */
    private static void onJoin(EntityJoinLevelEvent event) {
        if (running != null && !event.getLevel().isClientSide() && event.getEntity() instanceof Mob mob) {
            PossessionSummons.adopt(mob, running.player().getUUID(), Integer.MAX_VALUE);
            if (AbilityEffects.targetValid(running)) {
                mob.setTarget(running.target());
            }
        }
    }

    // ---------------------------------------------------------------- спільне

    private static void finish(AbilityContext ctx) {
        BUSY.remove(ctx.host().getUUID());
        release(ctx);
    }

    private static void release(AbilityContext ctx) {
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 0);
        if (ctx.host() instanceof Mob mob) {
            mob.setTarget(null);
        }
    }

    /** MoveControl під NoAi не тікає, тож стара точка призначення назавжди заборонила б новий ривок. */
    private static void settle(Mob mob) {
        Vec3 motion = mob.getDeltaMovement();
        MoveControl control = mob.getMoveControl();
        control.setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0D);
        control.tick();
        mob.setDeltaMovement(motion);
    }

    /** Одержимим тілом рухає гравець, тож швидкість, яку мод дав мобу, передаємо йому. */
    private static void push(ServerPlayer player, Vec3 motion) {
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        player.fallDistance = 0.0F;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    private static boolean enabled(String option) {
        return !Boolean.FALSE.equals(CompatReflection.staticField(CONFIG, option));
    }

    private static int countNear(AbilityContext ctx, EntityType<?> type, double range) {
        return ctx.host().level().getEntities(ctx.host(), ctx.host().getBoundingBox().inflate(range),
                entity -> entity.getType() == type && entity.isAlive()).size();
    }

    private static boolean isHmag(LivingEntity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals(MOD);
    }
}
