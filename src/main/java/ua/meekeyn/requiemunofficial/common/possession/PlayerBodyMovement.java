package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.phys.Vec3;
import ua.meekeyn.requiemunofficial.common.util.ModTags;
import ua.meekeyn.requiemunofficial.mixin.LivingEntityAccessor;

/** Видові параметри застосовуються до фізичного гравця перед єдиним vanilla travel. */
public final class PlayerBodyMovement {
    private static final double DASH_SPEED = 0.5D;
    private static final double DASH_DRAG = 0.87D;

    /** Два натискання стрибка швидше за це вимикають політ. */
    private static final int DOUBLE_PRESS_TICKS = 7;
    /** Натискання одразу після землі — це звичайний стрибок, а не зліт (вхід на сервері трохи запізнюється). */
    private static final int LEFT_GROUND_TICKS = 3;
    private static final String FLIGHT_ON = "RequiemFlightOn";
    private static final String JUMP_DOWN = "RequiemJumpDown";
    private static final String GROUND_TICK = "RequiemGroundTick";
    private static final String PRESS_TICK = "RequiemJumpPressTick";
    private static final String CLIENT_STEP = "RequiemExtendedClientBodyStep";

    private PlayerBodyMovement() { }

    /** Чи летить зараз гравець у тілі, яке вміє літати. */
    public static boolean isFlying(Player player) {
        return player.getPersistentData().getBoolean(FLIGHT_ON);
    }

    /**
     * Крилате тіло ходить і падає за звичайною фізикою. Політ вмикає повторне натискання стрибка в повітрі,
     * вимикають приземлення, вода або подвійне натискання.
     */
    private static boolean toggleFlight(Player player, boolean jump) {
        var state = player.getPersistentData();
        int now = player.tickCount;
        boolean flying = state.getBoolean(FLIGHT_ON);
        if (player.onGround()) {
            state.putInt(GROUND_TICK, now);
            flying = false;
        }
        if (jump && !state.getBoolean(JUMP_DOWN) && !player.onGround()
                && Math.abs(now - state.getInt(GROUND_TICK)) > LEFT_GROUND_TICKS) {
            if (!flying) {
                flying = true;
                state.putInt(PRESS_TICK, now);
            } else if (Math.abs(now - state.getInt(PRESS_TICK)) <= DOUBLE_PRESS_TICKS) {
                flying = false;
            } else {
                state.putInt(PRESS_TICK, now);
            }
        }
        if (player.isInWater() || player.isInLava()) {
            flying = false;
        }
        state.putBoolean(JUMP_DOWN, jump);
        state.putBoolean(FLIGHT_ON, flying);
        return flying;
    }

    /** Крок тіла: як у самого моба, а великі тіла піднімаються на блок, як кінь. */
    private static float stepHeight(LivingEntity host) {
        return Math.max(Math.max(StepHeight.get(host), 0.6F), host.getBbHeight() >= 2.0F ? 1.0F : 0.0F);
    }

    public static LivingEntity host(Player player) {
        LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(player);
        return PossessionManager.usesExtendedPlayerBody(host) ? host : null;
    }

    /** Атрибут 0,1 дає гравцеві на землі приблизно 0,216 блока за тік. */
    private static final double ATTRIBUTE_TO_VELOCITY = 2.16D;
    /** Приблизна швидкість креативного польоту: тіло не повинно сповільнювати креатив. */
    private static final double CREATIVE_FLIGHT_VELOCITY = 0.55D;

