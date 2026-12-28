package ua.meekeyn.requiemunofficial.common.compat.mowziesmobs;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityElement;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Власні здібності мобів Mowzie's Mobs (mowziesmobs). Викликається, лише якщо мод встановлено.
 *
 * <p>У моді дві системи. Старші моби (LLibrary) запускають анімацію, а шкоду завдає ціль ШІ цієї анімації;
 * цілі одержимого тіла не тікають, тож потрібну крутить {@link GoalDriver}. Новіші (GeckoLib) мають AbilityHandler,
 * який тікає сам. Рух тіла в обох випадках доводиться передавати гравцеві: тіло лише повторює його позицію.
 */
public final class MowziesMobsAbilities {

    private static final String MOD_ID = "mowziesmobs";
    private static final String GOAL_PACKAGE = "com.bobmowzie.mowziesmobs.server.ai.animation";
    private static final String ANIMATION_HANDLER = "com.ilexiconn.llibrary.server.animation.AnimationHandler";
    private static final String ANIMATED_ENTITY = "com.ilexiconn.llibrary.server.animation.IAnimatedEntity";
    private static final String ABILITY_HANDLER = "com.bobmowzie.mowziesmobs.server.ability.AbilityHandler";
    private static final String BOULDER_TIER =
            "com.bobmowzie.mowziesmobs.server.entity.effects.geomancy.EntityGeomancyBase$GeomancyTier";

    /** До якого ігрового часу триває розпочата дія; сам спливає, якщо сервер зупинили посеред неї. */
    private static final String BUSY_UNTIL = "RequiemMowzieBusyUntil";
    /** Найдовша анімація (удар фростмо об землю) — 113 тіків, ланцюжок замахів лицаря — 145. */
    private static final int MAX_ANIMATION_TICKS = 160;
    private static final int PACK_LIFETIME = 600;

    private static final IntConsumer NOTHING = tick -> {
    };

    private MowziesMobsAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar.attack("foliaath", 20, 4.0D, MowziesMobsAbilities::foliaathBite)
                .ability("foliaath", 30, 4.0D, MowziesMobsAbilities::foliaathHide);

        registrar.attack("ferrous_wroughtnaut", 20, 5.0D, ctx -> {
            wake(ctx.host());
            return animate(ctx, "ATTACK_ANIMATION", true, NOTHING);
        }).ability("ferrous_wroughtnaut", 140, 8.0D, MowziesMobsAbilities::wroughtnautSmash);

        registrar.attack("frostmaw", 20, 6.5D, ctx -> {
            wake(ctx.host());
            return animate(ctx, "SWIPE_ANIMATION", true, NOTHING);
        }).ability("frostmaw", 240, 32.0D, MowziesMobsAbilities::frostmawPower);

        registrar.attack("umvuthi", 30, 24.0D, MowziesMobsAbilities::umvuthiAttack)
                .ability("umvuthi", 240, 32.0D, ctx -> useAbility(ctx,
                        ctx.player().isShiftKeyDown() ? "SUPERNOVA_ABILITY" : "SOLAR_BEAM_ABILITY",
                        false, 110, NOTHING));

        registrar.attack("sculptor", 30, 32.0D, ctx -> hurlBoulder(ctx, 0))
                .ability("sculptor", 160, 32.0D, ctx -> hurlBoulder(ctx, 2));

        registrar.attack("elokosa_howler", 40, 12.0D, ctx -> distanceToTarget(ctx) > 4.0D
                        ? elokosaLeap(ctx) : useAbility(ctx, "ATTACK_COMBO_ABILITY", true, 60, NOTHING))
                .ability("elokosa_howler", 600, 24.0D, MowziesMobsAbilities::howlerCall)
                .attack("elokosa_follower_howler", 25, 3.5D,
                        ctx -> useAbility(ctx, "ATTACK_ABILITY", true, 40, NOTHING))
                .ability("elokosa_follower_howler", 60, 16.0D, ctx -> ctx.player().isShiftKeyDown()
                        ? elokosaTransform(ctx) : elokosaLeap(ctx));

