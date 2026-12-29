package ua.meekeyn.requiemunofficial.common.compat.iceandfire;

import ua.meekeyn.requiemunofficial.common.compat.CompatRules;
import java.util.Arrays;
import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.event.PossessionStartedEvent;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Власні здібності мобів Ice and Fire (iceandfire). Викликається, лише якщо мод встановлено.
 *
 * <p>Нічого не імітуємо: клавіша запускає метод вершника, ціль ШІ або анімацію самого мода, а шкоду, ефекти й
 * снаряди робить його ж aiStep по утриманій цілі. Умови та відстані нижче взято з коду Community Edition 2.1:
 * перевіряємо їх наперед, щоб натискання, на яке мод не відповів би, не витрачало кулдаун.
 */
public final class IceAndFireAbilities {

    private static final String MOD = "iceandfire";
    /** Скільки триває один подих: стільки часу гравець «тримає кнопку вогню», як вершник у моді. */
    private static final int MOUNTED_BREATH_TICKS = 100;
    private static final String SIREN_SONG = "RequiemSirenSong";

    private IceAndFireAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar
                .ability("fire_dragon", MOUNTED_BREATH_TICKS, 40.0D, ctx -> mountedBreath(ctx, false))
                .ability("ice_dragon", MOUNTED_BREATH_TICKS, 40.0D, ctx -> mountedBreath(ctx, true))
                .ability("lightning_dragon", MOUNTED_BREATH_TICKS, 40.0D, ctx -> mountedBreath(ctx, false))
                .ability("cyclops", 40, 8.0D, IceAndFireAbilities::cyclopsGrab)
                .ability("hydra", 75, 24.0D, IceAndFireAbilities::hydraBreath)
                .ability("gorgon", 40, 15.0D, IceAndFireAbilities::gorgonStare)
                .ability("cockatrice", 80, 16.0D, IceAndFireAbilities::cockatriceStare)
                // Далі кулдаун веде сам мод у полях сутності, тут лише захист від подвійного натискання.
                .ability("siren", 20, 16.0D, IceAndFireAbilities::sirenSong)
                .ability("sea_serpent", 20, 8.0D, IceAndFireAbilities::seaSerpentBreach)
                .ability("dread_lich", 20, 16.0D, IceAndFireAbilities::lichCast)
                .ability("deathworm", 80, 12.0D, IceAndFireAbilities::deathWormLeap)
                .ability("troll", 35, 6.0D, IceAndFireAbilities::trollSmash)
                .ability("amphithere", 30, 5.0D, IceAndFireAbilities::amphithereWingBlast)
                .ability("stymphalian_bird", 30, 15.0D, IceAndFireAbilities::stymphalianFeathers);

        // Вбудована атака б'є одразу, якщо doHurtTarget мода повернув false, хоча той лише почав анімацію.
        for (String id : List.of("fire_dragon", "ice_dragon", "lightning_dragon")) {
            registrar.attack(id, 10, 3.0D, IceAndFireAbilities::riderBite);
        }
        registrar
                .attack("cyclops", 27, 8.0D, IceAndFireAbilities::cyclopsStrike)
                .attack("gorgon", 20, 4.0D, IceAndFireAbilities::gorgonStrike)
                .attack("hydra", 20, 6.0D, IceAndFireAbilities::hydraStrike)
                .attack("ghost", 10, 4.0D, IceAndFireAbilities::ghostStrike)
                .attack("siren", 20, 4.0D, ctx -> {
                    stopSong(ctx.host(), ctx.player());
                    return modMelee(ctx, 16.0D, 10);
                })
                .attack("sea_serpent", 15, 7.0D, ctx -> modMelee(ctx, 50.0D, 10))
                .attack("hippogryph", 25, 4.0D, ctx -> modMelee(ctx, 8.0D, 10))
                .attack("cockatrice", 30, 4.0D, ctx -> modMelee(ctx, 8.0D, 30))
                .attack("deathworm", 10, 4.0D, ctx -> modMelee(ctx,
                        Mth.square(Math.min(4.0D, 4.0D * ctx.host().getAgeScale())), 8))
                .attack("troll", 20, 4.0D, ctx -> modMelee(ctx, 4.0D, 12))
                .attack("amphithere", 30, 4.0D, ctx -> !ctx.host().isBaby() && modMelee(ctx, 10.0D, 22))
                // Далі за √3 блока птах з утриманою ціллю вже стріляв би пір'ям.
                .attack("stymphalian_bird", 20, 4.0D, ctx -> modMelee(ctx, 3.0D, 9));

        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Pre.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                repairMotion(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(player);
                if (host != null && MOD.equals(typeId(host).getNamespace())) {
                    syncFlight(player, host);
                    syncSong(player, host);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, IceAndFireAbilities::spareOwnRider);

        // Заснути під гравцем дракону не дає IceAndFireDragonMixin; тут будимо того, хто вже спав.
        NeoForge.EVENT_BUS.addListener(PossessionStartedEvent.class, event -> {
            if (isDragon(event.getHost())) {
                wake(event.getHost());
            }
            event.getHost().getPersistentData().remove(SIREN_SONG);
        });
    }