    private static boolean isIceAndFireDragon(LivingEntity host) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
        return id.getNamespace().equals("iceandfire") && id.getPath().endsWith("_dragon");
    }

    public static boolean usesGroundMoveControl(LivingEntity host) {
        if (!(host instanceof net.minecraft.world.entity.Mob mob)
                || !PossessionManager.usesExtendedPlayerBody(host)
                || host.getType().is(ModTags.HUMANOID_ZOMBIES)
                || mob.getMoveControl().getClass() != net.minecraft.world.entity.ai.control.MoveControl.class
                || host.getType().is(ModTags.IMMOVABLE)
                // Швидкість модового тіла вже обрахована в шкалі гравця: тут вона піднеслася б до квадрата.
                || PossessionManager.isModdedBody(host)) return false;
        var profile = EntityMobilityManager.get(host);
        return !profile.canFly()
                && profile.walkMode() == EntityMobilityManager.WalkMode.NORMAL
                && profile.landedSpeedModifier() == 0;
    }

    public static void prepareStep(Player player) {
        LivingEntity host = host(player);
        var state = player.getPersistentData();
        String active = "RequiemExtendedClientBody";
        if (player.level().isClientSide()) {
            if (host == null && state.contains(active)) {
                player.noPhysics = state.getBoolean(active + "NoPhysics");
                player.setNoGravity(state.getBoolean(active + "NoGravity"));
                state.remove(active);
                if (state.contains(CLIENT_STEP)) {
                    StepHeight.set(player, state.getFloat(CLIENT_STEP));
                    state.remove(CLIENT_STEP);
                }
                state.remove(FLIGHT_ON);
                state.remove(active + "NoPhysics");
                state.remove(active + "NoGravity");
                player.refreshDimensions();
            } else if (host != null && !state.contains(active)) {
                state.putBoolean(active, true);
                state.putFloat(CLIENT_STEP, StepHeight.get(player));
                state.putBoolean(active + "NoPhysics", player.noPhysics);
                state.putBoolean(active + "NoGravity", player.isNoGravity());
                player.refreshDimensions();
            }
        }
        if (host == null) {
            state.remove(FLIGHT_ON);
            return;
        }
        if (StepHeight.get(player) != stepHeight(host)) {
            StepHeight.set(player, stepHeight(host));
        }
        var dimensions = host.getDimensions(player.getPose());
        if (player.getBbWidth() != dimensions.width || player.getBbHeight() != dimensions.height) {
            player.refreshDimensions();
        }
        var profile = EntityMobilityManager.get(host);
        boolean jump = ((LivingEntityAccessor) player).requiemunofficial$isJumping();
        boolean shift = player.isShiftKeyDown();
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer && (profile.canFly() || profile.canSwim())) {
            float vertical = PossessionManager.playerBodyVerticalInput(serverPlayer);
            jump = vertical > 0;
            shift = vertical < 0;
        }
        boolean swim = (player.isInWater() || player.isInLava()) && profile.canSwim();
        boolean fly = !player.isInWater() && !player.isInLava() && (profile.forcesFlight()
                || profile.canFly() && toggleFlight(player, jump));
        boolean anchored = host.getType().is(ModTags.IMMOVABLE);
        player.noPhysics = profile.phasesThroughWalls();
        player.setNoGravity(fly || anchored || swim);
        player.yya = (fly || swim) && jump != shift
                ? (jump ? 1.0F : -1.0F) : 0.0F;
        if (fly || swim || anchored) {
            player.setJumping(false);
        } else if (profile.walkMode() == EntityMobilityManager.WalkMode.JUMPY
                && player.onGround() && Math.abs(player.xxa) + Math.abs(player.zza) > 0.0F) {
            player.setJumping(true);
        }
        // Крилате тіло падає з повною гравітацією, але висота йому не шкодить.
        if (profile.canFly()) player.fallDistance = 0;
        if (fly && host instanceof Bat bat) bat.setResting(false);
        PossessionMovementController.updateFlightState(host, profile, fly);
    }

    public static Vec3 prepareTravel(Player player, Vec3 input) {
        LivingEntity host = host(player);
        if (host == null || player.getAbilities().flying) return input;
        var profile = EntityMobilityManager.get(host);
        if (host.getType().is(ModTags.IMMOVABLE)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.setNoGravity(true);
            return Vec3.ZERO;
        }
        boolean fluid = player.isInWater() || player.isInLava();
        if (!fluid && !player.getAbilities().flying && usesGroundMoveControl(host)) {
            // Mob.setSpeed feeds both acceleration and input; keep vanilla input normalization and air control.
            player.setSpeed((float) player.getAttributeValue(Attributes.MOVEMENT_SPEED));
            double length = input.horizontalDistance();
            return input.scale(player.getSpeed() * (length > 0.98F ? 0.98F / length : 1.0D));
        }
        boolean swim = fluid && profile.canSwim();
        boolean fly = !fluid && player.isNoGravity() && profile.canFly();
        double modifier = fluid ? profile.waterSpeedModifier()
                : player.onGround() ? profile.landedSpeedModifier() : 0.0D;
        double multiplier = Math.max(0.05D, 1.0D + modifier + (fly ? profile.flightSpeedModifier() : 0.0D));
        if (fly || swim) {
            // Нахил камери ванільного плавця не додає друге вертикальне керування.
            player.setSwimming(false);
            Vec3 requested = new Vec3(input.x, player.yya, input.z);
            if (requested.lengthSqr() > 1.0D) requested = requested.normalize();
            double speed = Math.max(0.02D, player.getAttributeValue(Attributes.MOVEMENT_SPEED)) * multiplier;
            // Тут швидкість іде прямо у вектор руху, а не в розгін, як на землі. Драконів налаштовано профілем.
            if (PossessionManager.isModdedBody(host) && !isIceAndFireDragon(host)) {
                speed *= ATTRIBUTE_TO_VELOCITY;
                if (player.getAbilities().flying && player.isCreative()) {
                    speed = Math.max(speed, CREATIVE_FLIGHT_VELOCITY);
                }
            }
            double yaw = Math.toRadians(player.getYRot());
            Vec3 current = player.getDeltaMovement();
            double inertia = Math.max(0.0D, Math.min(1.0D, profile.inertia()));
            // Ривок здібності швидший за власний хід тіла: його не гасять ні натиснута клавіша, ні інерція виду.
            if (current.horizontalDistance() > Math.max(DASH_SPEED, speed * 1.25D)) {
                player.setDeltaMovement(current.scale(Math.max(inertia, DASH_DRAG)));
                player.fallDistance = 0;
                return Vec3.ZERO;
            }
            boolean horizontal = Math.abs(input.x) + Math.abs(input.z) > 1.0E-5D;
            double y = player.yya != 0 ? requested.y * speed : current.y * inertia;
            if (profile.swimMode() == EntityMobilityManager.MobilityMode.FLOATING && player.yya == 0 && fluid) {
                y = Math.max(y, 0.04D);
            }
            player.setDeltaMovement(horizontal ? (requested.x * Math.cos(yaw) - requested.z * Math.sin(yaw)) * speed : current.x * inertia,
                    y, horizontal ? (requested.z * Math.cos(yaw) + requested.x * Math.sin(yaw)) * speed : current.z * inertia);
            player.fallDistance = 0;
            return Vec3.ZERO;
        }
        Vec3 current = player.getDeltaMovement();
        if (fluid && profile.swimMode() == EntityMobilityManager.MobilityMode.SINKING) {
            player.setDeltaMovement(current.x, Math.min(current.y, -Math.max(0.02D, profile.gravity())), current.z);
        } else if (!player.onGround() && current.y < 0 && profile.fallSpeedModifier() > 0 && !profile.canFly()) {
            player.setDeltaMovement(current.x, current.y * Math.max(0, 1 - profile.fallSpeedModifier()), current.z);
            player.fallDistance = 0;
        } else if (profile.flopsOnLand() && !fluid && player.onGround()) {
            player.setDeltaMovement(current.x, Math.max(current.y, input.horizontalDistanceSqr() > 0 ? 0.18D : 0.08D), current.z);
        }
        return input.multiply(multiplier, 1, multiplier);
    }

    public static float jumpPower(Player player, float original) {
        LivingEntity host = host(player);
        return host == null ? original : original * (float) (PossessionManager.jumpPower(host, EntityMobilityManager.get(host)) / 0.42D);
    }

    public static void afterJump(Player player) {
        LivingEntity host = host(player);
        if (host instanceof Rabbit rabbit) rabbit.startJumping();
    }

    public static boolean climbs(Player player) {
        LivingEntity host = host(player);
        return host != null && EntityMobilityManager.get(host).climbsWalls() && player.horizontalCollision;
    }

    public static void syncAnimation(Player player, LivingEntity host) {
        if (!PossessionManager.usesExtendedPlayerBody(host)) return;
        if (host instanceof Squid squid) {
            Vec3 velocity = player.getDeltaMovement();
            squid.setMovementVector((float) velocity.x, (float) velocity.y, (float) velocity.z);
        }
    }
}