        registrar.attack("umvuthana", 20, 3.5D, ctx -> useAbility(ctx, "ATTACK_ABILITY", true, 30, NOTHING))
                .ability("umvuthana", 60, 10.0D, MowziesMobsAbilities::umvuthanaCounter)
                .attack("umvuthana_raptor", 20, 3.5D,
                        ctx -> useAbility(ctx, "ATTACK_ABILITY", true, 30, NOTHING))
                .ability("umvuthana_raptor", 600, 24.0D, MowziesMobsAbilities::raptorCall)
                .ability("umvuthana_crane", 160, 16.0D, MowziesMobsAbilities::craneSunblock);

        registrar.ability("naga", 100, 24.0D, MowziesMobsAbilities::nagaPower)
                .ability("bluff", 100, 16.0D, MowziesMobsAbilities::bluffSlam)
                .ability("lantern", 40, 8.0D, MowziesMobsAbilities::lanternPuff)
                .ability("grottol", 100, 8.0D, MowziesMobsAbilities::grottolBurrow);

        NeoForge.EVENT_BUS.addListener(MowziesMobsAbilities::onIncomingDamage);
    }

    /** Удари мода б'ють усіх навколо, тож захист PvP, команди та прикликаних помічників перевіряємо тут. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof Mob host) || !(host.level() instanceof ServerLevel level)
                || !MOD_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getNamespace())) {
            return;
        }
        UUID possessorId = PossessionManager.getPossessorId(host);
        ServerPlayer player = possessorId == null ? null : PossessionManager.getActivePossessor(level, possessorId);
        if (player == null || PossessionManager.findPossessedHost(player) != host) {
            return;
        }
        if (PossessionAbilityManager.canAffect(player, host, event.getEntity())) {
            PossessionManager.markProvokedByPossessedHost(host, event.getEntity());
        } else {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- фоліат

    private static boolean foliaathBite(AbilityContext ctx) {
        emerge(ctx.host(), true);
        return animate(ctx, "ATTACK_ANIMATION", true, tick -> emerge(ctx.host(), true));
    }

    /** Засідка: схований фоліат невразливий, але не бачить здобичі; виринувши, кусає того, хто поруч. */
    private static boolean foliaathHide(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host)) {
            return false;
        }
        boolean hidden = !(CompatReflection.get(host, "getActivateTarget") instanceof Integer target) || target == 0;
        emerge(host, hidden);
        if (!hidden) {
            return true;
        }
        setBusy(host, 30);
        AbilityTasks.later(ctx, 27, () -> {
            setBusy(host, 0);
            List<LivingEntity> prey = AbilityEffects.inRadius(ctx, host.position(), 4.0D);
            if (!prey.isEmpty()) {
                animate(new AbilityContext(ctx.player(), host, prey.getFirst(), ctx.key(), ctx.reach()),
                        "ATTACK_ANIMATION", true, tick -> emerge(host, true));
            }
        });
        return true;
    }

    /** 31 вимикає лічильник, за яким фоліат без цілі сам ховається. */
    private static void emerge(LivingEntity host, boolean out) {
        CompatReflection.call(host, "setActivateTarget", out ? 30 : 0);
        CompatReflection.setField(host, "lastTimeDecrease", 31);
    }

    // ---------------------------------------------------------------- лицар і фростмо

    /** Сплячий бос нерухомий для своєї моделі й лікується; під гравцем він має бути розбуджений. */
    private static void wake(LivingEntity host) {
        CompatReflection.call(host, "setActive", true);
        CompatReflection.setField(host, "active", true);
    }

    /** Поруч — вертикальний удар сокирою (спина тоді вразлива), інакше тупіт із ударною хвилею. */
    private static boolean wroughtnautSmash(AbilityContext ctx) {
        wake(ctx.host());
        boolean axe = ctx.target() != null && distanceToTarget(ctx) <= 4.5D && !ctx.player().isShiftKeyDown();
        return animate(ctx, axe ? "VERTICAL_ATTACK_ANIMATION" : "STOMP_ATTACK_ANIMATION", axe, NOTHING);
    }

    /** Без кристала фростмо не має морозної сили, лишається удар об землю. */
    private static boolean frostmawPower(AbilityContext ctx) {
        wake(ctx.host());
        boolean crystal = Boolean.TRUE.equals(CompatReflection.get(ctx.host(), "getHasCrystal"));
        if (!crystal || ctx.player().isShiftKeyDown()) {
            return animate(ctx, "SLAM_ANIMATION", false, NOTHING);
        }
        if (ctx.target() != null && distanceToTarget(ctx) > 13.5D) {
            return animate(ctx, "ICE_BALL_ANIMATION", true, NOTHING);
        }
        // Без цілі подих іде за поглядом гравця, а не за нею.
        return animate(ctx, "ICE_BREATH_ANIMATION", false, NOTHING);
    }

    // ---------------------------------------------------------------- Умвуті та умвутани

    private static boolean umvuthiAttack(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null || distanceToTarget(ctx) <= 4.0D) {
            return useAbility(ctx, "SOLAR_FLARE_ABILITY", false, 40, NOTHING);
        }
        // Сонячний удар падає з неба: під дахом він одразу зникає.
        return target.level().canSeeSkyFromBelowWater(target.blockPosition())
                && useAbility(ctx, "SUNSTRIKE_ABILITY", true, 30, NOTHING);
    }

    /** Контрудар: коротка невразливість, ривок і сильне відкидання першого зачепленого. */
    private static boolean umvuthanaCounter(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        double strength = ctx.target() == null ? 1.0D
                : Math.clamp(host.distanceTo(ctx.target()) / 2.0D - 1.0D, 0.0D, 1.0D);
        boolean[] done = new boolean[2];
        return useAbility(ctx, "BLOCK_COUNTER_ABILITY", false, 25, tick -> {
            if (tick < 5 || done[1]) {
                return;
            }
            if (!done[0]) {
                done[0] = true;
                push(ctx, flatLook(ctx).scale(1.6D * strength).add(0.0D, 0.1D, 0.0D));
            }
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 2.2D)) {
                if (Boolean.TRUE.equals(CompatReflection.get(host, "doHurtTarget", victim, 1.2F, 3.0F))) {
                    done[1] = true;
                    return;
                }
            }
        });
    }

    private static boolean raptorCall(AbilityContext ctx) {
        EntityType<?> follower = type("umvuthana");
        return follower != null && useAbility(ctx, "ROAR_ABILITY", false, 40, NOTHING)
                && AbilityEffects.summon(ctx, follower, ctx.host().position(), 2, PACK_LIFETIME) > 0;
    }

    /** Сонячний захист того, на кого дивиться гравець, або себе самого. */
    private static boolean craneSunblock(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity ally = ctx.player().isShiftKeyDown() ? null : ctx.target();
        if (ally == null) {
            if (!useAbility(ctx, "HEAL_ABILITY", false, 40, NOTHING)) {
                return false;
            }
            BuiltInRegistries.MOB_EFFECT.getHolder(id("sunblock"))
                    .ifPresent(effect -> host.addEffect(new MobEffectInstance(effect, 100)));
            host.heal(4.0F);
            return true;
        }
        return useAbility(ctx, "HEAL_ABILITY", true, 100, tick -> {
            // Ефект щотіку накладає сам мод; його лікування (0,15 за секунду) розраховане на боса.
            if (tick % 20 == 19 && ally.isAlive()) {
                ally.heal(1.0F);
            }
        });
    }

    // ---------------------------------------------------------------- елокоси

    private static boolean elokosaLeap(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host) || host.isPassenger() || flatLook(ctx).lengthSqr() < 1.0E-4D) {
            return false;
        }
        LivingEntity target = ctx.target();
        Vec3 direction = flatLook(ctx);
        double speed = 1.3D;
        if (target != null) {
            Vec3 offset = target.position().subtract(host.position()).multiply(1.0D, 0.0D, 1.0D);
            if (offset.lengthSqr() > 1.0E-4D) {
                direction = offset.normalize();
                speed = Math.clamp(offset.length() * 0.14D, 0.6D, 1.5D);
            }
        }
        Vec3 motion = direction.scale(speed).add(0.0D, 0.55D, 0.0D);
        CompatReflection.call(host, "setStalking", false);
        CompatReflection.setField(host, "jumpVel", motion);
        CompatReflection.setField(host, "jumpGoalPos", host.position().add(direction.scale(8.0D)));
        boolean[] slashed = new boolean[1];
        boolean started = useAbility(ctx, "LEAP_TO_TARGET_ABILITY", false, 50, tick -> {
            if (slashed[0]) {
                return;
            }
            if (tick < 6) {
                // Клієнт відірветься від землі із затримкою, а мод приземлив би стрибок одразу.
                host.setOnGround(false);
            }
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 3.0D)) {
                slashed[0] = true;
                PossessionManager.holdTarget(host, victim, 25);
                interruptActive(host);
                CompatReflection.call(host, "sendAbilityMessage", CompatReflection.field(host, "LEAP_ATTACK_ABILITY"));
                return;
            }
        });
        if (started) {
            push(ctx, motion);
        }
        return started;
    }

    private static boolean elokosaTransform(AbilityContext ctx) {
        return useAbility(ctx, isNightForm(ctx.host()) ? "NIGHT_TO_DAY_ABILITY" : "DAY_TO_NIGHT_ABILITY",
                false, 60, NOTHING);
    }

    /** Виття ватажка; денна подоба спершу обертається — це обернення теж закінчується криком. */
    private static boolean howlerCall(AbilityContext ctx) {
        EntityType<?> follower = type("elokosa_follower_howler");
        if (follower == null || !useAbility(ctx,
                isNightForm(ctx.host()) ? "SCREAM_ABILITY" : "DAY_TO_NIGHT_ABILITY", false, 60, NOTHING)) {
            return false;
        }
        AbilityTasks.later(ctx, 16, () -> AbilityEffects.summon(ctx, follower, ctx.host().position(), 2,
                PACK_LIFETIME, mob -> {
                    // Денна елокоса тікає від усіх, а нічна спершу довго вистежує.
                    CompatReflection.call(mob, "setNightForm", true);
                    CompatReflection.setField(mob, "preventTransform", true);
                    CompatReflection.call(mob, "setStalking", false);
                }));
        return true;
    }

    private static boolean isNightForm(LivingEntity host) {
        return Boolean.TRUE.equals(CompatReflection.get(host, "getNightForm"));
    }

    // ---------------------------------------------------------------- скульптор

    /**
     * Здібність захисту скульптора: камінь виростає перед ним і летить у того, хто пустив снаряд. Снаряд підставний,
     * а його власник — невидима мітка в точці прицілу; у світ їх не додаємо.
     */
    private static boolean hurlBoulder(AbilityContext ctx, int extra) {
        LivingEntity host = ctx.host();
        if (isBusy(host) || !(host.level() instanceof ServerLevel level)) {
            return false;
        }
        ArmorStand mark = EntityType.ARMOR_STAND.create(level);
        Arrow decoy = EntityType.ARROW.create(level);
        if (mark == null || decoy == null) {
            return false;
        }
        moveMark(ctx, mark);
        decoy.setOwner(mark);
        decoy.setPos(host.position().add(flatLook(ctx)));
        if (!CompatReflection.setField(host, "guardProjectileTarget", decoy)) {
            return false;
        }
        boolean started = useAbility(ctx, "GUARD_ABILITY", false, 40, tick -> {
            if (tick > 10) {
                return;
            }
            moveMark(ctx, mark);
            Object guard = CompatReflection.get(host, "getAbility", CompatReflection.field(host, "GUARD_ABILITY"));
            if (guard != null && CompatReflection.get(guard, "getBoulder") instanceof Entity boulder
                    && !boulder.isRemoved()) {
                boulder.setPos(boulderSpot(ctx, 0.0D, boulder.getBbHeight()));
            }
        });
        if (started) {
            for (int i = 0; i < extra; i++) {
                raiseBoulder(ctx, level, i == 0 ? 2.5D : -2.5D, 20 + i * 10);
            }
        }
        return started;
    }

    /** Середній камінь мода збоку від скульптора; кидаємо його самі, бо ШІ скульптора потребує стовпа-арени. */
    private static void raiseBoulder(AbilityContext ctx, ServerLevel level, double side, int throwAt) {
        EntityType<?> type = type("boulder_projectile");
        Object tier = CompatReflection.staticField(BOULDER_TIER, "MEDIUM");
        Entity boulder = type == null || tier == null ? null : type.create(level);
        if (boulder == null) {
            return;
        }
        CompatReflection.call(boulder, "setCasterID", ctx.host().getUUID());
        CompatReflection.call(boulder, "setTier", tier);
        CompatReflection.call(boulder, "setSizeParams");
        CompatReflection.call(boulder, "setBlock", Blocks.STONE.defaultBlockState());
        CompatReflection.call(boulder, "setDeathTime", throwAt + 20);
        CompatReflection.call(boulder, "activate");
        boulder.setPos(boulderSpot(ctx, side, 1.5D));
        if (!level.addFreshEntity(boulder)) {
            return;
        }
        AbilityTasks.whilePossessed(ctx, throwAt + 1, 1, elapsed -> {
            if (boulder.isRemoved()) {
                return false;
            }
            Vec3 spot = boulderSpot(ctx, side, 1.5D);
            boulder.setPos(spot);
            if (elapsed >= throwAt && CompatReflection.get(boulder, "getSpeed") instanceof Float speed) {
                Vec3 flight = aim(ctx).subtract(spot.add(0.0D, 0.75D, 0.0D)).normalize().scale(speed);
                CompatReflection.call(boulder, "shoot", flight);
            }
            return true;
        });
    }

    private static Vec3 boulderSpot(AbilityContext ctx, double side, double height) {
        LivingEntity host = ctx.host();
        Vec3 look = flatLook(ctx);
        // Впритул камінь не можна ставити за спиною цілі.
        double ahead = distanceToTarget(ctx) < 4.0D ? 2.0D : 3.0D;
        Vec3 right = new Vec3(-look.z, 0.0D, look.x);
        return host.position().add(look.scale(ahead)).add(right.scale(side))
                .add(0.0D, Math.max(0.3D, (host.getBbHeight() - height) * 0.5D), 0.0D);
    }

    private static void moveMark(AbilityContext ctx, ArmorStand mark) {
        mark.setPos(aim(ctx).subtract(0.0D, mark.getBbHeight() * 0.5D, 0.0D));
    }

    // ---------------------------------------------------------------- нага, утес, ліхтар, гроттол

    private static boolean nagaPower(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host)) {
            return false;
        }
        CompatReflection.setField(host, "interrupted", false);
        if (ctx.player().isShiftKeyDown()) {
            return animate(ctx, "SWOOP_ANIMATION", true, tick -> {
                if (tick >= 23 && tick < 44) {
                    push(ctx, host.getDeltaMovement());
                }
            });
        }
        // Ціль не тримаємо: мод плював би лише вниз і не далі кількох блоків, а гравець цілиться сам.
        boolean[] spat = new boolean[1];
        return animate(ctx, "SPIT_ANIMATION", false, tick -> {
            if (tick >= 30 && !spat[0]) {
                spat[0] = true;
                spit(ctx);
            }
        });
    }

    private static void spit(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        EntityType<?> type = type("poison_ball");
        Entity ball = type == null ? null : type.create(host.level());
        if (ball == null) {
            return;
        }
        Vec3 mouth = AbilityEffects.mouth(host, ctx.player().getLookAngle());
        Vec3 path = aim(ctx).subtract(mouth);
        double flight = Math.clamp(path.length() / 1.1D, 1.0D, 45.0D);
        // Гравітація кулі 0,05 за тік: беремо вище рівно на її просідання.
        Vec3 motion = path.scale(1.0D / flight).add(0.0D, 0.025D * (flight + 1.0D), 0.0D);
        CompatReflection.call(ball, "setCasterID", host.getUUID());
        ball.setPos(mouth);
        CompatReflection.call(ball, "shoot", motion.x, motion.y, motion.z, 1.0F, 0.0F);
        host.level().addFreshEntity(ball);
        sound(host, "naga.acidspit");
        sound(host, "naga.acidspithiss");
    }

    /** Удар об землю з тріщиною; мод чекає на приземлення, тож у повітрі тягнемо гравця вниз. */
    private static boolean bluffSlam(AbilityContext ctx) {
        return useAbility(ctx, "ATTACK_ABILITY", true, 80, tick -> {
            if (tick >= 11 && !ctx.player().onGround()) {
                push(ctx, new Vec3(0.0D, -1.5D, 0.0D));
            }
        });
    }

    private static boolean lanternPuff(AbilityContext ctx) {
        boolean[] puffed = new boolean[1];
        return animate(ctx, "PUFF_ANIMATION", false, tick -> {
            if (tick < 7 || puffed[0]) {
                return;
            }
            puffed[0] = true;
            Vec3 look = ctx.player().getLookAngle();
            push(ctx, new Vec3(look.x * 0.6D, 0.6D, look.z * 0.6D));
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, ctx.host().position(), 6.0D)) {
                Vec3 away = victim.position().subtract(ctx.host().position()).multiply(1.0D, 0.0D, 1.0D);
                victim.push(away.normalize().scale(0.8D).add(0.0D, 0.25D, 0.0D));
                victim.hurtMarked = true;
                PossessionManager.markProvokedByPossessedHost(ctx.host(), victim);
            }
        });
    }

    /**
     * Гроттол закопується й виринає попереду. Анімацію BURROW мода запускати не можна: вона завершується
     * зникненням тіла.
     */
    private static boolean grottolBurrow(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (isBusy(host) || host.isPassenger() || !host.onGround()
                || !(host.level() instanceof ServerLevel level) || !isDiggable(host, host.blockPosition().below())
                || findBurrowExit(ctx, level) == null) {
            return false;
        }
        setBusy(host, 20);
        AbilityTasks.whilePossessed(ctx, 16, 1, elapsed -> {
            if (elapsed % 4 == 0) {
                digEffects(host, level);
            }
            if (elapsed == 15) {
                Vec3 exit = findBurrowExit(ctx, level);
                if (exit != null) {
                    movePlayer(ctx, exit);
                    digEffects(host, level);
                }
            }
            return true;
        }, () -> setBusy(host, 0));
        return true;
    }

    @Nullable
    private static Vec3 findBurrowExit(AbilityContext ctx, ServerLevel level) {
        LivingEntity host = ctx.host();
        Vec3 look = flatLook(ctx);
        if (look.lengthSqr() < 1.0E-4D) {
            return null;
        }
        for (int distance = 12; distance >= 3; distance--) {
            BlockPos column = BlockPos.containing(host.position().add(look.scale(distance)));
            for (int step = 0; step <= 6; step++) {
                BlockPos feet = column.above(step % 2 == 0 ? -step / 2 : (step + 1) / 2);
                Vec3 spot = Vec3.atBottomCenterOf(feet);
                if (level.isLoaded(feet) && level.getWorldBorder().isWithinBounds(feet)
                        && isDiggable(host, feet.below())
                        && level.noCollision(host, host.getDimensions(host.getPose()).makeBoundingBox(spot))) {
                    return spot;
                }
            }
        }
        return null;
    }

    private static boolean isDiggable(LivingEntity host, BlockPos pos) {
        return Boolean.TRUE.equals(CompatReflection.get(host, "isBlockDiggable", host.level().getBlockState(pos)));
    }

    private static void digEffects(LivingEntity host, ServerLevel level) {
        BlockState ground = level.getBlockState(host.blockPosition().below());
        if (!ground.isAir()) {
            AbilityEffects.particles(level, new BlockParticleOption(ParticleTypes.BLOCK, ground),
                    host.position().add(0.0D, 0.1D, 0.0D), 20, new Vec3(0.4D, 0.1D, 0.4D), 0.1D);
        }
        sound(host, "grottol.burrow");
    }

    private static void movePlayer(AbilityContext ctx, Vec3 spot) {
        ServerPlayer player = ctx.player();
        player.fallDistance = 0.0F;
        if (player.connection != null) {
            player.connection.teleport(spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        } else {
            player.absMoveTo(spot.x, spot.y, spot.z);
        }
        PossessionManager.syncBeta16HostToPlayer(player, ctx.host());
    }

    // ---------------------------------------------------------------- дві системи мода

    /**
     * Анімація LLibrary разом із ціллю ШІ, яка завдає її шкоди.
     *
     * @param chase тримати ціль натискання: більшість ударів мода читає getTarget()
     * @param step  отримує поточний тік анімації
     */
    private static boolean animate(AbilityContext ctx, String name, boolean chase, IntConsumer step) {
        if (!(ctx.host() instanceof Mob host) || isBusy(host)) {
            return false;
        }
        Object animation = CompatReflection.field(host, name);
        Object none = CompatReflection.staticField(ANIMATED_ENTITY, "NO_ANIMATION");
        if (animation == null || none == null) {
            return false;
        }
        if (chase && ctx.target() != null) {
            PossessionManager.holdTarget(host, ctx.target(), MAX_ANIMATION_TICKS);
        }
        sendAnimation(host, animation);
        setBusy(host, MAX_ANIMATION_TICKS);
        GoalDriver driver = new GoalDriver(host);
        AbilityTasks.whilePossessed(ctx, MAX_ANIMATION_TICKS, 1, elapsed -> {
            driver.tick();
            if (CompatReflection.get(host, "getAnimation") == none) {
                return false;
            }
            if (CompatReflection.get(host, "getAnimationTick") instanceof Integer tick) {
                step.accept(tick);
            }
            return true;
        }, () -> {
            driver.stop();
            // Анімація без своєї цілі ШІ інакше не скінчилася б ніколи.
            if (CompatReflection.get(host, "getAnimation") == animation) {
                sendAnimation(host, none);
            }
            finish(host);
        });
        return true;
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
        if (type == null || !interruptActive(host)) {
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
                interruptActive(host);
            }
        });
        return true;
    }

    @Nullable
    private static Object activeType(LivingEntity host) {
        return CompatReflection.get(host, "getActiveAbilityType");
    }

    /** Зупиняє біль, балачку чи тривогу; false, якщо тіло гине або саме вилазить із землі чи ховається. */
    private static boolean interruptActive(LivingEntity host) {
        Object type = activeType(host);
        if (type == null) {
            return true;
        }
        String name = String.valueOf(CompatReflection.get(type, "getName"));
        if (name.endsWith("die") || name.endsWith("activate")) {
            return false;
        }
        Object handler = CompatReflection.staticField(ABILITY_HANDLER, "INSTANCE");
        return handler != null && CompatReflection.call(handler, "sendInterruptAbilityMessage", host, type);
    }

    private static void finish(LivingEntity host) {
        setBusy(host, 0);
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

    /** Крутить цілі ШІ анімацій мода замість goalSelector, який в одержимого тіла стоїть. */
    private static final class GoalDriver {
        private final List<Goal> goals = new ArrayList<>();
        @Nullable
        private Goal active;

        private GoalDriver(Mob host) {
            for (WrappedGoal wrapped : host.goalSelector.getAvailableGoals()) {
                if (isAnimationGoal(wrapped.getGoal())) {
                    goals.add(wrapped.getGoal());
                }
            }
        }

        private static boolean isAnimationGoal(Goal goal) {
            for (Class<?> type = goal.getClass(); type != null; type = type.getSuperclass()) {
                if (GOAL_PACKAGE.equals(type.getPackageName())) {
                    return true;
                }
            }
            return false;
        }

        private void tick() {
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
            if (active.canContinueToUse()) {
                active.tick();
            } else {
                stop();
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

    private static double distanceToTarget(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        return target == null ? 0.0D : ctx.host().distanceTo(target) - target.getBbWidth() * 0.5D;
    }

    private static Vec3 flatLook(AbilityContext ctx) {
        return Vec3.directionFromRotation(0.0F, ctx.player().getYRot());
    }

    /** Середина цілі натискання або точка, куди дивиться гравець. */
    private static Vec3 aim(AbilityContext ctx) {
        return AbilityEffects.targetValid(ctx) ? ctx.target().getBoundingBox().getCenter()
                : AbilityEffects.lookPoint(ctx, 32.0D);
    }

    /** Одержимим тілом рухає гравець, тож швидкість задаємо йому. */
    private static void push(AbilityContext ctx, Vec3 motion) {
        ServerPlayer player = ctx.player();
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        player.fallDistance = 0.0F;
        ctx.host().fallDistance = 0.0F;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Nullable
    private static EntityType<?> type(String path) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id(path)).orElse(null);
    }

    private static void sound(LivingEntity host, String path) {
        BuiltInRegistries.SOUND_EVENT.getOptional(id(path)).ifPresent(event -> AbilityEffects.playSound(host, event));
    }
}