    // ---------------------------------------------------------------- дракони

    /**
     * Подих за правилами самого мода: щотіку викликаємо той самий riderShootFire, що й клавіша вогню вершника.
     * Мод сам вирішує, чи плюнути зарядом чи пустити струмінь, скільки розкривати пащу, яка дальність і шкода
     * за стадією та чи руйнувати блоки. Маля (стадія 1), як і в моді, не дихає.
     */
    private static boolean mountedBreath(AbilityContext ctx, boolean chilling) {
        LivingEntity host = ctx.host();
        if (isDeadBody(host) || Boolean.TRUE.equals(CompatReflection.get(host, "isBaby"))) {
            return false;
        }
        wake(host);
        if (!CompatReflection.call(host, "riderShootFire", ctx.player())) {
            return false;
        }
        AbilityTasks.whilePossessed(ctx, MOUNTED_BREATH_TICKS, 1, elapsed -> {
            if (isDeadBody(host)) {
                return false;
            }
            wake(host);
            CompatReflection.call(host, "riderShootFire", ctx.player());
            CompatReflection.setField(host, "fireStopTicks", 10);
            // Ледяний подих мода чіпляє ефект замороження і на того, хто сидить у самому драконі.
            if (chilling) {
                BuiltInRegistries.MOB_EFFECT.getHolder(id("frozen")).ifPresent(ctx.player()::removeEffect);
            }
            return true;
        }, () -> CompatReflection.call(host, "setBreathingFire", false));
        return true;
    }

    /**
     * Укус вершника: ціль шукає сам мод (погляд гравця, стадія + ширина тіла), шкода — атрибут атаки, без цілі
     * дракон просто клацає пащею. Інтервал у 10 тіків — це невразливість цілі, яка обмежує й вершника.
     */
    private static boolean riderBite(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Object logic = CompatReflection.field(host, "logic");
        if (logic == null || isDeadBody(host)) {
            return false;
        }
        wake(host);
        int stage = CompatReflection.get(host, "getDragonStage") instanceof Integer value ? value : 1;
        Object looked = CompatReflection.getStatic(modPackage(host) + ".util.dragon.DragonUtils", "riderLookingAtEntity",
                host, ctx.player(), stage + host.getBoundingBox().getXsize());
        animate(host, "ANIMATION_BITE");
        if (looked instanceof LivingEntity target && ctx.canAffect(target)) {
            int damage = (int) host.getAttributeValue(Attributes.ATTACK_DAMAGE);
            // Без вершника, бо кусає саме тіло: звичайна атака моба, а не магія від імені гравця.
            if (Boolean.TRUE.equals(CompatReflection.get(logic, "attackTarget", target, null, (float) damage))
                    && healsFromBiting(host)) {
                host.heal(damage * 0.1F);
            }
            PossessionManager.markProvokedByPossessedHost(host, target);
        }
        return true;
    }

    private static boolean healsFromBiting(LivingEntity host) {
        String entities = modPackage(host);
        Object config = CompatReflection.staticField(
                entities.substring(0, entities.lastIndexOf('.')) + ".config.IafCommonConfig", "INSTANCE");
        Object dragon = config == null ? null : CompatReflection.field(config, "dragon");
        Object entry = dragon == null ? null : CompatReflection.field(dragon, "canHealFromBiting");
        return entry != null && Boolean.TRUE.equals(CompatReflection.get(entry, "getValue"));
    }

    /**
     * Зависання й політ мод перемикає лише під вершником, тому робимо це за нього: на землі — ні того, ні
     * іншого, у повітрі з рухом — політ, на місці — зависання.
     */
    private static void syncFlight(ServerPlayer player, LivingEntity host) {
        if (!isDragon(host) && !typeId(host).getPath().equals("hippogryph")) {
            return;
        }
        boolean airborne = PlayerBodyMovement.isFlying(player) && !player.onGround();
        boolean moving = player.getKnownMovement().horizontalDistanceSqr() > 0.01D;
        CompatReflection.call(host, "setFlying", airborne && moving);
        CompatReflection.call(host, "setHovering", airborne && !moving);
    }

    /**
     * Мод не вважає вершником гравця всередині тіла, тож без цього власний подих палив би і його, і саме тіло:
     * струмінь під ноги чи впритул зачіпає дракона, який його випускає.
     */
    private static void spareOwnRider(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        LivingEntity host = victim instanceof ServerPlayer player ? PossessionManager.getBeta16PlayerBodyHost(player)
                : PossessionManager.getPossessorId(victim) != null ? victim : null;
        if (host != null && isDragon(host)
                && (event.getSource().getEntity() == host || event.getSource().getDirectEntity() == host
                || event.getSource().getDirectEntity() instanceof Projectile shot && shot.getOwner() == host)) {
            victim.clearFire();
            event.setCanceled(true);
        }
    }

    /** Сплячий дракон не дихає, а його модель лежить. */
    private static void wake(LivingEntity host) {
        if (host instanceof TamableAnimal animal && host.isSleeping()) {
            animal.setInSittingPose(false);
        }
    }

    /** Труп дракона лишається «живою» сутністю, доки його не розберуть. */
    private static boolean isDeadBody(LivingEntity host) {
        return Boolean.TRUE.equals(CompatReflection.get(host, "isModelDead"));
    }

    // ---------------------------------------------------------------- боси

    /** Удар ногою або топтання: шкоду на своєму тіку анімації завдає aiStep циклопа. */
    private static boolean cyclopsStrike(AbilityContext ctx) {
        if (!within(ctx, 12.0D)) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 16);
        animate(ctx.host(), ctx.host().getRandom().nextBoolean() ? "ANIMATION_KICK" : "ANIMATION_STOMP");
        return true;
    }

    /** Третя атака циклопа: хапає і надкушує здобич. Шкоду й відпускання на 32-му тіку робить його positionRider. */
    private static boolean cyclopsGrab(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || !within(ctx, 16.0D + target.getBbWidth()) || !canCyclopsLift(target)) {
            return false;
        }
        target.stopRiding();
        if (!target.startRiding(host, true)) {
            return false;
        }
        animate(host, "ANIMATION_EATPLAYER");
        // Страховка: здобич не лишається в руці, якщо гравець вийде з тіла посеред укусу.
        AbilityTasks.whilePossessed(ctx, 45, 1, elapsed -> target.isAlive() && target.getVehicle() == host, () -> {
            if (target.getVehicle() == host) {
                target.stopRiding();
            }
        });
        return true;
    }

    private static boolean canCyclopsLift(LivingEntity target) {
        return PossessionManager.getPossessorId(target) == null && target.getBbWidth() < 1.95F && !isDragon(target)
                && !target.getType().is(TagKey.create(Registries.ENTITY_TYPE, id("cyclops_unliftables")));
    }

    /** Ближче 6 блоків голови гідри самі кусають і труять утриману ціль. */
    private static boolean hydraStrike(AbilityContext ctx) {
        if (!within(ctx, 36.0D)) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 20);
        return true;
    }

    /** Від 6 блоків ті самі голови плюють отрутою, доки є ціль; один подих голови в моді триває 60 тіків. */
    private static boolean hydraBreath(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        ServerPlayer player = ctx.player();
        if (ctx.target() == null || CompatRules.blocks(within(ctx, 36.0D))) {
            return false;
        }
        PossessionManager.holdTarget(host, ctx.target(), 60);
        // Плювок не вважає гравця всередині гідри її частиною і міг би отруїти його самого.
        boolean clean = !player.hasEffect(MobEffects.POISON);
        AbilityTasks.whilePossessed(ctx, 90, 1, elapsed -> {
            if (clean) {
                player.removeEffect(MobEffects.POISON);
            }
            return true;
        });
        return true;
    }

    /** Зряча горгона в ближньому бою не б'є: утримана ціль одразу скам'яніла б, тому тримаємо лише осліплену. */
    private static boolean gorgonStrike(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null || !(ctx.host() instanceof Mob gorgon)) {
            return false;
        }
        if (gorgon.hasEffect(MobEffects.BLINDNESS) || target.hasEffect(MobEffects.BLINDNESS)) {
            PossessionManager.holdTarget(gorgon, target, 10);
        }
        gorgon.doHurtTarget(target);
        return true;
    }

    /** Погляд горгони: її aiStep змушує моба глянути у відповідь і перетворює його на статую. */
    private static boolean gorgonStare(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        // Кам'яніння просто видаляє моба, тож одержиме іншим гравцем тіло не чіпаємо.
        if (target == null || gazeBlocked(ctx) || PossessionManager.getPossessorId(target) != null || stoneproof(target)) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), target, 40);
        return true;
    }

    /** Мобів із цим методом (циклоп, хробак, привид, статуї) мод сам звільняє від скам'яніння. */
    private static boolean stoneproof(LivingEntity target) {
        return Arrays.stream(target.getClass().getMethods())
                .anyMatch(method -> method.getName().equals("canBeTurnedToStone"))
                && Boolean.FALSE.equals(CompatReflection.get(target, "canBeTurnedToStone"));
    }

    private static boolean gazeBlocked(AbilityContext ctx) {
        return ctx.host().hasEffect(MobEffects.BLINDNESS) || !Boolean.FALSE.equals(CompatReflection.getStatic(
                modPackage(ctx.host()) + ".GorgonEntity", "isBlindfolded", ctx.target()));
    }

    /**
     * Пісня: чари, тяжіння і власний кулдаун веде aiStep сирени. Без нашого втручання одержима сирена співала б
     * постійно, тож між піснями syncSong тримає singCooldown більшим за нуль. Повторне натискання обриває пісню.
     */
    private static boolean sirenSong(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (stopSong(host, ctx.player())) {
            return true;
        }
        if (CompatRules.blocks(host.isInWater()) || !(host instanceof Mob siren)
                || !(CompatReflection.field(host, "singCooldown") instanceof Integer cooldown) || CompatRules.blocks(cooldown > 2)) {
            return false;
        }
        CompatReflection.setField(host, "singCooldown", 0);
        siren.setAggressive(false);
        CompatReflection.call(host, "setSinging", true);
        host.getPersistentData().putBoolean(SIREN_SONG, true);
        host.playSound(BuiltInRegistries.SOUND_EVENT.getOptional(id("siren_song"))
                .orElse(SoundEvents.NOTE_BLOCK_HARP.value()), 2.0F, 1.0F);
        return true;
    }

    /** stopCharm мода запускає і його перерву між піснями. */
    private static boolean stopSong(LivingEntity host, ServerPlayer player) {
        if (!host.getPersistentData().getBoolean(SIREN_SONG)) {
            return false;
        }
        host.getPersistentData().remove(SIREN_SONG);
        CompatReflection.call(host, "stopCharm", player);
        return true;
    }

    private static void syncSong(ServerPlayer player, LivingEntity host) {
        if (!typeId(host).getPath().equals("siren")
                || !(CompatReflection.field(host, "singCooldown") instanceof Integer cooldown)) {
            return;
        }
        if (host.getPersistentData().getBoolean(SIREN_SONG)) {
            if (cooldown > 0) {
                // Мод сам закінчив пісню: жертва дійшла до сирени.
                host.getPersistentData().remove(SIREN_SONG);
            } else if (host.isInWater()) {
                stopSong(host, player);
            }
        } else if (cooldown < 2) {
            CompatReflection.setField(host, "singCooldown", 2);
        }
    }

    /** Утриманий погляд: промінь, позу, в'янення, сповільнення та нудоту робить aiStep кокатриса. */
    private static boolean cockatriceStare(AbilityContext ctx) {
        // Ближче 4 блоків мод переходить на дзьоб.
        if (ctx.target() == null || gazeBlocked(ctx) || CompatRules.blocks(within(ctx, 16.0D)
                || !Boolean.TRUE.equals(CompatReflection.get(ctx.host(), "canUseStareOn", ctx.target())))) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 80);
        return true;
    }

    /**
     * Стрибок із води (SeaSerpentAIJumpGoal): шкоду всім довкола завдає сам змій, коли знову пірне. Подиху
     * бульбашками немає навмисно: у цій версії мода вони на сервері не рухаються і нікого не ранять.
     */
    private static boolean seaSerpentBreach(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        Object goal = goal(host, "SeaSerpentAIJumpGoal");
        if (goal == null || CompatRules.blocks(!Integer.valueOf(0).equals(CompatReflection.field(host, "jumpCooldown")))
                || !(CompatReflection.field(goal, "JUMP_DISTANCES") instanceof int[] distances)) {
            return false;
        }
        Direction direction = host.getMotionDirection();
        for (int distance : distances) {
            for (String check : List.of("canJumpTo", "isAirAbove")) {
                if (CompatRules.blocks(!Boolean.TRUE.equals(CompatReflection.get(goal, check, host.blockPosition(),
                        direction.getStepX(), direction.getStepZ(), distance)))) {
                    return false;
                }
            }
        }
        if (!jumpAs(ctx, goal, "start")) {
            return false;
        }
        AbilityTasks.whilePossessed(ctx, 100, 1, elapsed -> (elapsed < 4 || !ctx.player().onGround())
                        && Boolean.TRUE.equals(CompatReflection.get(host, "isJumpingOutOfWater")),
                () -> CompatReflection.call(host, "setJumpingOutOfWater", false));
        return true;
    }

    /** Стрибок хробака на здобич із піску (DeathWormAIAttackGoal), а поруч із нею — його ж укус. */
    private static boolean deathWormLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        Object goal = goal(host, "DeathWormAIAttackGoal");
        if (goal == null || target == null || CompatRules.blocks(within(ctx, 4.0D) || !within(ctx, 144.0D)
                || !ctx.player().onGround() && !host.onGround() || !onSand(host))) {
            return false;
        }
        PossessionManager.holdTarget(host, target, 45);
        if (!jumpAs(ctx, goal, "jumpAttack")) {
            return false;
        }
        AbilityTasks.whilePossessed(ctx, 35, 1, elapsed -> {
            if (!AbilityEffects.targetValid(ctx)) {
                return false;
            }
            if (host.distanceTo(target) < 3.0F && host.hasLineOfSight(target)) {
                ((Mob) host).doHurtTarget(target);
                return false;
            }
            return true;
        });
        return true;
    }

    private static boolean onSand(LivingEntity host) {
        return host.level().getBlockState(host.blockPosition()).is(BlockTags.SAND)
                || host.level().getBlockState(host.getBlockPosBelowThatAffectsMyMovement()).is(BlockTags.SAND);
    }

    // ---------------------------------------------------------------- решта мобів

    /** Удар кийком згори з вибухом, який не ламає блоків: троль б'є так ціль, до якої не дістає рукою. */
    private static boolean trollSmash(AbilityContext ctx) {
        if (ctx.target() == null || CompatRules.blocks(within(ctx, 3.0D) || !within(ctx, 30.0D)) || !AbilityEffects.canGrief(ctx.host())) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 12);
        animate(ctx.host(), "ANIMATION_STRIKE_VERTICAL");
        return true;
    }

    /** Порив крил: половина шкоди атаки, доки ціль не далі 5 блоків; рахує tick самого амфітера. */
    private static boolean amphithereWingBlast(AbilityContext ctx) {
        if (ctx.target() == null || CompatRules.blocks(ctx.host().isBaby() || !within(ctx, 25.0D))) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 22);
        animate(ctx.host(), "ANIMATION_WING_BLAST");
        return true;
    }

    /** Два залпи по чотири пера на 7-му і 14-му тіках анімації випускає aiStep птаха, але лише у стані польоту. */
    private static boolean stymphalianFeathers(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || CompatRules.blocks(within(ctx, 3.0D) || !within(ctx, 225.0D))) {
            return false;
        }
        // Ватажок на землі садив би й нашого птаха посеред залпу, тому той веде власну зграю.
        Object flock = CompatReflection.field(host, "flock");
        if (flock != null && !Boolean.TRUE.equals(CompatReflection.get(flock, "isLeader", host))) {
            CompatReflection.setField(host, "flock",
                    CompatReflection.getStatic(flock.getClass().getName(), "createFlock", host));
        }
        PossessionManager.holdTarget(host, ctx.target(), 18);
        animate(host, "ANIMATION_SHOOT_ARROWS");
        AbilityTasks.whilePossessed(ctx, 18, 1, elapsed -> CompatReflection.call(host, "setFlying", true));
        return true;
    }

    /** Удар привида: шкоду на 4-му тіку анімації завдає його aiStep, якщо ціль ближче 1.4 блока. */
    private static boolean ghostStrike(AbilityContext ctx) {
        if (!within(ctx, 4.0D)) {
            return false;
        }
        PossessionManager.holdTarget(ctx.host(), ctx.target(), 7);
        animate(ctx.host(), "ANIMATION_HIT");
        return true;
    }

    /**
     * Чаклунство лича: прислужник, до п'яти; посох обов'язковий, як у моді. Черепа, якого мод кидає між
     * прикликаннями, немає навмисно: у цій версії він з'являється в точці 0, 0, 0 світу й розганяється звідти так,
     * що сервер завантажує сотні тисяч чанків.
     */
    private static boolean lichCast(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (ctx.target() == null || !(host instanceof RangedAttackMob lich)
                || !BuiltInRegistries.ITEM.getKey(host.getMainHandItem().getItem()).equals(id("lich_staff"))) {
            return false;
        }
        if (CompatRules.blocks(!Integer.valueOf(0).equals(CompatReflection.field(host, "minionCooldown"))
                || !(CompatReflection.get(host, "getMinionCount") instanceof Integer count) || count >= 5)) {
            return false;
        }
        lich.performRangedAttack(ctx.target(), 0.0F);
        return true;
    }

    // ---------------------------------------------------------------- спільне

    /** doHurtTarget мода обирає анімацію, а шкоду завдає його ж tick утриманій цілі, якщо та досить близько. */
    private static boolean modMelee(AbilityContext ctx, double maxDistanceSqr, int holdTicks) {
        if (!(ctx.host() instanceof Mob mob) || !within(ctx, maxDistanceSqr)) {
            return false;
        }
        PossessionManager.holdTarget(mob, ctx.target(), holdTicks);
        mob.doHurtTarget(ctx.target());
        return true;
    }

    /** Відстань між центрами, як її міряє мод; без цілі — false. */
    private static boolean within(AbilityContext ctx, double maxDistanceSqr) {
        return ctx.target() != null && ctx.host().distanceToSqr(ctx.target()) < maxDistanceSqr;
    }

    @Nullable
    private static Object goal(LivingEntity host, String className) {
        return host instanceof Mob mob ? mob.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal)
                .filter(goal -> goal.getClass().getSimpleName().equals(className)).findFirst().orElse(null) : null;
    }

    /** Стрибок рахує ціль ШІ мода, а поштовх, який вона дала тілу, отримує гравець, що ним рухає. */
    private static boolean jumpAs(AbilityContext ctx, Object goal, String method) {
        LivingEntity host = ctx.host();
        Vec3 before = host.getDeltaMovement();
        if (host.isPassenger() || !CompatReflection.call(goal, method)) {
            return false;
        }
        if (PossessionManager.usesBeta16PlayerBody(host)) {
            ServerPlayer player = ctx.player();
            player.setDeltaMovement(player.getDeltaMovement().add(host.getDeltaMovement().subtract(before)));
            player.hasImpulse = true;
            if (player.connection != null) {
                player.connection.send(new ClientboundSetEntityMotionPacket(player));
            }
        }
        return true;
    }

    /** Сплеск змія ділить на відстань до жертви, а для гравця всередині самого змія вона нульова. */
    private static void repairMotion(ServerPlayer player) {
        Vec3 motion = player.getDeltaMovement();
        if (!Double.isFinite(motion.x) || !Double.isFinite(motion.y) || !Double.isFinite(motion.z)) {
            player.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static boolean isDragon(LivingEntity entity) {
        return typeId(entity).getPath().endsWith("_dragon");
    }

    private static ResourceLocation typeId(LivingEntity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
    }

    /** Запускає анімацію мода з початку; клієнтам її надсилає AnimationHandler на нульовому тіку. */
    private static void animate(LivingEntity host, String name) {
        Object animation = CompatReflection.field(host, name);
        if (animation != null) {
            CompatReflection.call(host, "setAnimationTick", 0);
            CompatReflection.call(host, "setAnimation", animation);
        }
    }

    /** Пакет сутностей мода: у різних портах він різний, а вкладені назви здебільшого збігаються. */
    private static String modPackage(LivingEntity host) {
        return host.getClass().getPackageName();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }
}
