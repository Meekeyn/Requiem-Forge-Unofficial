package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.Pufferfish;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.event.PossessionAttemptEvent;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig;
import ua.meekeyn.requiemunofficial.common.hook.ApiEvents;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulLifecycleManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulState;
import ua.meekeyn.requiemunofficial.common.soul.VagrantRules;
import ua.meekeyn.requiemunofficial.common.soul.VagrantEvents;
import ua.meekeyn.requiemunofficial.common.soul.EntitySoulManager;
import ua.meekeyn.requiemunofficial.common.soul.PlayerSoulEvents;
import ua.meekeyn.requiemunofficial.common.util.ModTags;
import ua.meekeyn.requiemunofficial.common.entity.PlayerShellEntity;
import ua.meekeyn.requiemunofficial.common.effect.AttritionMobEffect;
import ua.meekeyn.requiemunofficial.common.effect.PenanceMobEffect;
import ua.meekeyn.requiemunofficial.common.init.ModDamageSources;
import ua.meekeyn.requiemunofficial.common.init.ModEffects;
import ua.meekeyn.requiemunofficial.common.init.ModGameRules;
import ua.meekeyn.requiemunofficial.common.network.PossessionActionPacket;
import ua.meekeyn.requiemunofficial.common.network.PossessionInputPacket;
import ua.meekeyn.requiemunofficial.common.network.PossessionFxPacket;
import ua.meekeyn.requiemunofficial.common.network.PossessionNameTagPacket;
import ua.meekeyn.requiemunofficial.common.network.PossessionTargetHintPacket;
import ua.meekeyn.requiemunofficial.common.network.VagrantSenseTargetsPacket;
import ua.meekeyn.requiemunofficial.common.network.ModNetwork;
import ua.meekeyn.requiemunofficial.common.remnant.DroppedVesselTracker;
import ua.meekeyn.requiemunofficial.common.advancement.ModCriteria;
import ua.meekeyn.requiemunofficial.common.ritual.DeathResurrectionManager;
import ua.meekeyn.requiemunofficial.mixin.GuardianAccessor;
import ua.meekeyn.requiemunofficial.mixin.LivingEntityAccessor;
import ua.meekeyn.requiemunofficial.mixin.ShulkerAccessor;
import ua.meekeyn.requiemunofficial.mixin.WalkAnimationStateAccessor;
import ua.meekeyn.requiemunofficial.mixin.BlazeAccessor;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;

@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class PossessionManager {

    private static final String ORIGINAL_NO_AI = "RequiemOriginalNoAi";
    private static final String ORIGINAL_NO_GRAVITY = "RequiemOriginalNoGravity";
    private static final String ORIGINAL_NO_PHYSICS = "RequiemOriginalNoPhysics";
    private static final String ORIGINAL_MAX_UP_STEP = "RequiemOriginalMaxUpStep";
    private static final String POSSESSED = "RequiemPossessed";
    private static final String POSSESSOR = "RequiemPossessor";
    private static final double SPECIAL_MOBILITY_CONTROL_SCALE = 0.4D;
    private static final double HUMANOID_PLAYER_BODY_SPEED_SCALE = 0.4D;
    private static final float MIN_POSSESSED_STEP_HEIGHT = 0.6F;
    private static final String NEXT_ATTACK_TIME = "RequiemNextHostAttack";
    private static final String NEXT_INTERACT_TIME = "RequiemNextHostInteract";
    private static final String HAD_CUSTOM_NAME = "RequiemHadCustomName";
    private static final String ORIGINAL_CUSTOM_NAME = "RequiemOriginalCustomName";
    private static final String ORIGINAL_CUSTOM_NAME_VISIBLE = "RequiemOriginalCustomNameVisible";
    private static final String ORIGINAL_PLAYER_FOOD = "RequiemOriginalPlayerFood";
    private static final String HOST_FOOD = "RequiemPossessedFood";
    private static final String ORIGINAL_PLAYER_NO_PHYSICS = "RequiemOriginalPlayerNoPhysics";
    private static final String ORIGINAL_PLAYER_NO_GRAVITY = "RequiemOriginalPlayerNoGravity";
    private static final String ORIGINAL_PLAYER_MAYFLY = "RequiemOriginalPlayerMayfly";
    private static final String ORIGINAL_PLAYER_FLYING = "RequiemOriginalPlayerFlying";
    private static final String BETA16_PLAYER_BODY = "RequiemBeta16PlayerBody";
    private static final String ORIGINAL_PLAYER_MAX_UP_STEP = "RequiemOriginalPlayerMaxUpStep";
    private static final String STORED_DISCONNECT_HOST = "RequiemStoredDisconnectHost";
    private static final String STORED_DISCONNECT_HOST_TYPE = "Type";
    private static final String STORED_DISCONNECT_HOST_DIMENSION = "Dimension";
    private static final String STORED_DISCONNECT_HOST_ENTITY = "Entity";
    private static final String ORIGINAL_PLAYER_FLIGHT_CREATIVE = "RequiemOriginalPlayerFlightCreative";
    private static final String LAST_POSSESSOR = "RequiemLastPossessor";
    // Released bodies that may hang in mid-air (NoAI shells etc.): manual gravity until they land.
    private static final Map<UUID, FallAssist> FALL_ASSISTS = new HashMap<>();
    private static final int FALL_ASSIST_MAX_TICKS = 1200;

    private static final class FallAssist {
        final LivingEntity host;
        int ticksLeft = FALL_ASSIST_MAX_TICKS;
        double lastY = Double.NaN;
        double velocityY;

        FallAssist(LivingEntity host) {
            this.host = host;
        }
    }
    private static final String PROVOKED_BY_POSSESSED_HOST = "RequiemProvokedByPossessedHost";
    private static final String PROVOKED_BY_POSSESSED_HOST_UNTIL = "RequiemProvokedByPossessedHostUntil";
    private static final String GUARDIAN_BEAM_TARGET = "RequiemGuardianBeamTarget";
    private static final String GUARDIAN_BEAM_END_TIME = "RequiemGuardianBeamEndTime";
    private static final String BLAZE_ATTACK_STEP = "RequiemBlazeAttackStep";
    private static final String BLAZE_ATTACK_TIME = "RequiemBlazeAttackTime";
    private static final String BLAZE_ATTACK_TARGET = "RequiemBlazeAttackTarget";
    private static final String BLAZE_ATTACK_FORWARD = "RequiemBlazeAttackForward";
    private static final String AXOLOTL_PLAYING_DEAD_END_TIME = "RequiemAxolotlPlayingDeadEndTime";
    private static final int POSSESSION_RANGE = 5;
    private static final double VAGRANT_SENSE_RANGE = 64.0D;
    private static final int POSSESSION_DELAY_TICKS = 8;
    private static final int GUARDIAN_BEAM_WARMUP_TICKS = 40;
    private static final int AXOLOTL_PLAYING_DEAD_TICKS = 200;
    private static final int POSSESSED_HOST_PROVOKE_TICKS = 20 * 30;
    private static final int RELEASE_INPUT_GRACE_TICKS = 10;
    // Після виходу з тіла-носія повторне V (подвійне натискання) не повинне одразу розколоти
    // власне тіло гравця.
    private static final int OWN_BODY_SPLIT_AFTER_RELEASE_GUARD_TICKS = 10;
    private static final Map<UUID, Long> LAST_HOST_RELEASE_AT = new HashMap<>();
    private static final int MODDED_ATTACK_TICKS = 30;
    private static final Map<UUID, HeldTarget> HELD_TARGETS = new HashMap<>();
    /** Тіло після входу може з'явитися лише коли довантажиться його чанк: не викидаємо душу одразу. */
    private static final Map<UUID, Integer> RECONNECT_HOST_GRACE = new HashMap<>();
    private static final int RECONNECT_HOST_GRACE_TICKS = 100;
    private static final net.minecraft.resources.ResourceLocation AXOLOTL_PLAYING_DEAD_SLOWDOWN = ua.meekeyn.requiemunofficial.common.util.ModIds.id("axolotl_playing_dead_slowdown");
    private static final net.minecraft.resources.ResourceLocation BETA16_PLAYER_SPEED_MODIFIER = ua.meekeyn.requiemunofficial.common.util.ModIds.id("beta16_player_speed");
    // Vanilla Witch "Drinking speed penalty" (-0.25 ADDITION); must never reach the Player Body.
    private static final net.minecraft.resources.ResourceLocation WITCH_DRINKING_SPEED_MODIFIER = net.minecraft.resources.ResourceLocation.withDefaultNamespace("drinking");
    // Ridden spider walk pace: the same humanoid Player Body scale used on foot, applied to the
    // spider's own (non-sprint) movement speed, i.e. 0.3 * 0.4.
    private static final double RIDDEN_SPIDER_WALK_SPEED_SCALE = HUMANOID_PLAYER_BODY_SPEED_SCALE;
    private static final double POSSESSOR_RESYNC_DISTANCE_SQR = 64.0D;
    private static final Map<UUID, PendingPossession> PENDING_POSSESSIONS = new HashMap<>();
    private static final Map<UUID, ServerPlayer> ACTIVE_POSSESSORS = new HashMap<>();
    private static final Map<UUID, PossessionInput> POSSESSION_INPUTS = new HashMap<>();
    private static final Map<UUID, Boolean> POSSESSION_TARGET_HINTS = new HashMap<>();
    private static final Map<UUID, List<Integer>> VAGRANT_SENSE_TARGETS = new HashMap<>();
    private static final Map<UUID, Long> POSSESSION_STARTED_AT = new HashMap<>();
    private static final Map<UUID, Boolean> POSSESSED_RIDING_STATE = new HashMap<>();
    // Скільки ще кроків ШІ (aiStep) павук утримує керування після погоні/втечі. Запис
    // прибирається, коли лічильник вичерпано, при злізанні, виході з тіла та вивантаженні павука.
    private static final Map<UUID, Integer> SPIDER_AI_HOLD = new HashMap<>();
    private static final int SPIDER_CONTROL_RETURN_TICKS = 6;
    // MoveControl транспорту може стерти ввід між підготовкою та travel.
    private static final Map<UUID, RiddenDrive> RIDDEN_VEHICLE_DRIVE = new HashMap<>();
    /**
     * Гравці, яким ми самі наклали нічний зір від тіла господаря. Видаляємо його лише
     * при виході з захоплення і лише якщо воно наше — щоб не чіпати незалежний нічний
     * зір (зілля/маяк), який гравець міг отримати самостійно. Тримаємо вище порога
     * пульсації {@code getNightVisionScale} (200 тиків), щоб яскравість не мерехтіла.
     */
    private static final Set<UUID> HOST_NIGHT_VISION_OWNED = new HashSet<>();
    private static final int HOST_NIGHT_VISION_DURATION = 260;
    private static final Set<String> ALEX_NIGHT_EYED = Set.of(
            "centipede_head",
            "cockroach",
            "dropbear",
            "endergrade",
            "enderiophage",
            "farseer",
            "froststalker",
            "murmur",
            "raccoon",
            "rattlesnake",
            "skreecher",
            "soul_vulture",
            "spectre",
            "tarantula_hawk",
            "underminer",
            "void_worm",
            "warped_mosco",
            "warped_toad"
    );
    private static final Set<String> ALEX_AQUATIC = Set.of(
            "alligator_snapping_turtle",
            "anaconda",
            "blobfish",
            "bone_serpent",
            "cachalot_whale",
            "caiman",
            "catfish",
            "comb_jelly",
            "cosmic_cod",
            "crocodile",
            "devils_hole_pupfish",
            "flying_fish",
            "frilled_shark",
            "giant_squid",
            "hammerhead_shark",
            "laviathan",
            "lobster",
            "mantis_shrimp",
            "mimic_octopus",
            "mudskipper",
            "orca",
            "platypus",
            "sea_bear",
            "seal",
            "skelewag",
            "stradpole",
            "terrapin",
            "triops",
            "warped_toad"
    );
    private static final Set<String> ALEX_WATER_BREATHERS = Set.of(
            "blobfish",
            "catfish",
            "comb_jelly",
            "cosmic_cod",
            "devils_hole_pupfish",
            "flying_fish",
            "frilled_shark",
            "giant_squid",
            "hammerhead_shark",
            "lobster",
            "mantis_shrimp",
            "mimic_octopus",
            "skelewag",
            "triops"
    );
    private static final Set<String> ALEX_AIR_BREATHING_AQUATIC = Set.of(
            "alligator_snapping_turtle",
            "anaconda",
            "cachalot_whale",
            "caiman",
            "crocodile",
            "orca",
            "platypus",
            "sea_bear",
            "seal",
            "terrapin"
    );
    private static final Set<String> ALEX_FIREPROOF = Set.of(
            "bone_serpent",
            "laviathan",
            "straddler",
            "stradpole",
            "sunbird"
    );
    private static final Set<String> ALEX_WATER_HURT = Set.of(
            "bone_serpent",
            "laviathan",
            "straddler",
            "stradpole",
            "sunbird"
    );
    private static final Set<String> ALEX_LONG_REACH = Set.of(
            "bone_serpent",
            "cachalot_whale",
            "crocodile",
            "elephant",
            "giant_squid",
            "laviathan",
            "orca",
            "rhinoceros",
            "straddler",
            "void_worm"
    );
    private static final Set<String> ALEX_POISON_ATTACKERS = Set.of(
            "centipede_head",
            "komodo_dragon",
            "rattlesnake",
            "tarantula_hawk",
            "warped_toad"
    );
    private static final Set<String> ALEX_HEAVY_ATTACKERS = Set.of(
            "bison",
            "bunfungus",
            "elephant",
            "gorilla",
            "grizzly_bear",
            "kangaroo",
            "laviathan",
            "mantis_shrimp",
            "moose",
            "rhinoceros",
            "rocky_roller",
            "sea_bear",
            "tiger",
            "tusklin",
            "void_worm",
            "warped_mosco"
    );
    private static final Set<String> ALEX_SLOWING_ATTACKERS = Set.of(
            "alligator_snapping_turtle",
            "anaconda",
            "crocodile",
            "froststalker",
            "giant_squid",
            "mimic_octopus",
            "skreecher"
    );
    private static final Set<String> ALEX_CHARGING_ATTACKERS = Set.of(
            "bison",
            "elephant",
            "gazelle",
            "moose",
            "rhinoceros",
            "tusklin"
    );
    private static final Set<String> ALEX_TELEPORTERS = Set.of(
            "cosmaw",
            "endergrade",
            "enderiophage",
            "spectre"
    );

    private PossessionManager() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()
                || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()
                || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }

        if (SoulManager.getState(player) != SoulState.VAGRANT) {
            return;
        }
        if (SoulManager.getPossessedEntityId(player) != null) {
            return;
        }
        if (target instanceof net.minecraft.world.item.trading.Merchant
                && !canPossess(player, target)) {
            return;
        }
        if (player.getAbilities().instabuild) {
            InteractionResult itemResult = tryCreativeItemEntityInteraction(player, target, event.getHand());
            if (itemResult != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(itemResult);
                return;
            }
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.CONSUME);
        beginPossessionAttempt(player, target, true);
    }

    private static InteractionResult tryCreativeItemEntityInteraction(ServerPlayer player,
                                                                      LivingEntity target,
                                                                      InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) {
            return InteractionResult.PASS;
        }
        // У creative-привида предмет має першу спробу, інакше possession перехопить чужі item interactions.
        InteractionResult result = stack.interactLivingEntity(player, target, hand);
        return result;
    }

    public static boolean beginPossessionAttemptForTest(ServerPlayer player, LivingEntity target) {
        return beginPossessionAttempt(player, target, false);
    }

    private static boolean beginPossessionAttempt(ServerPlayer player, LivingEntity target, boolean feedback) {
        if (target instanceof PlayerShellEntity shell
                && SoulLifecycleManager.canReclaimShell(player, shell)) {
            return allowsPossession(player, shell, PossessionAttemptEvent.Phase.COMPLETE)
                    && SoulLifecycleManager.tryReclaimShell(player, shell);
        }

        Component failure = possessionFailureMessage(player, target);
        if (failure != null) {
            sendSystemMessage(player, failure);
            return false;
        }
        if (!allowsPossession(player, target, PossessionAttemptEvent.Phase.START)) {
            return false;
        }

        long completeTime = player.level().getGameTime() + POSSESSION_DELAY_TICKS;
        PENDING_POSSESSIONS.put(player.getUUID(), new PendingPossession(target.getUUID(), completeTime));
        // beta.16 VagrantPossessAbility#run: звук спроби вселення чути всім поряд, крім самого гравця.
        target.level().playSound(player, target.getX(), target.getY(), target.getZ(),
                ua.meekeyn.requiemunofficial.common.init.ModSounds.EFFECT_POSSESSION_ATTEMPT.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 2.0F, 0.6F);
        if (feedback) {
            player.level().playSound(
                    null,
                    target.blockPosition(),
                    SoundEvents.SOUL_ESCAPE.value(),
                    SoundSource.PLAYERS,
                    1.4F,
                    0.6F
            );
            ModNetwork.sendToConnectedPlayer(
                    player,
                    new PossessionFxPacket(PossessionFxPacket.Phase.START, target.getId())
            );
        }
        return true;
    }

    /** Подія API: доповнення може заборонити вселення (наприклад, спійманому привиду). */
    private static boolean allowsPossession(ServerPlayer player,
                                            LivingEntity target,
                                            PossessionAttemptEvent.Phase phase) {
        PossessionAttemptEvent event = ApiEvents.possessionAttempt(player, target, phase);
        if (event.isCanceled()) {
            if (event.getMessage() != null) {
                sendSystemMessage(player, event.getMessage());
            }
            return false;
        }
        return true;
    }

    /**
     * Перевіряє тіло і публікує подію API ще до незворотних змін (смерть remnant, тотем), коли гравець
     * поки не є привидом. Після true вселення завершує {@link #tryPossessApproved}, без другої події.
     */
    public static boolean approvePossession(ServerPlayer player, LivingEntity target) {
        Component failure = possessionTargetFailure(player, target);
        if (failure != null) {
            sendSystemMessage(player, failure);
            return false;
        }
        return allowsPossession(player, target, PossessionAttemptEvent.Phase.COMPLETE)
                && possessionTargetFailure(player, target) == null;
    }

    public static boolean tryPossessApproved(ServerPlayer player, LivingEntity target) {
        return tryPossess(player, target, true);
    }

    public static boolean tryPossess(ServerPlayer player, LivingEntity target) {
        return tryPossess(player, target, false);
    }

    private static boolean tryPossess(ServerPlayer player, LivingEntity target, boolean approved) {
        PENDING_POSSESSIONS.remove(player.getUUID());
        if (target instanceof PlayerShellEntity shell
                && SoulLifecycleManager.canReclaimShell(player, shell)) {
            return allowsPossession(player, shell, PossessionAttemptEvent.Phase.COMPLETE)
                    && SoulLifecycleManager.tryReclaimShell(player, shell);
        }

        Component failure = possessionFailureMessage(player, target);
        if (failure != null) {
            sendSystemMessage(player, failure);
            return false;
        }
        // Слухач події міг змінити стан гравця чи тіла, тому умови перевіряються ще раз.
        if (!approved && (!allowsPossession(player, target, PossessionAttemptEvent.Phase.COMPLETE)
                || !canPossess(player, target))) {
            return false;
        }

        // A successful restoreHost always removes the ORIGINAL_* keys. If they are still present,
        // a previous possession of this body was never restored (crash, unloaded host...) and the
        // body still carries the proxy state (NoAI/NoGravity/noPhysics = true): keep the real
        // originals instead of capturing the broken proxy state as "original".
        if (target instanceof Mob mob) {
            if (!target.getPersistentData().contains(ORIGINAL_NO_AI, Tag.TAG_BYTE)) {
                target.getPersistentData().putBoolean(ORIGINAL_NO_AI, mob.isNoAi());
            }
            mob.setNoAi(false);
            mob.setPersistenceRequired();
        }
        if (!target.getPersistentData().contains(ORIGINAL_NO_GRAVITY, Tag.TAG_BYTE)) {
            target.getPersistentData().putBoolean(ORIGINAL_NO_GRAVITY, target.isNoGravity());
        }
        EntityMobilityManager.MobilityProfile initialMobility = EntityMobilityManager.get(target);
        if (initialMobility != EntityMobilityManager.MobilityProfile.DEFAULT) {
            target.setNoGravity(initialMobility.forcesFlight());
        }
        if (!target.getPersistentData().contains(ORIGINAL_NO_PHYSICS, Tag.TAG_BYTE)) {
            target.getPersistentData().putBoolean(ORIGINAL_NO_PHYSICS, target.noPhysics);
        }
        if (initialMobility != EntityMobilityManager.MobilityProfile.DEFAULT) {
            target.noPhysics = initialMobility.phasesThroughWalls();
        }
        applyPossessedStepHeight(target);

        target.getPersistentData().putBoolean(POSSESSED, true);
        target.getPersistentData().putUUID(POSSESSOR, player.getUUID());
        PossessionInventoryManager.onPossessionStarted(player, target);
        applyHostFoodData(player, target);
        applyPossessorName(player, target);
        if (usesBeta16PlayerBody(target)) {
            startBeta16PlayerBodyPossession(player, target);
        } else {
            suppressPossessorBody(player);
            syncPossessorToHost(player, target, true);
        }
        syncPossessorNameTag(player, target);
        SoulManager.setPossessedEntity(player, target.getUUID());
        rememberExistingHostility(target);
        ACTIVE_POSSESSORS.put(player.getUUID(), player);
        POSSESSION_STARTED_AT.put(player.getUUID(), player.level().getGameTime());
        ModNetwork.sendToConnectedPlayer(
                player,
                new PossessionFxPacket(PossessionFxPacket.Phase.ACK, target.getId())
        );
        ModCriteria.PLAYER_POSSESSED_ENTITY.trigger(player, target);
        // beta.16 LootingPossessedData#giftFirstPossessionLoot (requiem/possession/<entity>).
        ua.meekeyn.requiemunofficial.common.loot.PossessionLootManager.giftFirstPossessionLoot(player, target);
        ApiEvents.possessionStarted(player, target, false);
        return true;
    }

    public static boolean transferPossession(ServerPlayer player,
                                             LivingEntity source,
                                             LivingEntity replacement) {
        if (!player.getUUID().equals(getPossessor(source))
                || !source.getUUID().equals(SoulManager.getPossessedEntityId(player))
                || !replacement.isAlive()) {
            return false;
        }

        restoreHost(source);
        replacement.setCustomName(source.getCustomName());
        replacement.setCustomNameVisible(source.isCustomNameVisible());
        replacement.setNoGravity(source.isNoGravity());
        if (replacement instanceof Mob replacementMob && source instanceof Mob sourceMob) {
            replacementMob.setNoAi(sourceMob.isNoAi());
        }
        replacement.getPersistentData().putBoolean(
                ORIGINAL_NO_GRAVITY,
                replacement.isNoGravity()
        );
        if (replacement instanceof Mob mob) {
            replacement.getPersistentData().putBoolean(ORIGINAL_NO_AI, mob.isNoAi());
            mob.setNoAi(false);
            mob.setPersistenceRequired();
        }
        if (EntityMobilityManager.get(replacement.getType()).forcesFlight()) {
            replacement.setNoGravity(true);
        } else {
            replacement.setNoGravity(false);
        }
        replacement.getPersistentData().putBoolean(ORIGINAL_NO_PHYSICS, replacement.noPhysics);
        replacement.noPhysics = EntityMobilityManager.get(replacement.getType()).phasesThroughWalls();
        applyPossessedStepHeight(replacement);
        replacement.getPersistentData().putBoolean(POSSESSED, true);
        replacement.getPersistentData().putUUID(POSSESSOR, player.getUUID());
        // beta.16 copyFrom: нове тіло успадковує previously_possessed — подарунковий лут не видається.
        ua.meekeyn.requiemunofficial.common.loot.PossessionLootManager.markPreviouslyPossessed(replacement);
        applyHostFoodData(player, replacement);
        applyPossessorName(player, replacement);

        SoulManager.setPossessedEntity(player, replacement.getUUID());
        ACTIVE_POSSESSORS.put(player.getUUID(), player);
        POSSESSION_STARTED_AT.put(player.getUUID(), player.level().getGameTime());
        if (usesBeta16PlayerBody(replacement)) {
            startBeta16PlayerBodyPossession(player, replacement);
        } else {
            suppressPossessorBody(player);
            syncPossessorToHost(player, replacement, true);
        }
        syncPossessorNameTag(player, replacement);
        ApiEvents.possessionEnded(player, source, true);
        ApiEvents.possessionStarted(player, replacement, true);
        return true;
    }

    public static UUID getPossessorId(LivingEntity host) {
        return getPossessor(host);
    }

    public static boolean isPossessing(net.minecraft.world.entity.player.Player player) {
        return SoulManager.getPossessedEntityId(player) != null;
    }

    public static boolean isBeta16HostForPlayer(Player player, Entity entity) {
        if (!(entity instanceof LivingEntity host) || player == null || !usesBeta16PlayerBody(host)) {
            return false;
        }
        UUID possessedId = SoulManager.getPossessedEntityId(player);
        return possessedId != null
                && possessedId.equals(host.getUUID())
                && player.level().dimension().equals(host.level().dimension());
    }

    public static boolean isPossessorHostCollisionPair(Entity first, Entity second) {
        if (first instanceof Player player && isOwnBody(player, second)) {
            return true;
        }
        return second instanceof Player player && isOwnBody(player, first);
    }

    /** Тіло гравця або його окремий сегмент (хробак порожнечі, багатоніжка): вони не штовхають власника. */
    private static boolean isOwnBody(Player player, Entity entity) {
        if (isBeta16HostForPlayer(player, entity)) {
            return true;
        }
        // Окремі сегменти є лише в модів; перевірка дешева, бо викликається на кожне зіткнення.
        if (!(entity instanceof LivingEntity part) || SoulManager.getPossessedEntityId(player) == null
                || "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace())) {
            return false;
        }
        LivingEntity host = player instanceof ServerPlayer serverPlayer
                ? findPossessedHost(serverPlayer) : getBeta16PlayerBodyHost(player);
        return host != null && usesBeta16PlayerBody(host) && PossessionAbilityManager.isSameBody(host, part);
    }

    public static LivingEntity findPossessedHost(ServerPlayer player) {
        UUID hostId = SoulManager.getPossessedEntityId(player);
        return hostId == null ? null : findHost(player, hostId);
    }

    public static ServerPlayer getActivePossessor(ServerLevel level, UUID possessorId) {
        ServerPlayer listed = level.getServer().getPlayerList().getPlayer(possessorId);
        return listed == null ? ACTIVE_POSSESSORS.get(possessorId) : listed;
    }

    @SubscribeEvent
    public static void onServerTickFallAssist(ServerTickEvent.Post event) {
        if (FALL_ASSISTS.isEmpty()) {
            return;
        }
        FALL_ASSISTS.values().removeIf(PossessionManager::tickFallAssist);
    }

    /** Returns true when the assist is finished and must be dropped. */
    private static boolean tickFallAssist(FallAssist assist) {
        LivingEntity host = assist.host;
        if (!host.isAlive() || host.isRemoved() || host.level().isClientSide() || --assist.ticksLeft <= 0
                || getPossessor(host) != null || host.isPassenger() || host.isNoGravity()
                || host.isInWater() || host.isInLava() || host.onClimbable()) {
            return true;
        }
        if (host.onGround()) {
            return true;
        }
        // Vanilla physics already moves it: nothing to assist.
        if (!Double.isNaN(assist.lastY) && Math.abs(host.getY() - assist.lastY) > 1.0E-4D) {
            assist.lastY = host.getY();
            assist.velocityY = host.getDeltaMovement().y;
            return false;
        }
        assist.velocityY = (assist.velocityY - 0.08D) * 0.98D;
        host.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0.0D, assist.velocityY, 0.0D));
        if (host.onGround() || host.verticalCollision) {
            return host.onGround();
        }
        host.hasImpulse = true;
        assist.lastY = host.getY();
        return false;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        processPendingPossession(player);
        updatePossessionTargetHint(player);
        updateVagrantSenseTargets(player);

        UUID possessedId = SoulManager.getPossessedEntityId(player);
        if (player.isSpectator()) {
            if (possessedId != null) {
                release(player, findHost(player, possessedId), false);
            }
            clearVagrantSenseTargets(player);
            return;
        }
        if (possessedId == null) {
            return;
        }
        if (SoulManager.getState(player) != SoulState.VAGRANT) {
            LivingEntity staleHost = findHost(player, possessedId);
            release(player, staleHost, false);
            return;
        }

        LivingEntity storedHost = findHost(player, possessedId);
        if (storedHost == null && player.getPersistentData().contains(STORED_DISCONNECT_HOST, Tag.TAG_COMPOUND)) {
            storedHost = restoreDisconnectedHost(player);
            if (storedHost != null && !resumeAfterDisconnect(player, storedHost)) {
                clearHostPossessionFlags(storedHost);
                storedHost = null;
            }
        }
        if (storedHost == null) {
            Integer grace = RECONNECT_HOST_GRACE.get(player.getUUID());
            if (grace != null && grace > 0) {
                RECONNECT_HOST_GRACE.put(player.getUUID(), grace - 1);
                return;
            }
        }
        RECONNECT_HOST_GRACE.remove(player.getUUID());
        if (storedHost == null || !storedHost.isAlive()) {
            release(player, storedHost);
            return;
        }
        UUID hostPossessor = getPossessor(storedHost);
        if (hostPossessor == null) {
            storedHost.getPersistentData().putBoolean(POSSESSED, true);
            storedHost.getPersistentData().putUUID(POSSESSOR, player.getUUID());
        } else if (!player.getUUID().equals(hostPossessor)) {
            release(player, storedHost);
            return;
        }

        handlePossessedRiderTransition(player, storedHost);

        if (usesBeta16PlayerBody(storedHost)) {
            updateBeta16PlayerBodyParameters(player, storedHost);
            applyBeta16MobilityToPlayer(player, storedHost);
            syncBeta16HostToPlayer(player, storedHost);
        } else {
            syncPossessorToHost(player, storedHost, false);
        }
        PossessionInventoryManager.syncPlayerEquipmentToHost(player, storedHost);
        if (!usesBeta16PlayerBody(storedHost)) {
            syncPossessorToHost(player, storedHost, false);
        }
        processBlazeAttack(storedHost);
        if (player.tickCount % 20 == 0) {
            syncPossessorNameTag(player, storedHost);
        }
        processGuardianBeam(player, storedHost);
        processBodyInteractions(storedHost);
        clearPossessedDisguiseTargets(player, storedHost);
        if (player.tickCount % 40 == 0) {
            applyHostPassiveTraits(player, storedHost);
        }
        if (player.tickCount % 10 == 0) {
            PossessionDetectionManager.detectBumps(storedHost);
        }
    }

    public static boolean hasPendingPossessionForTest(ServerPlayer player) {
        return PENDING_POSSESSIONS.containsKey(player.getUUID());
    }

    private static void processPendingPossession(ServerPlayer player) {
        PendingPossession pending = PENDING_POSSESSIONS.get(player.getUUID());
        if (pending == null) {
            return;
        }

        LivingEntity target = findHost(player, pending.targetId());
        if (target == null
                || SoulManager.getState(player) != SoulState.VAGRANT
                || SoulManager.getPossessedEntityId(player) != null
                || player.distanceToSqr(target) > POSSESSION_RANGE * POSSESSION_RANGE
                || !canPossess(player, target)) {
            PENDING_POSSESSIONS.remove(player.getUUID());
            return;
        }

        if (player.level() instanceof ServerLevel level && player.tickCount % 2 == 0) {
            level.sendParticles(
                    ParticleTypes.SOUL,
                    target.getX(),
                    target.getY() + target.getBbHeight() * 0.5D,
                    target.getZ(),
                    4,
                    target.getBbWidth() * 0.25D,
                    target.getBbHeight() * 0.2D,
                    target.getBbWidth() * 0.25D,
                    0.03D
            );
        }

        if (player.level().getGameTime() >= pending.completeGameTime()) {
            tryPossess(player, target);
        }
    }

    private static void updatePossessionTargetHint(ServerPlayer player) {
        if (player.tickCount % 2 != 0) {
            return;
        }

        boolean canPossessTarget = findLookedAtPossessionTarget(player) != null;
        Boolean previous = POSSESSION_TARGET_HINTS.put(player.getUUID(), canPossessTarget);
        if (previous == null || previous != canPossessTarget) {
            ModNetwork.sendToConnectedPlayer(player, new PossessionTargetHintPacket(canPossessTarget));
        }
    }

    private static void updateVagrantSenseTargets(ServerPlayer player) {
        if (player.tickCount % 4 != 0) {
            return;
        }

        if (SoulManager.getState(player) != SoulState.VAGRANT
                || SoulManager.getPossessedEntityId(player) != null
                || hasPossessionBlockingPenance(player)
                || !shouldShowVagrantSenseTargets(player)) {
            clearVagrantSenseTargets(player);
            return;
        }

        List<Integer> targets = collectVagrantSenseTargetIds(player);
        List<Integer> previous = VAGRANT_SENSE_TARGETS.get(player.getUUID());
        if (!targets.equals(previous)) {
            VAGRANT_SENSE_TARGETS.put(player.getUUID(), targets);
        }
        ModNetwork.sendToConnectedPlayer(player, new VagrantSenseTargetsPacket(targets));
    }

    public static List<Integer> collectVagrantSenseTargetIdsForTest(ServerPlayer player) {
        return collectVagrantSenseTargetIds(player);
    }

    public static boolean isVagrantSenseTargetForTest(ServerPlayer player, LivingEntity entity) {
        return canPossess(player, entity);
    }

    private static List<Integer> collectVagrantSenseTargetIds(ServerPlayer player) {
        AABB searchBox = player.getBoundingBox().inflate(VAGRANT_SENSE_RANGE);
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, searchBox).stream()
                .filter(entity -> entity != player && canPossess(player, entity))
                .map(Entity::getId)
                .sorted()
                .toList();
    }

    private static boolean shouldShowVagrantSenseTargets(ServerPlayer player) {
        return VagrantRules.isRestricted(player);
    }

    private static void clearVagrantSenseTargets(ServerPlayer player) {
        List<Integer> previous = VAGRANT_SENSE_TARGETS.remove(player.getUUID());
        if (previous != null && !previous.isEmpty()) {
            ModNetwork.sendToConnectedPlayer(player, new VagrantSenseTargetsPacket(List.of()));
        }
    }

    private static LivingEntity findLookedAtPossessionTarget(ServerPlayer player) {
        if (SoulManager.getState(player) != SoulState.VAGRANT
                || SoulManager.getPossessedEntityId(player) != null
                || hasPossessionBlockingPenance(player)) {
            return null;
        }

        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(POSSESSION_RANGE));
        BlockHitResult blockHit = player.level().clip(new ClipContext(
                start,
                end,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                player
        ));
        double maxDistanceSqr = POSSESSION_RANGE * POSSESSION_RANGE;
        if (blockHit.getType() != HitResult.Type.MISS) {
            maxDistanceSqr = blockHit.getLocation().distanceToSqr(start);
        }

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(POSSESSION_RANGE)).inflate(1.0D);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player.level(),
                player,
                start,
                end,
                searchBox,
                entity -> entity instanceof LivingEntity && entity.isPickable()
        );
        if (entityHit == null || entityHit.getLocation().distanceToSqr(start) > maxDistanceSqr) {
            return null;
        }

        if (!(entityHit.getEntity() instanceof LivingEntity target)) {
            return null;
        }
        return canPossess(player, target) ? target : null;
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()
                || !(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof ServerPlayer player)) {
            return;
        }

        UUID hostId = SoulManager.getPossessedEntityId(player);
        LivingEntity host = hostId == null ? null : findHost(player, hostId);
        if (host != null) {
            arrow.setOwner(host);
            if (host.getType().is(ModTags.ARROW_GENERATORS)) {
                arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            }
        }
    }

    @SubscribeEvent
    public static void onPossessedPlayerTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        UUID possessedId = SoulManager.getPossessedEntityId(player);
        if (possessedId == null) {
            return;
        }

        LivingEntity host = findHost(player, possessedId);
        if (host == null
                || !host.isAlive()
                || !player.getUUID().equals(getPossessor(host))
                || host.level() != player.level()) {
            return;
        }

        host.teleportTo(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        host.setDeltaMovement(Vec3.ZERO);
        host.fallDistance = 0.0F;
        host.hasImpulse = true;
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity attacker = event.getEntity();
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (attacker instanceof Monster monster
                && monster.getPersistentData().getLong(PROVOKED_BY_POSSESSED_HOST_UNTIL) == Long.MAX_VALUE
                && (target == null || !monster.getPersistentData().hasUUID(PROVOKED_BY_POSSESSED_HOST)
                || !monster.getPersistentData().getUUID(PROVOKED_BY_POSSESSED_HOST).equals(target.getUUID()))) {
            monster.getPersistentData().remove(PROVOKED_BY_POSSESSED_HOST);
            monster.getPersistentData().remove(PROVOKED_BY_POSSESSED_HOST_UNTIL);
        }
        // Тілом керує гравець: власні цілі тіла (зокрема боса) дозволені лише через holdTarget.
        if (target != null && getPossessor(attacker) != null && heldTarget(attacker) != target) {
            event.setCanceled(true);
            return;
        }
        if (target != null && shouldCancelPossessedTarget(attacker, target)) {
            event.setCanceled(true);
            event.setNewAboutToBeSetTarget(null);
            if (attacker instanceof Mob mob) {
                mob.setTarget(null);
            }
        }
    }

    @SubscribeEvent
    public static void onPossessedPlayerAttacked(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && SoulManager.getPossessedEntityId(player) != null) {
            event.setCanceled(true);
        }

        if (isCreativePossessedHostProtected(event.getEntity())
                && !event.getSource().is(DamageTypes.GENERIC_KILL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBeta16PlayerBodyFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        LivingEntity host = getBeta16PlayerBodyHost(player);
        if (host == null) {
            return;
        }

        event.setCanceled(true);
        float distance = event.getDistance();
        float damageMultiplier = event.getDamageMultiplier();
        player.fallDistance = 0.0F;
        host.fallDistance = distance;
        if (distance > 0.0F && damageMultiplier > 0.0F) {
            host.causeFallDamage(distance, damageMultiplier, host.damageSources().fall());
        }
        host.fallDistance = 0.0F;
    }

    @SubscribeEvent
    public static void onPossessedBodyFall(LivingFallEvent event) {
        LivingEntity host = event.getEntity();
        if (getPossessor(host) == null) {
            return;
        }

        EntityMobilityManager.MobilityProfile mobility = EntityMobilityManager.get(host);
        if (!mobility.canFly() && mobility.fallSpeedModifier() <= 0.0D) {
            return;
        }

        host.fallDistance = 0.0F;
        event.setDistance(0.0F);
        event.setDamageMultiplier(0.0F);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPossessedHostHurt(LivingDamageEvent.Pre event) {
        // Possessed bodies are allowed to die. The possessor is protected by onPossessedPlayerAttacked.
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBeta16PlayerBodyKnockback(LivingKnockBackEvent event) {
        LivingEntity host = event.getEntity();
        if (!usesBeta16PlayerBody(host)) {
            return;
        }

        ServerPlayer player = beta16Possessor(host);
        if (player == null) {
            return;
        }

        event.setCanceled(true);
        applyKnockbackImpulseToPlayer(player, event.getStrength(), event.getRatioX(), event.getRatioZ());
        syncBeta16HostToPlayer(player, host);
    }

    // Павук помер/вивантажився/змінив вимір: прибираємо його утримання ШІ та ввід транспорту.
    @SubscribeEvent
    public static void onVehicleLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        UUID entityId = event.getEntity().getUUID();
        SPIDER_AI_HOLD.remove(entityId);
        RIDDEN_VEHICLE_DRIVE.remove(entityId);
    }

    @SubscribeEvent
    public static void onHostDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide() || event.getEntity().getServer() == null) {
            return;
        }

        if (event.getEntity().getPersistentData().getBoolean(POSSESSED)) {
            UUID possessorId = getPossessor(event.getEntity());
            ServerPlayer possessor = possessorId == null
                    ? null
                    : event.getEntity().getServer().getPlayerList().getPlayer(possessorId);
            if (possessor != null) {
                ModCriteria.ENTITY_DIED_AFTER_POSSESSION.trigger(
                        possessor,
                        event.getEntity(),
                        event.getSource().getEntity() == event.getEntity()
                );
                applyHostDeathAttrition(possessor);
            }
            UUID hostId = event.getEntity().getUUID();
            for (ServerPlayer player : event.getEntity().getServer().getPlayerList().getPlayers()) {
                if (hostId.equals(SoulManager.getPossessedEntityId(player))) {
                    PlayerSoulEvents.rememberPossessedBodyDeath(
                            player,
                            event.getEntity().level().dimension(),
                            event.getEntity().position(),
                            event.getEntity().getYRot(),
                            event.getEntity().getXRot()
                    );
                    player.stopRiding();
                    if (DeathResurrectionManager.tryHandlePossessedHostDeath(
                            player,
                            event.getEntity(),
                            event.getSource()
                    )) {
                        event.setCanceled(true);
                        return;
                    }
                    releaseFromHostDeath(player, event.getEntity());
                }
            }
            return;
        }

        UUID possessorId = getPossessor(event.getEntity());
        if (possessorId == null && event.getEntity().getPersistentData().hasUUID(LAST_POSSESSOR)) {
            possessorId = event.getEntity().getPersistentData().getUUID(LAST_POSSESSOR);
        }
        ServerPlayer previousPossessor = possessorId == null
                ? null
                : event.getEntity().getServer().getPlayerList().getPlayer(possessorId);
        if (previousPossessor != null) {
            ModCriteria.ENTITY_DIED_AFTER_POSSESSION.trigger(
                    previousPossessor,
                    event.getEntity(),
                    event.getSource().getEntity() == event.getEntity()
            );
        }

    }

    public static void applyHostDeathAttrition(ServerPlayer possessor) {
        if (possessor.serverLevel().getLevelData().isHardcore()) {
            possessor.hurt(ModDamageSources.attritionHardcoreDeath(possessor), Float.MAX_VALUE);
        } else {
            AttritionMobEffect.apply(possessor, 1, AttritionMobEffect.DEFAULT_DURATION);
        }
    }

    private static boolean isCreativePossessedHostProtected(LivingEntity host) {
        UUID possessorId = getPossessor(host);
        if (possessorId == null || host.level().getServer() == null) {
            return false;
        }
        ServerPlayer possessor = host.level().getServer().getPlayerList().getPlayer(possessorId);
        return possessor != null && possessor.isCreative();
    }

    @SubscribeEvent
    public static void onPossessorChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            POSSESSION_INPUTS.remove(player.getUUID());
            LivingEntity host = findPossessedHost(player);
            if (host != null && host.level() != player.level()) {
                release(player, host, false);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearVagrantSenseTargets(player);
            HOST_NIGHT_VISION_OWNED.remove(player.getUUID());
            LAST_HOST_RELEASE_AT.remove(player.getUUID());
            RECONNECT_HOST_GRACE.remove(player.getUUID());
        }

        if (event.getEntity() instanceof ServerPlayer player && !STOP_HANDLED.remove(player.getUUID())) {
            handleDisconnect(player);
        }
    }

    private static final Set<UUID> STOP_HANDLED = new HashSet<>();

    /**
     * Singleplayer / server shutdown saves player data BEFORE the logout events fire, so the stored
     * host would never reach disk. Suspend every possessing player here, while data is still unsaved.
     */
    @SubscribeEvent
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        HELD_TARGETS.clear();
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) {
            if (SoulManager.getPossessedEntityId(player) == null) {
                continue;
            }
            RequiemUnofficial.LOGGER.info("Suspending possession of {} before shutdown save", player.getGameProfile().getName());
            handleDisconnect(player);
            STOP_HANDLED.add(player.getUUID());
        }
    }

    private static void handleDisconnect(ServerPlayer player) {
        if (SoulManager.getPossessedEntityId(player) != null) {
            POSSESSION_TARGET_HINTS.remove(player.getUUID());
            POSSESSION_INPUTS.remove(player.getUUID());
            ACTIVE_POSSESSORS.remove(player.getUUID());
            POSSESSION_STARTED_AT.remove(player.getUUID());
            if (player.level().getGameRules().getBoolean(ModGameRules.DROP_VESSEL_ON_DISCONNECT)
                    && DroppedVesselTracker.dropVessel(player)) {
                return;
            }
            LivingEntity host = findHost(player, SoulManager.getPossessedEntityId(player));
            if (host != null) {
                boolean ok = suspendForDisconnect(player, host);
                RequiemUnofficial.LOGGER.info("Disconnect: stored host {} for {} -> {}", host.getType(), player.getGameProfile().getName(), ok);
            } else {
                RequiemUnofficial.LOGGER.warn("Disconnect: host of {} not found, possession cannot be restored", player.getGameProfile().getName());
            }
        } else if (player.level().getGameRules().getBoolean(ModGameRules.DROP_VESSEL_ON_DISCONNECT)) {
            POSSESSION_TARGET_HINTS.remove(player.getUUID());
            DroppedVesselTracker.dropVessel(player);
        }
    }

    public static LivingEntity findPossessedHost(ServerPlayer player, UUID hostId) {
        return findHost(player, hostId);
    }

    /**
     * Голод не використовується, коли гравець у тілі, що не їсть, або коли він безтілесна
     * блукаюча душа. У beta.16 це робить HungerManagerMixin (incorporeal / non regular eater);
     * тут рішення ухвалюється за тегом behavior/regular_eaters, а не за MobType.UNDEAD.
     */
    public static boolean shouldSkipHungerTick(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }

        UUID hostId = SoulManager.getPossessedEntityId(serverPlayer);
        if (hostId == null) {
            return VagrantRules.isRestricted(serverPlayer);
        }

        return possessesNonEaterBody(serverPlayer, hostId);
    }

    /** Чи має гравець у тілі, що не є regular eater, примусово повний голод (як у beta.16). */
    public static boolean shouldForceFullHunger(Player player) {
        return player instanceof ServerPlayer serverPlayer
                && possessesNonEaterBody(serverPlayer, SoulManager.getPossessedEntityId(serverPlayer));
    }

    private static boolean possessesNonEaterBody(ServerPlayer player, UUID hostId) {
        if (hostId == null) {
            return false;
        }

        LivingEntity host = findHost(player, hostId);
        return host != null && !host.getType().is(ModTags.REGULAR_EATERS);
    }

    public static boolean suspendForDisconnect(ServerPlayer player, LivingEntity host) {
        if (!host.getUUID().equals(SoulManager.getPossessedEntityId(player))
                || !player.getUUID().equals(getPossessor(host))) {
            return false;
        }
        if (host instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        POSSESSION_INPUTS.remove(player.getUUID());
        host.xxa = host.yya = host.zza = 0.0F;
        host.setDeltaMovement(Vec3.ZERO);
        ACTIVE_POSSESSORS.remove(player.getUUID());
        return storeDisconnectedHost(player, host);
    }

    public static LivingEntity restoreDisconnectedHost(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(STORED_DISCONNECT_HOST, Tag.TAG_COMPOUND)) {
            return null;
        }

        CompoundTag stored = data.getCompound(STORED_DISCONNECT_HOST);
        if (!stored.contains(STORED_DISCONNECT_HOST_TYPE)
                || !stored.contains(STORED_DISCONNECT_HOST_ENTITY, Tag.TAG_COMPOUND)) {
            data.remove(STORED_DISCONNECT_HOST);
            return null;
        }

        ServerLevel level = player.serverLevel();
        if (stored.contains(STORED_DISCONNECT_HOST_DIMENSION)) {
            ServerLevel storedLevel = player.getServer().getLevel(ResourceKey.create(
                    Registries.DIMENSION,
                    ResourceLocation.parse(stored.getString(STORED_DISCONNECT_HOST_DIMENSION))
            ));
            if (storedLevel != null) {
                level = storedLevel;
            }
        }

        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(
                ResourceLocation.parse(stored.getString(STORED_DISCONNECT_HOST_TYPE))
        );
        if (type.isEmpty()) {
            data.remove(STORED_DISCONNECT_HOST);
            return null;
        }

        Entity entity = type.get().create(level);
        if (!(entity instanceof LivingEntity host)) {
            data.remove(STORED_DISCONNECT_HOST);
            return null;
        }

        host.load(stored.getCompound(STORED_DISCONNECT_HOST_ENTITY));
        UUID hostId = SoulManager.getPossessedEntityId(player);
        if (hostId == null
                || !hostId.equals(host.getUUID())
                || !player.getUUID().equals(getPossessor(host))
                || !level.addFreshEntity(host)) {
            data.remove(STORED_DISCONNECT_HOST);
            return null;
        }

        data.remove(STORED_DISCONNECT_HOST);
        return host;
    }

    private static boolean storeDisconnectedHost(ServerPlayer player, LivingEntity host) {
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
        if (typeId == null) {
            return false;
        }

        CompoundTag stored = new CompoundTag();
        stored.putString(STORED_DISCONNECT_HOST_TYPE, typeId.toString());
        stored.putString(STORED_DISCONNECT_HOST_DIMENSION, host.level().dimension().location().toString());
        stored.put(STORED_DISCONNECT_HOST_ENTITY, host.saveWithoutId(new CompoundTag()));
        player.getPersistentData().put(STORED_DISCONNECT_HOST, stored);
        host.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        return true;
    }

    /** Дає тілу час з'явитися після входу гравця (чанк тіла вантажиться асинхронно). */
    public static void beginReconnectGrace(ServerPlayer player) {
        RECONNECT_HOST_GRACE.put(player.getUUID(), RECONNECT_HOST_GRACE_TICKS);
    }

    /** Знімає з тіла позначки вселення, якщо його власник уже не керує ним. */
    public static void clearHostPossessionFlags(LivingEntity host) {
        host.getPersistentData().remove(POSSESSED);
        host.getPersistentData().remove(POSSESSOR);
    }

    /**
     * Позначка {@code RequiemPossessed} на тілі актуальна лише тоді, коли гравець-власник онлайн
     * і справді вселений саме в це тіло. Інакше це залишок після виходу/збою — його прибираємо.
     */
    private static boolean isActivelyPossessed(LivingEntity target) {
        if (!target.getPersistentData().getBoolean(POSSESSED)) {
            return false;
        }
        UUID possessorId = getPossessor(target);
        ServerPlayer possessor = possessorId == null || target.getServer() == null
                ? null
                : target.getServer().getPlayerList().getPlayer(possessorId);
        if (possessor != null && target.getUUID().equals(SoulManager.getPossessedEntityId(possessor))) {
            return true;
        }
        clearHostPossessionFlags(target);
        return false;
    }

    public static boolean resumeAfterDisconnect(ServerPlayer player, LivingEntity host) {
        POSSESSION_INPUTS.remove(player.getUUID());
        UUID hostId = SoulManager.getPossessedEntityId(player);
        if (hostId == null
                || !hostId.equals(host.getUUID())
                || !player.getUUID().equals(getPossessor(host))
                || !host.isAlive()) {
            return false;
        }

        if (usesBeta16PlayerBody(host)) {
            startBeta16PlayerBodyPossession(player, host);
        } else {
            syncPossessorToHost(player, host, false);
            suppressPossessorBody(player);
        }
        if (host instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        ACTIVE_POSSESSORS.put(player.getUUID(), player);
        POSSESSION_STARTED_AT.put(player.getUUID(), player.level().getGameTime());
        SoulManager.sync(player);
        return true;
    }

    public static void release(ServerPlayer player, LivingEntity host) {
        release(player, host, true);
    }

    public static void releaseForHostReplacement(ServerPlayer player, LivingEntity host) {
        release(player, host, false, false);
    }

    public static void releaseFromHostDeathForTest(ServerPlayer player, LivingEntity host) {
        releaseFromHostDeath(player, host);
    }

    public static void restorePlayerBodyFromHost(ServerPlayer player, LivingEntity host) {
        if (host == null) {
            SoulManager.clearPossession(player);
            ACTIVE_POSSESSORS.remove(player.getUUID());
            POSSESSION_INPUTS.remove(player.getUUID());
            POSSESSION_TARGET_HINTS.remove(player.getUUID());
            clearVagrantSenseTargets(player);
            restoreBeta16PlayerBodyParameters(player);
            restorePossessorBody(player);
            player.setInvisible(false);
            return;
        }

        ServerLevel level = (ServerLevel) host.level();
        Vec3 position = host.position();
        float yRot = host.getYRot();
        float xRot = host.getXRot();
        boolean consumeHost = !(host instanceof ServerPlayer);

        // When the host body is consumed (healing, death), the player's inventory must
        // stay with the soul. Transferring it to the host here would bury the items in a
        // body that is about to be discarded. Equipment mirrors are NOT cleared by this
        // release path; releaseFromHostDeath clears them explicitly before the drops.
        releaseWithoutInventoryTransfer(player, host);
        if (consumeHost && host.isAlive()) {
            playHealingFx(level, position);
            host.discard();
        }
        if (player.connection != null) {
            player.teleportTo(level, position.x, position.y, position.z, yRot, xRot);
        } else {
            player.absMoveTo(position.x, position.y, position.z, yRot, xRot);
        }
        player.setInvisible(false);
    }

    public static void handleAction(ServerPlayer player, PossessionActionPacket.Action action) {
        boolean reqExitAction = action == PossessionActionPacket.Action.RELEASE || action == PossessionActionPacket.Action.EMERGENCY_RELEASE || action == PossessionActionPacket.Action.UNCONDITIONAL_RELEASE; // ТИМЧАСОВО [REQ-EXIT]
        if (!player.isAlive()) {
            if (reqExitAction) reqExitLog("handleAction {}: stopped, player is dead", action); // ТИМЧАСОВО [REQ-EXIT]
            return;
        }
        if (player.isSpectator()) {
            if (reqExitAction) reqExitLog("handleAction {}: stopped, player is spectator", action); // ТИМЧАСОВО [REQ-EXIT]
            return;
        }
        if (action == PossessionActionPacket.Action.RELEASE) {
            if (isWithinReleaseInputGrace(player)) {
                reqExitLog("RELEASE: stopped, within {}-tick grace after possession start", RELEASE_INPUT_GRACE_TICKS); // ТИМЧАСОВО [REQ-EXIT]
                return;
            }
            LivingEntity host = getControlledHost(player);
            if (host != null) {
                // Оригінальна beta.16 умова виходу з тіла за клавішею дисоціації.
                if (canDissociateFrom(player, host)) {
                    reqExitLog("RELEASE: calling release, host={}", host); // ТИМЧАСОВО [REQ-EXIT]
                    release(player, host);
                    reqExitLog("RELEASE: release returned, state={} possessedId={}", SoulManager.getState(player), SoulManager.getPossessedEntityId(player)); // ТИМЧАСОВО [REQ-EXIT]
                } else reqExitLog("RELEASE: stopped, canDissociateFrom=false (frictionless={}, emancipation={})", host.getType().is(ModTags.FRICTIONLESS_HOSTS), player.hasEffect(ModEffects.EMANCIPATION)); // ТИМЧАСОВО [REQ-EXIT]
                return;
            }
            reqExitLog("RELEASE: no controlled host ({}), trying split, canSplitFromKey={}", reqExitDescribeNoHost(player), canSplitFromKey(player)); // ТИМЧАСОВО [REQ-EXIT]
            // Оригінальний beta.16 раскол («Ethereal Fracture») вимагає стану remnant та
            // ефекту Емансипації; команди нижче використовують примусовий раскол окремо.
            if (canSplitFromKey(player) && !isWithinOwnBodySplitGuard(player)) {
                SoulLifecycleManager.splitPlayer(player);
            }
            return;
        }
        if (action == PossessionActionPacket.Action.EMERGENCY_RELEASE) {
            LivingEntity host = getControlledHost(player);
            // Розширення порту: аварійний Shift-вихід працює для immovable і frictionless_hosts;
            // для frictionless (не immovable) — лише коли ні тіло, ні гравець не на транспорті, і не в перші
            // тіки після вселення (інакше Shift, утриманий вагрантом для спуску, одразу виводить із голема).
            if (host != null && (host.getType().is(ModTags.IMMOVABLE)
                    || (host.getType().is(ModTags.FRICTIONLESS_HOSTS)
                            && !host.isPassenger() && !player.isPassenger()
                            && !EntityMobilityManager.get(host).canFly()
                            && !isWithinReleaseInputGrace(player)))) {
                release(player, host);
            }
            return;
        }
        if (action == PossessionActionPacket.Action.UNCONDITIONAL_RELEASE) {
            reqExitLog("UNCONDITIONAL_RELEASE: config allowUnconditionalPossessionExit={}", RequiemConfig.ALLOW_UNCONDITIONAL_POSSESSION_EXIT.get()); // ТИМЧАСОВО [REQ-EXIT]
            // Port-only: серверно-авторитетна перевірка конфігу.
            if (!RequiemConfig.ALLOW_UNCONDITIONAL_POSSESSION_EXIT.get()) {
                reqExitLog("UNCONDITIONAL_RELEASE: stopped by config"); // ТИМЧАСОВО [REQ-EXIT]
                return;
            }
            LivingEntity host = getControlledHost(player);
            if (host != null) {
                reqExitLog("UNCONDITIONAL_RELEASE: calling release, host={}", host); // ТИМЧАСОВО [REQ-EXIT]
                release(player, host);
                reqExitLog("UNCONDITIONAL_RELEASE: release returned, state={} possessedId={}", SoulManager.getState(player), SoulManager.getPossessedEntityId(player)); // ТИМЧАСОВО [REQ-EXIT]
            } else if (isWithinOwnBodySplitGuard(player)) {
                reqExitLog("UNCONDITIONAL_RELEASE: stopped, within {}-tick guard after host release", OWN_BODY_SPLIT_AFTER_RELEASE_GUARD_TICKS); // ТИМЧАСОВО [REQ-EXIT]
            } else if (SoulManager.getState(player) == SoulState.REMNANT) {
                // Розширення порту: з увімкненим конфігом V виводить і з власного живого тіла, без Емансипації.
                reqExitLog("UNCONDITIONAL_RELEASE: no host, splitting own body"); // ТИМЧАСОВО [REQ-EXIT]
                SoulLifecycleManager.splitPlayer(player);
            } else reqExitLog("UNCONDITIONAL_RELEASE: stopped, no controlled host ({})", reqExitDescribeNoHost(player)); // ТИМЧАСОВО [REQ-EXIT]
            return;
        }

        LivingEntity host = getControlledHost(player);
        if (host == null) {
            return;
        }

        switch (action) {
            case JUMP -> jump(host);
            case ATTACK -> attack(player, host);
            case INTERACT -> interact(player, host);
            case RELEASE, EMERGENCY_RELEASE, UNCONDITIONAL_RELEASE -> {
            }
        }
    }

    /**
     * Оригінальна beta.16 логіка {@code canDissociateFrom}: вихід із тіла за клавішею дисоціації
     * дозволений для «frictionless» тіл (шалкер) або за наявності Емансипації.
     */
    private static boolean canDissociateFrom(ServerPlayer player, LivingEntity host) {
        return host.getType().is(ModTags.FRICTIONLESS_HOSTS)
                || player.hasEffect(ModEffects.EMANCIPATION)
                // Port-only: вселення у власну оболонку — це теж «власне тіло».
                || (host instanceof PlayerShellEntity shell
                        && shell.belongsTo(player.getUUID())
                        && allowsOwnBodyExitWithoutEmancipation());
    }

    /**
     * Оригінальний beta.16 {@code DemonRemnantState.canSplit(false)}: раскол із клавіші можливий
     * лише для remnant-стану за наявності Емансипації.
     */
    private static boolean canSplitFromKey(ServerPlayer player) {
        // beta.16: потрібна Емансипація. Розширення порту: з увімкненим allowUnconditionalPossessionExit — і без неї.
        return SoulManager.getState(player) == SoulState.REMNANT
                && (player.hasEffect(ModEffects.EMANCIPATION)
                        || allowsOwnBodyExitWithoutEmancipation());
    }

    /** Port-only: вихід із власного тіла на ',' без Емансипації (окремий конфіг або безумовний вихід). */
    private static boolean allowsOwnBodyExitWithoutEmancipation() {
        return RequiemConfig.ALLOW_OWN_BODY_EXIT_WITHOUT_EMANCIPATION.get()
                || RequiemConfig.ALLOW_UNCONDITIONAL_POSSESSION_EXIT.get();
    }

    public static void updatePossessionInput(ServerPlayer player, PossessionInputPacket packet) {
        if (player.isSpectator()) {
            POSSESSION_INPUTS.remove(player.getUUID());
            return;
        }
        LivingEntity host = getControlledHost(player);
        if (host == null || !isFinite(packet.yRot()) || !isFinite(packet.xRot())) {
            POSSESSION_INPUTS.remove(player.getUUID());
            return;
        }
        float yRot = Mth.wrapDegrees(packet.yRot());
        float xRot = Math.max(-90.0F, Math.min(90.0F, packet.xRot()));
        player.setYRot(yRot);
        player.setYHeadRot(yRot);
        player.setXRot(xRot);
        if (usesBeta16PlayerBody(host)) {
            player.setShiftKeyDown(packet.shifting());
        }
        POSSESSION_INPUTS.put(player.getUUID(), new PossessionInput(
                clampInput(packet.forward()),
                clampInput(packet.strafe()),
                packet.jumping(),
                packet.shifting(),
                yRot,
                xRot,
                packet.sprinting(),
                player.level().getGameTime(), host.getUUID(), player.level().dimension()
        ));
    }

    public static LivingEntity getBeta16PlayerBodyHost(Player player) {
        UUID hostId = SoulManager.getPossessedEntityId(player);
        if (hostId == null) {
            return null;
        }
        for (Entity entity : player.level().getEntities(
                player,
                player.getBoundingBox().inflate(128.0D),
                entity -> hostId.equals(entity.getUUID())
        )) {
            if (entity instanceof LivingEntity living && usesBeta16PlayerBody(living)) {
                return living;
            }
        }
        return null;
    }

    public static boolean isUsingBeta16PlayerBody(Player player) {
        return getBeta16PlayerBodyHost(player) != null;
    }

    public static boolean usesBeta16PlayerBody(LivingEntity host) {
        // A possessed body that is riding a vehicle must be driven through the vehicle's own
        // travel/ai pipeline (classic control) instead of the beta16 teleport-the-body mode.
        return host != null
                && !host.isPassenger()
                && host instanceof Mob;
    }

    public static boolean usesExtendedPlayerBody(LivingEntity host) {
        return usesBeta16PlayerBody(host) && !host.getType().is(ModTags.HUMANOID_SKELETONS)
                && !(host instanceof Blaze) && host.getType() != EntityType.ZOMBIE;
    }

    public static void syncBeta16HostToPlayer(Player player, LivingEntity host) {
        if (player == null || host == null || !usesBeta16PlayerBody(host)) {
            return;
        }
        double previousX = host.getX();
        double previousY = host.getY();
        double previousZ = host.getZ();
        if (!player.isInWater() && !player.isInLava() && PlayerBodyMovement.usesGroundMoveControl(host)) {
            host.setSprinting(player.isSprinting());
        }
        if (player instanceof ServerPlayer serverPlayer) {
            updateBeta16PlayerBodyParameters(serverPlayer, host);
        }
        host.setYRot(player.getYRot());
        host.setYHeadRot(player.getYRot());
        host.yBodyRot = player.getYRot();
        host.setXRot(player.getXRot());
        host.setShiftKeyDown(player.isShiftKeyDown());
        host.setSprinting(player.isSprinting());
        host.setDeltaMovement(player.getDeltaMovement());
        PlayerBodyMovement.syncAnimation(player, host);
        host.absMoveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        syncBeta16HostItemUse(player, host);
        if (host.distanceToSqr(previousX, previousY, previousZ) < 0.25D) {
            host.xo = previousX;
            host.yo = previousY;
            host.zo = previousZ;
        } else {
            host.xo = host.getX();
            host.yo = host.getY();
            host.zo = host.getZ();
        }
        host.fallDistance = player.fallDistance;
        host.horizontalCollision = player.horizontalCollision;
        host.verticalCollision = player.verticalCollision;
        host.verticalCollisionBelow = player.verticalCollisionBelow;
        host.setOnGround(player.onGround());
        host.hasImpulse = true;
        // Хода окремих тіл (скелет/зомбі/blaze) не рухається у власному aiStep: travel
        // перенаправлено, а хост лише телепортується з тіка гравця, тож його walkAnimation
        // не бачить переміщення. Копіюємо стан кроку фізичного гравця — це суто візуальне
        // джерело для моделі й не змінює керування тілом.
        if (!usesExtendedPlayerBody(host)) {
            copyWalkAnimation(player, host);
        }
    }

    private static void copyWalkAnimation(LivingEntity source, LivingEntity target) {
        WalkAnimationStateAccessor from = (WalkAnimationStateAccessor) source.walkAnimation;
        WalkAnimationStateAccessor to = (WalkAnimationStateAccessor) target.walkAnimation;
        to.requiemunofficial$setSpeedOld(from.requiemunofficial$getSpeedOld());
        to.requiemunofficial$setWalkSpeed(from.requiemunofficial$getWalkSpeed());
        to.requiemunofficial$setWalkPosition(from.requiemunofficial$getWalkPosition());
    }

    private static void syncBeta16HostItemUse(Player player, LivingEntity host) {
        if (player.isUsingItem()) {
            InteractionHand hand = player.getUsedItemHand();
            ItemStack hostStack = host.getItemInHand(hand);
            if (!host.isUsingItem()
                    || host.getUsedItemHand() != hand
                    || !ItemStack.isSameItemSameComponents(host.getUseItem(), hostStack)) {
                LivingEntityAccessor accessor = (LivingEntityAccessor) host;
                accessor.requiemunofficial$setUseItem(hostStack);
                accessor.requiemunofficial$setLivingEntityFlag(1, true);
                accessor.requiemunofficial$setLivingEntityFlag(2, hand == InteractionHand.OFF_HAND);
            }
            int remaining = ((LivingEntityAccessor) player).requiemunofficial$getUseItemRemaining();
            ((LivingEntityAccessor) host).requiemunofficial$setUseItemRemaining(
                    remaining > 0 ? remaining : Math.max(2, hostStack.getUseDuration(host) + 1)
            );
            if (host instanceof AbstractSkeleton skeleton && hostStack.getItem() instanceof BowItem) {
                skeleton.setAggressive(true);
            }
            return;
        }

        if (host.isUsingItem()) {
            LivingEntityAccessor accessor = (LivingEntityAccessor) host;
            accessor.requiemunofficial$setUseItem(ItemStack.EMPTY);
            accessor.requiemunofficial$setUseItemRemaining(0);
            accessor.requiemunofficial$setLivingEntityFlag(1, false);
        }
        if (host instanceof AbstractSkeleton skeleton && skeleton.getMainHandItem().getItem() instanceof BowItem) {
            skeleton.setAggressive(false);
        }
    }

    private static boolean isBeta16FlyingHost(LivingEntity host) {
        return EntityMobilityManager.get(host).canFly();
    }

    static ServerPlayer beta16Possessor(LivingEntity host) {
        UUID possessorId = getPossessor(host);
        if (possessorId == null) {
            return null;
        }
        ServerPlayer player = ACTIVE_POSSESSORS.get(possessorId);
        if (player == null && host.getServer() != null) {
            player = host.getServer().getPlayerList().getPlayer(possessorId);
        }
        if (player == null
                || !host.getUUID().equals(SoulManager.getPossessedEntityId(player))
                || !usesBeta16PlayerBody(host)) {
            return null;
        }
        return player;
    }

    private static void applyKnockbackImpulseToPlayer(ServerPlayer player,
                                                      float strength,
                                                      double ratioX,
                                                      double ratioZ) {
        if (strength <= 0.0F) {
            return;
        }
        Vec3 direction = new Vec3(ratioX, 0.0D, ratioZ);
        if (direction.lengthSqr() < 1.0E-8D) {
            return;
        }

        Vec3 current = player.getDeltaMovement();
        Vec3 impulse = direction.normalize().scale(strength);
        player.setDeltaMovement(
                current.x / 2.0D - impulse.x,
                player.onGround() ? Math.min(0.4D, current.y / 2.0D + strength) : current.y,
                current.z / 2.0D - impulse.z
        );
        player.hasImpulse = true;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        CommandSourceStack source = event.getParseResults().getContext().getSource();
        String input = event.getParseResults().getReader().getString();
        String command = input.startsWith("/") ? input.substring(1) : input;
        String root = command.stripLeading().split("\\s+", 2)[0];
        if (!root.equals("kill") && !root.equals("damage") && !root.equals("effect")) {
            return;
        }

        com.mojang.brigadier.context.CommandContext<CommandSourceStack> context;
        try {
            context = event.getParseResults().getContext().build(command);
        } catch (RuntimeException ignored) {
            return;
        }

        try {
            if (root.equals("kill") && redirectKillCommand(context, source)) {
                event.setCanceled(true);
                source.callback().onSuccess(1);
            } else if (root.equals("damage") && redirectDamageCommand(context, source)) {
                event.setCanceled(true);
                source.callback().onSuccess(1);
            } else if (root.equals("effect") && redirectEffectCommand(context, command, source)) {
                event.setCanceled(true);
                source.callback().onSuccess(1);
            }
        } catch (Exception ignored) {
            // Let vanilla handle commands that do not match the narrow possessed-host compatibility path.
        }
    }

    private static boolean redirectKillCommand(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                               CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<? extends Entity> targets = hasArgument(context, "targets")
                ? EntityArgument.getEntities(context, "targets")
                : Collections.singletonList(source.getEntityOrException());
        RedirectedTargets redirected = redirectPossessedTargets(targets);
        if (!redirected.changed()) {
            return false;
        }

        int killed = 0;
        for (Entity target : redirected.targets()) {
            if (target instanceof LivingEntity living && living.isAlive()) {
                living.kill();
                killed++;
            } else {
                target.kill();
                killed++;
            }
        }
        if (killed <= 0) {
            source.sendFailure(Component.translatable("commands.kill.failed"));
        } else if (killed == 1) {
            source.sendSuccess(() -> Component.translatable(
                    "commands.kill.success.single",
                    redirected.targets().iterator().next().getDisplayName()
            ), true);
        } else {
            int count = killed;
            source.sendSuccess(() -> Component.translatable("commands.kill.success.multiple", count), true);
        }
        return true;
    }

    private static boolean redirectDamageCommand(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                                 CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Entity target = EntityArgument.getEntity(context, "target");
        RedirectedTargets redirected = redirectPossessedTargets(Collections.singletonList(target));
        if (!redirected.changed() || redirected.targets().size() != 1) {
            return false;
        }
        Entity redirectedTarget = redirected.targets().iterator().next();
        if (!(redirectedTarget instanceof LivingEntity host)) {
            return false;
        }
        float amount = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(context, "amount");
        DamageSource damageSource = getCommandDamageSource(context, source);
        boolean damaged = host.hurt(damageSource, amount);
        if (damaged) {
            source.sendSuccess(() -> Component.translatable("commands.damage.success", amount, host.getDisplayName()), true);
        } else {
            source.sendFailure(Component.translatable("commands.damage.invulnerable", host.getDisplayName()));
        }
        return true;
    }

    private static boolean redirectEffectCommand(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                                 String command,
                                                 CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<? extends Entity> targets = EntityArgument.getEntities(context, "targets");
        RedirectedTargets redirected = redirectPossessedTargets(targets);
        if (!redirected.changed()) {
            return false;
        }
        List<LivingEntity> livingTargets = redirected.targets().stream()
                .filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .filter(LivingEntity::isAlive)
                .toList();
        String trimmed = command.stripLeading();
        if (trimmed.startsWith("effect clear ")) {
            int changed = 0;
            if (hasArgument(context, "effect")) {
                net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect = ResourceArgument.getMobEffect(context, "effect");
                for (LivingEntity target : livingTargets) {
                    if (target.removeEffect(effect)) {
                        changed++;
                    }
                }
            } else {
                for (LivingEntity target : livingTargets) {
                    if (target.removeAllEffects()) {
                        changed++;
                    }
                }
            }
            if (changed <= 0) {
                source.sendFailure(Component.translatable("commands.effect.clear.everything.failed"));
            } else {
                int count = changed;
                source.sendSuccess(() -> Component.translatable("commands.effect.clear.everything.success.multiple", count), true);
            }
            return true;
        }
        if (!trimmed.startsWith("effect give ")) {
            return false;
        }
        net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect = ResourceArgument.getMobEffect(context, "effect");
        int seconds = hasArgument(context, "seconds")
                ? com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "seconds")
                : 30;
        int amplifier = hasArgument(context, "amplifier")
                ? com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amplifier")
                : 0;
        boolean hideParticles = hasArgument(context, "hideParticles")
                && com.mojang.brigadier.arguments.BoolArgumentType.getBool(context, "hideParticles");
        int duration = effect.value().isInstantenous()
                ? seconds
                : (trimmed.contains(" infinite") ? MobEffectInstance.INFINITE_DURATION : seconds * 20);
        int changed = 0;
        for (LivingEntity target : livingTargets) {
            if (effect.value().isInstantenous()) {
                effect.value().applyInstantenousEffect(source.getEntity(), source.getEntity(), target, amplifier, 1.0D);
                changed++;
            } else if (target.addEffect(new MobEffectInstance(effect, duration, amplifier, false, !hideParticles))) {
                changed++;
            }
        }
        if (changed <= 0) {
            source.sendFailure(Component.translatable("commands.effect.give.failed"));
        } else {
            int count = changed;
            source.sendSuccess(() -> Component.translatable("commands.effect.give.success.multiple", effect.value().getDisplayName(), count, seconds), true);
        }
        return true;
    }

    private static RedirectedTargets redirectPossessedTargets(Collection<? extends Entity> targets) {
        List<Entity> redirected = new ArrayList<>();
        boolean changed = false;
        LinkedHashSet<UUID> seen = new LinkedHashSet<>();
        for (Entity target : targets) {
            Entity effectiveTarget = target;
            if (target instanceof ServerPlayer player) {
                LivingEntity host = findPossessedHost(player);
                if (host != null && host.isAlive()) {
                    effectiveTarget = host;
                    changed = true;
                }
            }
            if (seen.add(effectiveTarget.getUUID())) {
                redirected.add(effectiveTarget);
            }
        }
        return new RedirectedTargets(redirected, changed);
    }

    private static DamageSource getCommandDamageSource(
            com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
            CommandSourceStack source
    ) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Holder.Reference<DamageType> type = hasArgument(context, "damageType")
                ? ResourceArgument.getResource(context, "damageType", Registries.DAMAGE_TYPE)
                : source.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamageTypes.GENERIC);
        Vec3 position = hasArgument(context, "location") ? Vec3Argument.getVec3(context, "location") : null;
        Entity direct = null;
        Entity causing = null;
        if (hasArgument(context, "entity")) {
            direct = EntityArgument.getEntity(context, "entity");
            causing = direct;
        }
        if (hasArgument(context, "cause")) {
            causing = EntityArgument.getEntity(context, "cause");
        }
        return new DamageSource(type, direct, causing, position);
    }

    private static boolean hasArgument(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                       String name) {
        return context.getNodes().stream().anyMatch(node -> node.getNode().getName().equals(name));
    }

    private record RedirectedTargets(List<Entity> targets, boolean changed) {
    }

    // ТИМЧАСОВО [REQ-EXIT]: діагностика без побічних ефектів — повторює перевірки getControlledHost і повертає причину null.
    private static String reqExitDescribeNoHost(ServerPlayer player) { // ТИМЧАСОВО [REQ-EXIT]
        if (SoulManager.getState(player) != SoulState.VAGRANT) return "state=" + SoulManager.getState(player) + " (not VAGRANT)"; // ТИМЧАСОВО [REQ-EXIT]
        UUID id = SoulManager.getPossessedEntityId(player); // ТИМЧАСОВО [REQ-EXIT]
        if (id == null) return "possessedId=null"; // ТИМЧАСОВО [REQ-EXIT]
        LivingEntity h = findHost(player, id); // ТИМЧАСОВО [REQ-EXIT]
        if (h == null) return "host " + id + " not found in any level"; // ТИМЧАСОВО [REQ-EXIT]
        return "host=" + h + " uuidMatch=" + id.equals(h.getUUID()) + " possessor=" + getPossessor(h) + " alive=" + h.isAlive(); // ТИМЧАСОВО [REQ-EXIT]
    } // ТИМЧАСОВО [REQ-EXIT]

    private static void reqExitLog(String message, Object... args) { // ТИМЧАСОВО [REQ-EXIT]
        ua.meekeyn.requiemunofficial.RequiemUnofficial.LOGGER.info("[REQ-EXIT] server: " + message, args); // ТИМЧАСОВО [REQ-EXIT]
    } // ТИМЧАСОВО [REQ-EXIT]

    private static LivingEntity getControlledHost(ServerPlayer player) {
        if (SoulManager.getState(player) != SoulState.VAGRANT) {
            return null;
        }
        if (player.isSpectator()) {
            return null;
        }
        UUID possessedId = SoulManager.getPossessedEntityId(player);
        if (possessedId == null) {
            return null;
        }
        LivingEntity host = findHost(player, possessedId);
        if (host == null
                || !possessedId.equals(host.getUUID())
                || !player.getUUID().equals(getPossessor(host))
                || !host.isAlive()) {
            return null;
        }
        return host;
    }

    private static void jump(LivingEntity host) {
        EntityMobilityManager.MobilityProfile mobility = EntityMobilityManager.get(host);
        jump(host, mobility);
    }

    private static void jump(LivingEntity host, EntityMobilityManager.MobilityProfile mobility) {
        boolean verticalMovement = canMoveVertically(host, mobility);
        if ((!isGroundedForJump(host) && !verticalMovement) || host.getType().is(ModTags.IMMOVABLE)) {
            return;
        }

        if (!verticalMovement && usesVanillaGroundJump(host)) {
            ((LivingEntityAccessor) host).requiemunofficial$jumpFromGround();
            startAlexJump(host);
            host.hasImpulse = true;
            return;
        }

        double jumpPower = jumpPower(host, mobility);
        Vec3 movement = host.getDeltaMovement();
        host.setDeltaMovement(
                movement.x,
                verticalMovement ? jumpPower : Math.max(movement.y, jumpPower),
                movement.z
        );
        startAlexJump(host);
        host.hasImpulse = true;
    }

    private static boolean usesVanillaGroundJump(LivingEntity host) {
        EntityType<?> type = host.getType();
        return type != EntityType.FROG
                && !(host instanceof AbstractHorse)
                && type != EntityType.RABBIT
                && type != EntityType.SLIME
                && type != EntityType.MAGMA_CUBE
                && alexPath(type) == null;
    }

    public static double jumpPower(LivingEntity host, EntityMobilityManager.MobilityProfile mobility) {
        EntityType<?> type = host.getType();
        String alexPath = alexPath(type);
        if (type == EntityType.FROG) {
            return 0.72D;
        }
        if (host instanceof AbstractHorse horse) {
            return Math.max(0.42D, horse.getAttributeValue(Attributes.JUMP_STRENGTH));
        }
        if (type == EntityType.RABBIT) {
            return 0.58D;
        }
        if (type == EntityType.SLIME || type == EntityType.MAGMA_CUBE) {
            return 0.52D;
        }
        if (alexPath != null) {
            if (alexPath.equals("kangaroo")) {
                return 0.78D;
            }
            if (alexPath.equals("bunfungus") || alexPath.equals("rocky_roller") || alexPath.equals("warped_toad")) {
                return 0.62D;
            }
            if (alexPath.equals("jerboa") || alexPath.equals("rain_frog") || alexPath.equals("mudskipper")) {
                return 0.55D;
            }
            if (alexPath.equals("elephant") || alexPath.equals("rhinoceros") || alexPath.equals("moose")) {
                return 0.36D;
            }
        }
        if (mobility.walkMode() == EntityMobilityManager.WalkMode.JUMPY) {
            return 0.52D;
        }
        return 0.42D;
    }

    private static boolean isGroundedForJump(LivingEntity host) {
        return host.onGround();
    }

    private static void attack(ServerPlayer player, LivingEntity host) {
        long gameTime = host.level().getGameTime();
        if (host.getPersistentData().getLong(NEXT_ATTACK_TIME) > gameTime
                || ApiEvents.isActionCancelled(player, host, AbilityKey.ATTACK)
                || PossessionAbilityManager.tryUse(player, host, AbilityKey.ATTACK, NEXT_ATTACK_TIME)) {
            return;
        }

        if (host instanceof net.minecraft.world.entity.monster.Creeper creeper) {
            // beta.16 CreeperPrimingAbility: атака вмикає/вимикає підготовку до вибуху.
            creeper.setSwellDir(creeper.getSwellDir() > 0 ? -1 : 1);
            host.getPersistentData().putLong(NEXT_ATTACK_TIME, gameTime + 5L);
            return;
        }

        LivingEntity target = findAttackTarget(player, host, getAttackReach(host));
        if ((target == null || !host.hasLineOfSight(target)) && host.getType() == EntityType.SHULKER) {
            // beta.16 AutoAimAbility(16, 4): без цілі в прицілі шалкер стріляє в найближчу.
            target = findShulkerAutoAimTarget(player, host);
        }
        if (target == null || !host.hasLineOfSight(target)) {
            if (tryForwardSpecialAttack(host)) {
                host.getPersistentData().putLong(NEXT_ATTACK_TIME, gameTime + getAttackCooldown(host));
                host.swing(InteractionHand.MAIN_HAND, true);
            }
            return;
        }

        host.getPersistentData().putLong(NEXT_ATTACK_TIME, gameTime + getAttackCooldown(host));
        boolean hit;
        boolean vanillaMobAttack = false;
        if (trySpecialAttack(player, host, target)) {
            hit = true;
        } else if (host instanceof Mob mob && hasAttackDamage(host)) {
            vanillaMobAttack = true;
            holdTargetForModdedAttack(host, target);
            hit = mob.doHurtTarget(target) || tryAttributeAttack(host, target);
        } else {
            hit = tryAttributeAttack(host, target);
        }
        if (hit) {
            markProvokedByPossessedHost(host, target);
            ModCriteria.POSSESSED_HIT_ENTITY.trigger(player, host, target);
        }
        if (!vanillaMobAttack) {
            host.swing(InteractionHand.MAIN_HAND, true);
        }
    }

    @org.jetbrains.annotations.Nullable
    private static LivingEntity findShulkerAutoAimTarget(ServerPlayer player, LivingEntity host) {
        return host.level().getNearestEntity(
                LivingEntity.class,
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat()
                        .selector(candidate -> candidate != player && candidate != host),
                host,
                host.getX(),
                host.getEyeY(),
                host.getZ(),
                host.getBoundingBox().inflate(16.0D, 4.0D, 16.0D)
        );
    }

    static boolean tryAttributeAttack(LivingEntity host, LivingEntity target) {
        double attackDamage = attackDamageOrDefault(host, 1.0D);
        if (attackDamage <= 0.0D && host instanceof Mob) {
            return false;
        }

        float damage = (float) Math.max(1.0D, attackDamage);
        boolean hit = target.hurt(host.damageSources().mobAttack(host), damage);
        if (hit && target instanceof Mob sensor) {
            PossessionDetectionManager.attemptDetection(
                    host,
                    sensor,
                    PossessionDetectionManager.DetectionReason.ATTACKED
            );
        }
        return hit;
    }

    private static boolean tryForwardSpecialAttack(LivingEntity host) {
        EntityType<?> type = host.getType();
        if (type == EntityType.BLAZE) {
            startBlazeAttack(host, null);
            return true;
        }
        if (type == EntityType.GHAST) {
            shootLargeFireball(host, 1);
            return true;
        }
        if (type == EntityType.SNOW_GOLEM && host instanceof SnowGolem snowGolem) {
            shootSnowballForward(snowGolem);
            return true;
        }

        String alexPath = alexPath(type);
        if (alexPath == null) {
            return false;
        }
        if (alexPath.equals("sunbird")) {
            shootSmallFireball(host, 0.2D);
            return true;
        }
        if (alexPath.equals("straddler")) {
            shootLargeFireball(host, 1);
            return true;
        }
        if (alexPath.equals("guster")) {
            gustForward(host);
            return true;
        }
        return false;
    }

    private static void interact(ServerPlayer player, LivingEntity host) {
        long gameTime = host.level().getGameTime();
        if (host.getPersistentData().getLong(NEXT_INTERACT_TIME) > gameTime
                || ApiEvents.isActionCancelled(player, host, AbilityKey.ABILITY)
                || PossessionAbilityManager.tryUse(player, host, AbilityKey.ABILITY, NEXT_INTERACT_TIME)) {
            return;
        }
        EntityType<?> type = host.getType();
        if (type == EntityType.ENDERMAN) {
            if (blinkForward(host)) {
                host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 20L);
            }
            return;
        }
        if (host instanceof Axolotl axolotl) {
            if (playDead(axolotl)) {
                host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 600L);
            }
            return;
        }
        if (host instanceof Shulker shulker) {
            toggleShulkerPeek(shulker);
            host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 20L);
            return;
        }
        if (host instanceof Evoker evoker) {
            // beta.16: directInteract = Wololo (ціль-вівця в межах 16 блоків), інакше indirectInteract = Vex.
            if (findAttackTarget(player, host, 16.0D) instanceof net.minecraft.world.entity.animal.Sheep sheep
                    && sheep.getColor() == net.minecraft.world.item.DyeColor.BLUE
                    && host.hasLineOfSight(sheep)) {
                sheep.setColor(net.minecraft.world.item.DyeColor.RED);
                host.playSound(SoundEvents.EVOKER_PREPARE_WOLOLO, 1.0F, 1.0F);
                host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 140L);
                return;
            }
            summonVexes(evoker);
            host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 340L);
            return;
        }
        if (host instanceof SnowGolem snowGolem) {
            shootSnowballForward(snowGolem);
            host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 20L);
            return;
        }

        String alexPath = alexPath(type);
        if (alexPath == null) {
            return;
        }
        if (ALEX_TELEPORTERS.contains(alexPath) || alexPath.equals("farseer")) {
            if (blinkForward(host)) {
                host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 40L);
            }
            return;
        }
        if (alexPath.equals("guster")) {
            gustForward(host);
            host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 30L);
            return;
        }
        if (alexPath.equals("kangaroo")) {
            leapForward(host, 1.2D, 0.7D);
            host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 30L);
            return;
        }
        if (alexPath.equals("roadrunner") || alexPath.equals("gazelle")) {
            leapForward(host, 1.8D, 0.25D);
            host.getPersistentData().putLong(NEXT_INTERACT_TIME, gameTime + 40L);
        }
    }

    private static long getAttackCooldown(LivingEntity host) {
        EntityType<?> type = host.getType();
        String alexPath = alexPath(type);
        if (alexPath != null) {
            if (alexPath.equals("sunbird")
                    || alexPath.equals("guster")
                    || alexPath.equals("straddler")
                    || ALEX_TELEPORTERS.contains(alexPath)) {
                return 24L;
            }
            if (ALEX_HEAVY_ATTACKERS.contains(alexPath) || ALEX_LONG_REACH.contains(alexPath)) {
                return 22L;
            }
            if (ALEX_POISON_ATTACKERS.contains(alexPath) || ALEX_SLOWING_ATTACKERS.contains(alexPath)) {
                return 18L;
            }
        }
        if (type == EntityType.GHAST || type == EntityType.EVOKER) {
            return 30L;
        }
        if (type == EntityType.GUARDIAN || type == EntityType.ELDER_GUARDIAN) {
            return 80L;
        }
        if (type == EntityType.WITCH || type == EntityType.RAVAGER || type == EntityType.GOAT
                || type == EntityType.IRON_GOLEM || type == EntityType.POLAR_BEAR) {
            return 24L;
        }
        if (type == EntityType.SNOW_GOLEM) {
            return 20L;
        }
        if (type.is(ModTags.HUMANOID_SKELETONS) || type.is(ModTags.HUMANOID_ZOMBIES)) {
            return 20L;
        }
        if (type == EntityType.BLAZE || type == EntityType.LLAMA || type == EntityType.TRADER_LLAMA
                || type == EntityType.SHULKER) {
            return 20L;
        }
        if (type == EntityType.ENDERMAN) {
            return 80L;
        }
        return 10L;
    }

    private static double getAttackReach(LivingEntity host) {
        EntityType<?> type = host.getType();
        String alexPath = alexPath(type);
        if (alexPath != null) {
            if (alexPath.equals("sunbird") || alexPath.equals("guster") || alexPath.equals("straddler")) {
                return 15.0D;
            }
            if (alexPath.equals("crimson_mosquito") || alexPath.equals("tarantula_hawk")) {
                return 5.5D;
            }
            if (ALEX_LONG_REACH.contains(alexPath)) {
                return 6.5D;
            }
            if (alexPath.equals("elephant") || alexPath.equals("rhinoceros") || alexPath.equals("void_worm")) {
                return 7.5D;
            }
        }
        if (type == EntityType.GHAST) {
            return 32.0D;
        }
        if (type == EntityType.SHULKER) {
            return 16.0D;
        }
        if (type == EntityType.GUARDIAN || type == EntityType.ELDER_GUARDIAN
                || type == EntityType.EVOKER || type == EntityType.BLAZE) {
            return 15.0D;
        }
        if (type == EntityType.LLAMA || type == EntityType.TRADER_LLAMA) {
            return 10.0D;
        }
        if (type == EntityType.WITCH || type == EntityType.SNOW_GOLEM) {
            return 10.0D;
        }
        if (type == EntityType.IRON_GOLEM || type == EntityType.RAVAGER) {
            return 5.5D;
        }
        return 4.5D;
    }

    public static boolean trySpecialAttackForTest(ServerPlayer player, LivingEntity host, LivingEntity target) {
        return trySpecialAttack(player, host, target);
    }

    private static boolean trySpecialAttack(ServerPlayer player, LivingEntity host, LivingEntity target) {
        EntityType<?> type = host.getType();
        if (tryAlexMobsSpecialAttack(player, host, target, type)) {
            return true;
        }
        if (type == EntityType.BLAZE) {
            startBlazeAttack(host, target);
            return true;
        }
        if (type == EntityType.GHAST) {
            shootLargeFireball(host, 1);
            return true;
        }
        if ((type == EntityType.GUARDIAN || type == EntityType.ELDER_GUARDIAN)
                && host instanceof Guardian guardian) {
            startGuardianBeam(guardian, target);
            return true;
        }
        if (type == EntityType.EVOKER) {
            spawnEvokerFangs(host, target);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            return true;
        }
        if ((type == EntityType.WITCH || type == EntityType.SNOW_GOLEM)
                && host instanceof RangedAttackMob rangedAttackMob) {
            rangedAttackMob.performRangedAttack(target, 1.0F);
            return true;
        }
        if (type == EntityType.FROG && host instanceof Frog frog) {
            return frogTongueAttack(frog, target, player);
        }
        if (type == EntityType.PUFFERFISH && host instanceof Pufferfish pufferfish) {
            togglePufferfishInflation(pufferfish);
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, Math.max(0, pufferfish.getPuffState() - 1)));
            return target.hurt(player.damageSources().mobAttack(host), 2.0F + pufferfish.getPuffState());
        }
        if (type == EntityType.BEE || type == EntityType.CAVE_SPIDER) {
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 0));
            return target.hurt(player.damageSources().mobAttack(host), 2.0F);
        }
        if (type == EntityType.IRON_GOLEM) {
            knockTarget(host, target, 1.0D, 0.8D);
            return target.hurt(player.damageSources().mobAttack(host), 10.0F);
        }
        if (type == EntityType.POLAR_BEAR) {
            knockTarget(host, target, 1.0D, 0.35D);
            return target.hurt(player.damageSources().mobAttack(host), 6.0F);
        }
        if (type == EntityType.GOAT || type == EntityType.HOGLIN || type == EntityType.RAVAGER) {
            ramTowardTarget(host, target, type);
            knockTarget(host, target, type == EntityType.RAVAGER ? 1.8D : 1.2D, 0.45D);
            return target.hurt(player.damageSources().mobAttack(host), type == EntityType.RAVAGER ? 9.0F : 6.0F);
        }
        if ((type == EntityType.LLAMA || type == EntityType.TRADER_LLAMA) && host instanceof Llama llama) {
            spawnLlamaSpit(llama, target);
            return true;
        }
        if (type == EntityType.SHULKER && host instanceof Shulker shulker) {
            host.level().addFreshEntity(new ShulkerBullet(
                    host.level(),
                    shulker,
                    target,
                    shulker.getAttachFace().getAxis()
            ));
            host.level().playSound(
                    null,
                    host.blockPosition(),
                    SoundEvents.SHULKER_SHOOT,
                    SoundSource.HOSTILE,
                    2.0F,
                    (host.getRandom().nextFloat() - host.getRandom().nextFloat()) * 0.2F + 1.0F
            );
            return true;
        }
        return false;
    }

    private static boolean tryAlexMobsSpecialAttack(ServerPlayer player,
                                                    LivingEntity host,
                                                    LivingEntity target,
                                                    EntityType<?> type) {
        String path = alexPath(type);
        if (path == null) {
            return false;
        }

        triggerAlexAttackCue(host, path);
        if (path.equals("sunbird")) {
            shootSmallFireball(host, 0.2D);
            return true;
        }
        if (path.equals("straddler")) {
            shootLargeFireball(host, 1);
            return true;
        }
        if (path.equals("guster")) {
            knockTarget(host, target, 1.6D, 0.6D);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
            return target.hurt(player.damageSources().mobAttack(host), alexAttackDamage(host, 4.0F));
        }
        if (path.equals("kangaroo")) {
            triggerAlexAnimation(host, host.getRandom().nextBoolean() ? "ANIMATION_KICK" : "ANIMATION_PUNCH_R");
            knockTarget(host, target, 1.05D, 0.8D);
            return target.hurt(player.damageSources().mobAttack(host), alexAttackDamage(host, 3.0F));
        }
        if (ALEX_TELEPORTERS.contains(path)) {
            blinkNearTarget(host, target);
            return target.hurt(player.damageSources().mobAttack(host), alexAttackDamage(host, 3.0F));
        }

        boolean handled = false;
        if (ALEX_POISON_ATTACKERS.contains(path)) {
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, path.equals("rattlesnake") ? 1 : 0));
            handled = true;
        }
        if (ALEX_SLOWING_ATTACKERS.contains(path)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            handled = true;
        }
        if (path.equals("skunk")) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
            handled = true;
        }
        if (path.equals("soul_vulture")) {
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0));
            handled = true;
        }
        if (path.equals("crimson_mosquito")) {
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
            host.heal(2.0F);
            handled = true;
        }
        if (path.equals("cachalot_whale") || path.equals("orca")) {
            knockTarget(host, target, 1.2D, 0.15D);
            target.setDeltaMovement(target.getDeltaMovement().add(0.0D, -0.25D, 0.0D));
            handled = true;
        }
        if (path.equals("alligator_snapping_turtle")
                || path.equals("anaconda")
                || path.equals("crocodile")
                || path.equals("giant_squid")
                || path.equals("mimic_octopus")) {
            pullTargetToHost(host, target, 0.85D);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            handled = true;
        }
        if (path.equals("froststalker")) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 2));
            target.setTicksFrozen(Math.min(target.getTicksRequiredToFreeze() + 60, target.getTicksFrozen() + 80));
            handled = true;
        }
        if (path.equals("skreecher")) {
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            handled = true;
        }
        if (ALEX_CHARGING_ATTACKERS.contains(path)) {
            ramTowardTarget(host, target, type);
            handled = true;
        }
        if (ALEX_HEAVY_ATTACKERS.contains(path)) {
            knockTarget(host, target, heavyKnockback(path), heavyLift(path));
            handled = true;
        }

        if (!handled) {
            return false;
        }
        return target.hurt(player.damageSources().mobAttack(host), alexAttackDamage(host, 2.0F));
    }

    // У пасивних мобів (корова тощо) атрибута немає: getAttributeValue кинув би виняток.
    private static boolean hasAttackDamage(LivingEntity host) {
        return host.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE);
    }

    private static double attackDamageOrDefault(LivingEntity host, double fallback) {
        return hasAttackDamage(host) ? host.getAttributeValue(Attributes.ATTACK_DAMAGE) : fallback;
    }

    private static float alexAttackDamage(LivingEntity host, float fallback) {
        return (float) Math.max(fallback, attackDamageOrDefault(host, fallback));
    }

    private static double heavyKnockback(String path) {
        if (path.equals("rhinoceros") || path.equals("elephant") || path.equals("void_worm")) {
            return 1.8D;
        }
        if (path.equals("bison") || path.equals("tusklin") || path.equals("laviathan")) {
            return 1.4D;
        }
        return 1.0D;
    }

    private static double heavyLift(String path) {
        if (path.equals("kangaroo") || path.equals("mantis_shrimp")) {
            return 0.8D;
        }
        if (path.equals("rhinoceros") || path.equals("elephant")) {
            return 0.55D;
        }
        return 0.35D;
    }

    private static void shootSmallFireball(LivingEntity host, double spread) {
        Vec3 direction = host.getLookAngle().scale(10.0D);
        spawnSmallFireball(host, direction, spread);
    }

    private static void startBlazeAttack(LivingEntity host, LivingEntity target) {
        if (!(host instanceof Blaze)) {
            return;
        }
        CompoundTag data = host.getPersistentData();
        long gameTime = host.level().getGameTime();
        if (data.getInt(BLAZE_ATTACK_STEP) > 0 || data.getLong(BLAZE_ATTACK_TIME) > gameTime) {
            return;
        }

        data.putInt(BLAZE_ATTACK_STEP, 1);
        data.putLong(BLAZE_ATTACK_TIME, gameTime + 60L);
        if (target != null) {
            data.putUUID(BLAZE_ATTACK_TARGET, target.getUUID());
            data.putBoolean(BLAZE_ATTACK_FORWARD, false);
        } else {
            data.remove(BLAZE_ATTACK_TARGET);
            data.putBoolean(BLAZE_ATTACK_FORWARD, true);
        }
        setBlazeCharged(host, true);
    }

    private static void processBlazeAttack(LivingEntity host) {
        if (!(host instanceof Blaze)) {
            return;
        }
        CompoundTag data = host.getPersistentData();
        int step = data.getInt(BLAZE_ATTACK_STEP);
        if (step <= 0) {
            return;
        }

        long gameTime = host.level().getGameTime();
        if (data.getLong(BLAZE_ATTACK_TIME) > gameTime) {
            return;
        }

        if (step <= 3) {
            LivingEntity target = findBlazeTarget(host, data);
            if (target != null) {
                lookAt(host, target);
                shootSmallFireballAt(host, target, 0.25D);
            } else if (data.getBoolean(BLAZE_ATTACK_FORWARD)) {
                shootSmallFireball(host, 0.25D);
            } else {
                endBlazeAttack(host, 20L);
                return;
            }
            data.putInt(BLAZE_ATTACK_STEP, step + 1);
            data.putLong(BLAZE_ATTACK_TIME, gameTime + 6L);
            setBlazeCharged(host, true);
            return;
        }

        endBlazeAttack(host, 100L);
    }

    private static LivingEntity findBlazeTarget(LivingEntity host, CompoundTag data) {
        if (!data.hasUUID(BLAZE_ATTACK_TARGET) || host.getServer() == null) {
            return null;
        }
        UUID targetId = data.getUUID(BLAZE_ATTACK_TARGET);
        for (ServerLevel level : host.getServer().getAllLevels()) {
            Entity entity = level.getEntity(targetId);
            if (entity instanceof LivingEntity living && living.isAlive() && host.hasLineOfSight(living)) {
                return living;
            }
        }
        return null;
    }

    private static void shootSmallFireballAt(LivingEntity host, LivingEntity target, double spread) {
        Vec3 origin = fireballSpawnPosition(host, host.getLookAngle());
        double dx = target.getX() - origin.x;
        double dy = target.getY(0.5D) - origin.y;
        double dz = target.getZ() - origin.z;
        spawnSmallFireball(host, new Vec3(dx, dy, dz), spread);
    }

    private static void spawnSmallFireball(LivingEntity host, Vec3 direction, double spread) {
        Vec3 normalized = direction.lengthSqr() > 1.0E-7D ? direction.normalize() : host.getLookAngle();
        SmallFireball fireball = new SmallFireball(host.level(), host, new Vec3(direction.x + host.getRandom().nextGaussian() * spread, direction.y, direction.z + host.getRandom().nextGaussian() * spread));
        Vec3 origin = fireballSpawnPosition(host, normalized);
        fireball.setPos(origin.x, origin.y, origin.z);
        host.level().addFreshEntity(fireball);
        host.level().levelEvent(null, 1018, host.blockPosition(), 0);
    }

    private static Vec3 fireballSpawnPosition(LivingEntity host, Vec3 direction) {
        Vec3 normalized = direction.lengthSqr() > 1.0E-7D ? direction.normalize() : host.getLookAngle();
        double forwardOffset = host.getBbWidth() * 0.5D + 1.0D;
        return new Vec3(
                host.getX() + normalized.x * forwardOffset,
                host.getY() + host.getBbHeight() * 0.5D + 0.5D + normalized.y * 0.5D,
                host.getZ() + normalized.z * forwardOffset
        );
    }

    private static void lookAt(LivingEntity host, LivingEntity target) {
        Vec3 delta = target.getEyePosition().subtract(host.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yRot = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0D);
        float xRot = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        host.setYRot(yRot);
        host.setYHeadRot(yRot);
        host.yBodyRot = yRot;
        host.setXRot(xRot);
    }

    private static void endBlazeAttack(LivingEntity host, long cooldownTicks) {
        CompoundTag data = host.getPersistentData();
        data.putLong(BLAZE_ATTACK_TIME, host.level().getGameTime() + cooldownTicks);
        data.remove(BLAZE_ATTACK_STEP);
        data.remove(BLAZE_ATTACK_TARGET);
        data.remove(BLAZE_ATTACK_FORWARD);
        setBlazeCharged(host, false);
    }

    private static void setBlazeCharged(LivingEntity host, boolean charged) {
        if (host instanceof Blaze) {
            ((BlazeAccessor) host).requiemunofficial$setCharged(charged);
        }
    }

    private static void shootLargeFireball(LivingEntity host, int explosionPower) {
        Vec3 look = host.getLookAngle();
        Vec3 direction = look.scale(10.0D);
        LargeFireball fireball = new LargeFireball(host.level(), host, new Vec3(direction.x, direction.y, direction.z), explosionPower);
        fireball.setPos(
                host.getX() + look.x * 2.0D,
                host.getY() + host.getBbHeight() * 0.5D + 0.5D,
                host.getZ() + look.z * 2.0D
        );
        host.level().addFreshEntity(fireball);
    }

    private static void gustForward(LivingEntity host) {
        Vec3 look = host.getLookAngle().normalize();
        AABB area = host.getBoundingBox().inflate(6.0D);
        for (LivingEntity target : host.level().getEntitiesOfClass(LivingEntity.class, area, entity -> entity != host && entity.isAlive())) {
            Vec3 offset = target.position().subtract(host.position());
            if (offset.lengthSqr() < 1.0E-4D || offset.normalize().dot(look) < 0.45D) {
                continue;
            }
            target.push(look.x * 1.1D, 0.35D, look.z * 1.1D);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
            target.hasImpulse = true;
        }
        host.level().playSound(null, host.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 1.0F, 0.75F);
        if (host.level() instanceof ServerLevel level) {
            level.sendParticles(
                    ParticleTypes.CLOUD,
                    host.getX() + look.x,
                    host.getY() + host.getBbHeight() * 0.5D,
                    host.getZ() + look.z,
                    24,
                    0.4D,
                    0.4D,
                    0.4D,
                    0.08D
            );
        }
    }

    /** Тілом рухає гравець: швидкість самого тіла наступної ж миті замінилася б швидкістю гравця. */
    private static void launchHost(LivingEntity host, Vec3 motion) {
        ServerPlayer player = beta16Possessor(host);
        LivingEntity body = player == null ? host : player;
        body.setDeltaMovement(motion);
        body.hasImpulse = true;
        if (player != null) {
            player.fallDistance = 0.0F;
            if (player.connection != null) {
                player.connection.send(new ClientboundSetEntityMotionPacket(player));
            }
        }
    }

    private static void leapForward(LivingEntity host, double horizontal, double vertical) {
        Vec3 look = host.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        if (flat.lengthSqr() < 1.0E-4D) {
            return;
        }
        flat = flat.normalize();
        launchHost(host, new Vec3(flat.x * horizontal, vertical, flat.z * horizontal));
        host.fallDistance = 0.0F;
    }

    private static void pullTargetToHost(LivingEntity host, LivingEntity target, double strength) {
        Vec3 pull = target.position().vectorTo(host.position());
        if (pull.lengthSqr() < 1.0E-4D) {
            return;
        }
        Vec3 current = target.getDeltaMovement();
        Vec3 impulse = pull.normalize().scale(strength);
        target.setDeltaMovement(current.add(impulse.x, Math.max(0.05D, impulse.y), impulse.z));
        target.hasImpulse = true;
    }

    private static void blinkNearTarget(LivingEntity host, LivingEntity target) {
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 away = host.position().subtract(target.position());
        if (away.lengthSqr() < 1.0E-4D) {
            away = target.getLookAngle().reverse();
        }
        away = away.normalize();
        BlockPos targetPos = BlockPos.containing(target.position().add(away.scale(1.8D)));
        for (BlockPos candidate : BlockPos.betweenClosed(targetPos.offset(-1, -1, -1), targetPos.offset(1, 1, 1))) {
            if (!canStandAt(level, host, candidate)) {
                continue;
            }
            teleportControlledBody(host, candidate.getX() + 0.5D, candidate.getY(), candidate.getZ() + 0.5D);
            host.level().playSound(null, host.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
            return;
        }
    }

    private static boolean playDead(Axolotl axolotl) {
        float missingHealth = axolotl.getMaxHealth() - axolotl.getHealth();
        if (missingHealth <= 0.0F) {
            return false;
        }
        AttributeInstance speed = axolotl.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(AXOLOTL_PLAYING_DEAD_SLOWDOWN);
            speed.addTransientModifier(new AttributeModifier(
                    AXOLOTL_PLAYING_DEAD_SLOWDOWN,
                    -0.9D,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
            ));
        }
        axolotl.setPlayingDead(true);
        axolotl.addEffect(new MobEffectInstance(
                MobEffects.REGENERATION,
                AXOLOTL_PLAYING_DEAD_TICKS,
                0,
                true,
                false,
                false
        ));
        axolotl.getPersistentData().putLong(
                AXOLOTL_PLAYING_DEAD_END_TIME,
                axolotl.level().getGameTime() + AXOLOTL_PLAYING_DEAD_TICKS
        );
        return true;
    }

    private static void toggleShulkerPeek(Shulker shulker) {
        int nextAmount = shulker.getClientPeekAmount(1.0F) > 0.0F ? 0 : 100;
        ((ShulkerAccessor) shulker).requiemunofficial$setRawPeekAmount(nextAmount);
    }

    private static void summonVexes(Evoker evoker) {
        if (!(evoker.level() instanceof ServerLevel level)) {
            return;
        }
        level.playSound(
                null,
                evoker.blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL,
                SoundSource.HOSTILE,
                1.0F,
                1.0F
        );

        for (int i = 0; i < 3; i++) {
            BlockPos pos = evoker.blockPosition().offset(
                    -2 + evoker.getRandom().nextInt(5),
                    1,
                    -2 + evoker.getRandom().nextInt(5)
            );
            Vex vex = new Vex(EntityType.VEX, level);
            vex.moveTo(pos, 0.0F, 0.0F);
            vex.setOwner(evoker);
            vex.setBoundOrigin(evoker.blockPosition());
            vex.setLimitedLife(20 * (30 + evoker.getRandom().nextInt(90)));
            level.addFreshEntity(vex);
        }
    }

    private static void shootSnowballForward(SnowGolem snowGolem) {
        Snowball snowball = new Snowball(snowGolem.level(), snowGolem);
        snowball.shootFromRotation(snowGolem, snowGolem.getXRot(), snowGolem.getYRot(), 0.0F, 1.5F, 1.0F);
        snowGolem.level().playSound(
                null,
                snowGolem.blockPosition(),
                SoundEvents.SNOW_GOLEM_SHOOT,
                SoundSource.HOSTILE,
                1.0F,
                1.0F / (snowGolem.getRandom().nextFloat() * 0.4F + 0.8F)
        );
        snowGolem.level().addFreshEntity(snowball);
    }

    private static void shootSkeletonArrowForward(LivingEntity host) {
        Arrow arrow = new Arrow(host.level(), host, new ItemStack(Items.ARROW), null);
        arrow.setBaseDamage(Math.max(2.0D, attackDamageOrDefault(host, 2.0D)));
        arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        arrow.setPos(host.getX(), host.getEyeY() - 0.1D, host.getZ());
        arrow.shootFromRotation(host, host.getXRot(), host.getYRot(), 0.0F, 1.6F, 6.0F);
        host.level().playSound(
                null,
                host.blockPosition(),
                SoundEvents.SKELETON_SHOOT,
                SoundSource.HOSTILE,
                1.0F,
                1.0F / (host.getRandom().nextFloat() * 0.4F + 0.8F)
        );
        host.level().addFreshEntity(arrow);
    }

    private static void shootSkeletonArrowAt(LivingEntity host, LivingEntity target) {
        Arrow arrow = new Arrow(host.level(), host, new ItemStack(Items.ARROW), null);
        arrow.setBaseDamage(Math.max(2.0D, attackDamageOrDefault(host, 2.0D)));
        arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        arrow.setPos(host.getX(), host.getEyeY() - 0.1D, host.getZ());
        double x = target.getX() - host.getX();
        double y = target.getY(0.3333333333333333D) - arrow.getY();
        double z = target.getZ() - host.getZ();
        double horizontal = Math.sqrt(x * x + z * z);
        arrow.shoot(x, y + horizontal * 0.2D, z, 1.6F, 6.0F);
        host.level().playSound(
                null,
                host.blockPosition(),
                SoundEvents.SKELETON_SHOOT,
                SoundSource.HOSTILE,
                1.0F,
                1.0F / (host.getRandom().nextFloat() * 0.4F + 0.8F)
        );
        host.level().addFreshEntity(arrow);
    }

    private static void processBodyInteractions(LivingEntity host) {
        if (host instanceof Axolotl axolotl
                && axolotl.getPersistentData().contains(AXOLOTL_PLAYING_DEAD_END_TIME)
                && axolotl.level().getGameTime() >= axolotl.getPersistentData().getLong(AXOLOTL_PLAYING_DEAD_END_TIME)) {
            axolotl.setPlayingDead(false);
            AttributeInstance speed = axolotl.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                speed.removeModifier(AXOLOTL_PLAYING_DEAD_SLOWDOWN);
            }
            axolotl.getPersistentData().remove(AXOLOTL_PLAYING_DEAD_END_TIME);
        }

        // Ванільний WaterAnimal#baseTick (handleAirSupply) не залежить від NoAI і вже душить рибу
        // на суші; власне пересихання лишаємо тільки тілам, де ванільна логіка вимкнена NoAI.
        if (shouldDryOutWhenPossessed(host)
                && !hasVanillaLandSuffocation(host)
                && !host.isInWaterRainOrBubble()
                && host.level().getGameTime() % 20L == 0L) {
            host.hurt(host.damageSources().dryOut(), 1.0F);
        }

        // LivingEntity#aiStep сам шкодить isSensitiveToWater-тілам (blaze, strider) навіть з NoAI.
        if (isWaterHurtBody(host.getType())
                && !host.isSensitiveToWater()
                && host.isInWaterRainOrBubble()
                && host.level().getGameTime() % 20L == 0L) {
            host.hurt(host.damageSources().drown(), 1.0F);
        }
    }

    private static boolean hasVanillaLandSuffocation(LivingEntity host) {
        // Dolphin перевизначає handleAirSupply, а його пересихання в tick() вимкнене NoAI.
        return host instanceof net.minecraft.world.entity.animal.WaterAnimal
                && !(host instanceof net.minecraft.world.entity.animal.Dolphin)
                && "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getNamespace());
    }

    private static boolean shouldDryOutWhenPossessed(LivingEntity host) {
        EntityMobilityManager.MobilityProfile mobility = EntityMobilityManager.get(host);
        return mobility.flopsOnLand()
                || (mobility.swimMode() == EntityMobilityManager.MobilityMode.FORCED
                && isAlexBody(host.getType(), ALEX_AQUATIC));
    }

    private static void clearPossessedDisguiseTargets(ServerPlayer player, LivingEntity host) {
        AABB searchBox = host.getBoundingBox().inflate(32.0D);
        for (Monster mob : host.level().getEntitiesOfClass(Monster.class, searchBox, mob -> mob.isAlive())) {
            LivingEntity target = mob.getTarget();
            if ((target == host || target == player) && !canMonsterTargetPossessedHost(mob, host)) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }
    }

    private static void rememberExistingHostility(LivingEntity host) {
        for (Monster monster : host.level().getEntitiesOfClass(Monster.class,
                host.getBoundingBox().inflate(32.0D), mob -> mob != host && mob.isAlive())) {
            LivingEntity previousTarget = monster.getTarget();
            if (previousTarget != host) {
                continue;
            }
            monster.getPersistentData().putUUID(PROVOKED_BY_POSSESSED_HOST, host.getUUID());
            monster.getPersistentData().putLong(PROVOKED_BY_POSSESSED_HOST_UNTIL, Long.MAX_VALUE);
        }
    }

    private static boolean shouldCancelPossessedTarget(LivingEntity attacker, LivingEntity target) {
        if (!(attacker instanceof Monster monster)) {
            return false;
        }

        if (getPossessor(target) != null) {
            return !wasProvokedByPossessedHost(monster, target);
        }

        if (target instanceof ServerPlayer player) {
            UUID hostId = SoulManager.getPossessedEntityId(player);
            LivingEntity host = hostId == null ? null : findHost(player, hostId);
            return host != null && !wasProvokedByPossessedHost(monster, host);
        }
        return false;
    }

    public static boolean shouldCancelTargetForTest(LivingEntity attacker, LivingEntity target) {
        return shouldCancelPossessedTarget(attacker, target);
    }

    private static boolean canMonsterTargetPossessedHost(Monster monster, LivingEntity host) {
        return wasProvokedByPossessedHost(monster, host);
    }

    public static void markProvokedByPossessedHost(LivingEntity host, LivingEntity target) {
        markDetectedByPossessedHost(host, target);
        if (target instanceof Monster && getPossessor(host) != null) {
            target.getPersistentData().putLong(PROVOKED_BY_POSSESSED_HOST_UNTIL, Long.MAX_VALUE);
        }
    }

    static void markDetectedByPossessedHost(LivingEntity host, LivingEntity target) {
        if (!(target instanceof Monster monster)
                || getPossessor(host) == null) {
            return;
        }

        monster.getPersistentData().putUUID(PROVOKED_BY_POSSESSED_HOST, host.getUUID());
        monster.getPersistentData().putLong(
                PROVOKED_BY_POSSESSED_HOST_UNTIL,
                monster.level().getGameTime() + POSSESSED_HOST_PROVOKE_TICKS
        );
        monster.setTarget(host);
    }

    public static void markProvokedByPossessedHostForTest(LivingEntity host, LivingEntity target) {
        markProvokedByPossessedHost(host, target);
    }

    private static boolean wasProvokedByPossessedHost(Monster monster, LivingEntity host) {
        if (!monster.getPersistentData().hasUUID(PROVOKED_BY_POSSESSED_HOST)
                || !monster.getPersistentData().getUUID(PROVOKED_BY_POSSESSED_HOST).equals(host.getUUID())) {
            return false;
        }

        if (monster.level().getGameTime() <= monster.getPersistentData().getLong(PROVOKED_BY_POSSESSED_HOST_UNTIL)) {
            return true;
        }

        monster.getPersistentData().remove(PROVOKED_BY_POSSESSED_HOST);
        monster.getPersistentData().remove(PROVOKED_BY_POSSESSED_HOST_UNTIL);
        return false;
    }

    private static boolean frogTongueAttack(Frog frog, LivingEntity target, ServerPlayer player) {
        frog.setTongueTarget(target);
        frog.setPose(Pose.USING_TONGUE);
        Vec3 pull = target.position().vectorTo(frog.position());
        if (pull.lengthSqr() > 1.0E-4D) {
            target.setDeltaMovement(pull.normalize().scale(0.75D));
            target.hasImpulse = true;
        }
        frog.level().playSound(
                null,
                frog.blockPosition(),
                SoundEvents.FROG_TONGUE,
                SoundSource.NEUTRAL,
                2.0F,
                1.0F
        );
        boolean hit = target.hurt(player.damageSources().mobAttack(frog),
                Frog.canEat(target) ? 10.0F : 1.0F);
        frog.level().playSound(
                null,
                frog.blockPosition(),
                SoundEvents.FROG_EAT,
                SoundSource.NEUTRAL,
                2.0F,
                1.0F
        );
        frog.eraseTongueTarget();
        frog.setPose(Pose.STANDING);
        return hit;
    }

    private static void togglePufferfishInflation(Pufferfish pufferfish) {
        int nextState = pufferfish.getPuffState() == Pufferfish.STATE_FULL
                ? Pufferfish.STATE_SMALL
                : Pufferfish.STATE_FULL;
        pufferfish.setPuffState(nextState);
        pufferfish.level().playSound(
                null,
                pufferfish.blockPosition(),
                nextState == Pufferfish.STATE_FULL
                        ? SoundEvents.PUFFER_FISH_BLOW_UP
                        : SoundEvents.PUFFER_FISH_BLOW_OUT,
                SoundSource.NEUTRAL,
                1.0F,
                1.0F
        );
    }

    private static void ramTowardTarget(LivingEntity host, LivingEntity target, EntityType<?> type) {
        Vec3 direction = target.position().subtract(host.position());
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = host.getLookAngle();
        }
        direction = direction.normalize();
        double speed = type == EntityType.RAVAGER ? 1.6D : type == EntityType.HOGLIN ? 1.25D : 1.05D;
        launchHost(host, new Vec3(direction.x * speed, Math.max(host.getDeltaMovement().y, 0.05D), direction.z * speed));
        if (type == EntityType.GOAT) {
            host.level().playSound(
                    null,
                    host.blockPosition(),
                    SoundEvents.GOAT_RAM_IMPACT,
                    SoundSource.HOSTILE,
                    1.0F,
                    1.0F
            );
        }
    }

    private static void startGuardianBeam(Guardian guardian, LivingEntity target) {
        ((GuardianAccessor) guardian).requiemunofficial$setActiveAttackTarget(target.getId());
        guardian.getPersistentData().putUUID(GUARDIAN_BEAM_TARGET, target.getUUID());
        guardian.getPersistentData().putLong(
                GUARDIAN_BEAM_END_TIME,
                guardian.level().getGameTime() + GUARDIAN_BEAM_WARMUP_TICKS
        );
        guardian.level().playSound(
                null,
                guardian.blockPosition(),
                SoundEvents.GUARDIAN_ATTACK,
                SoundSource.HOSTILE,
                1.0F,
                1.0F
        );
    }

    private static void processGuardianBeam(ServerPlayer player, LivingEntity host) {
        if (!(host instanceof Guardian guardian)) {
            return;
        }
        if (!guardian.getPersistentData().hasUUID(GUARDIAN_BEAM_TARGET)) {
            return;
        }
        long endTime = guardian.getPersistentData().getLong(GUARDIAN_BEAM_END_TIME);
        if (guardian.level().getGameTime() < endTime) {
            return;
        }

        LivingEntity target = findHost(player, guardian.getPersistentData().getUUID(GUARDIAN_BEAM_TARGET));
        clearGuardianBeam(guardian);
        if (target == null || !target.isAlive() || !guardian.hasLineOfSight(target)) {
            return;
        }

        float damage = guardian.getType() == EntityType.ELDER_GUARDIAN ? 8.0F : 6.0F;
        if (target.hurt(player.damageSources().indirectMagic(guardian, player), damage)) {
            ModCriteria.POSSESSED_HIT_ENTITY.trigger(player, guardian, target);
        }
    }

    private static void clearGuardianBeam(Guardian guardian) {
        ((GuardianAccessor) guardian).requiemunofficial$setActiveAttackTarget(0);
        guardian.getPersistentData().remove(GUARDIAN_BEAM_TARGET);
        guardian.getPersistentData().remove(GUARDIAN_BEAM_END_TIME);
    }

    private static void spawnLlamaSpit(Llama llama, LivingEntity target) {
        LlamaSpit spit = new LlamaSpit(llama.level(), llama);
        double x = target.getX() - llama.getX();
        double y = target.getY(0.3333333333333333D) - spit.getY();
        double z = target.getZ() - llama.getZ();
        double horizontal = Math.sqrt(x * x + z * z) * 0.2D;
        spit.shoot(x, y + horizontal, z, 1.5F, 10.0F);
        llama.level().playSound(
                null,
                llama.blockPosition(),
                SoundEvents.LLAMA_SPIT,
                SoundSource.HOSTILE,
                1.0F,
                1.0F
        );
        llama.level().addFreshEntity(spit);
    }

    private static void spawnEvokerFangs(LivingEntity host, LivingEntity target) {
        double minY = Math.min(target.getY(), host.getY());
        double maxY = Math.max(target.getY(), host.getY()) + 1.0D;
        float yaw = (float) Math.atan2(target.getZ() - host.getZ(), target.getX() - host.getX());
        int delay = 0;

        for (int i = 0; i < 5; i++) {
            double distance = 1.25D * (i + 1);
            double x = host.getX() + Math.cos(yaw) * distance;
            double z = host.getZ() + Math.sin(yaw) * distance;
            spawnFang(host, x, z, minY, maxY, yaw, delay);
            delay += 2;
        }
    }

    private static void spawnFang(LivingEntity host, double x, double z, double minY,
                                  double maxY, float yaw, int warmupDelay) {
        BlockPos pos = BlockPos.containing(x, maxY, z);
        boolean foundGround = false;
        double y = 0.0D;

        do {
            BlockPos below = pos.below();
            if (host.level().getBlockState(below).isFaceSturdy(host.level(), below, Direction.UP)) {
                if (!host.level().isEmptyBlock(pos)) {
                    y = host.level().getBlockState(pos)
                            .getCollisionShape(host.level(), pos)
                            .max(Direction.Axis.Y);
                }
                foundGround = true;
                break;
            }
            pos = pos.below();
        } while (pos.getY() >= Math.floor(minY) - 1);

        if (foundGround) {
            host.level().addFreshEntity(new EvokerFangs(
                    host.level(),
                    x,
                    pos.getY() + y,
                    z,
                    yaw,
                    warmupDelay,
                    host
            ));
        }
    }

    private static void applyHostPassiveTraits(ServerPlayer player, LivingEntity host) {
        EntityType<?> type = host.getType();
        if (hasNightVision(type)) {
            boolean owned = HOST_NIGHT_VISION_OWNED.contains(player.getUUID());
            // Якщо гравець вже має чужий нічний зір (зілля/маяк) і ми його не накладали —
            // не чіпаємо його взагалі (ні не продовжуємо, ні при виході не знімаємо).
            // Своє (або відсутнє) накладаємо й трекаємо, щоб прибрати лише наше.
            if (owned || !player.hasEffect(MobEffects.NIGHT_VISION)) {
                HOST_NIGHT_VISION_OWNED.add(player.getUUID());
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, HOST_NIGHT_VISION_DURATION, 0, true, false, false));
            }
        }
        if (hasUnderwaterVision(type)) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 260, 0, true, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 260, 0, true, false, false));
        }
        if (canBodyBreatheUnderwater(type)) {
            host.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 260, 0, true, false, false));
        }
        if (hasFireVision(type)) {
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 260, 0, true, false, false));
            host.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 260, 0, true, false, false));
        }
        if (type == EntityType.CHICKEN || type == EntityType.PARROT || type == EntityType.ALLAY
                || type == EntityType.BAT || type == EntityType.BEE
                || EntityMobilityManager.get(type).canFly()) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, true, false, false));
        }
    }

    private static boolean hasNightVision(EntityType<?> type) {
        return type.is(ModTags.NIGHT_EYED)
                || isAlexBody(type, ALEX_NIGHT_EYED)
                || type == EntityType.BAT
                || type == EntityType.CAT
                || type == EntityType.CAVE_SPIDER
                || type == EntityType.ENDERMAN
                || type == EntityType.ENDERMITE
                || type == EntityType.FOX
                || type == EntityType.OCELOT
                || type == EntityType.PIGLIN
                || type == EntityType.PIGLIN_BRUTE
                || type == EntityType.SILVERFISH
                || type == EntityType.SPIDER
                || type == EntityType.VEX
                || type == EntityType.WOLF;
    }

    private static boolean hasUnderwaterVision(EntityType<?> type) {
        return type.is(ModTags.UNDERWATER_VISION)
                || isAlexBody(type, ALEX_AQUATIC)
                || type == EntityType.COD
                || type == EntityType.DOLPHIN
                || type == EntityType.GLOW_SQUID
                || type == EntityType.GUARDIAN
                || type == EntityType.PUFFERFISH
                || type == EntityType.SALMON
                || type == EntityType.SQUID
                || type == EntityType.TADPOLE
                || type == EntityType.TROPICAL_FISH
                || type == EntityType.TURTLE;
    }

    private static boolean canBodyBreatheUnderwater(EntityType<?> type) {
        if (type.is(ModTags.WATER_BREATHING)) {
            return true;
        }
        String alexPath = alexPath(type);
        if (alexPath != null) {
            return ALEX_WATER_BREATHERS.contains(alexPath);
        }
        return type == EntityType.AXOLOTL
                || type == EntityType.COD
                || type == EntityType.DROWNED
                || type == EntityType.GLOW_SQUID
                || type == EntityType.GUARDIAN
                || type == EntityType.PUFFERFISH
                || type == EntityType.SALMON
                || type == EntityType.SQUID
                || type == EntityType.TADPOLE
                || type == EntityType.TROPICAL_FISH;
    }

    private static boolean hasFireVision(EntityType<?> type) {
        return isFireproofBody(type)
                || type == EntityType.BLAZE
                || type == EntityType.MAGMA_CUBE
                || type == EntityType.STRIDER;
    }

    private static boolean isFireproofBody(EntityType<?> type) {
        return type.is(ModTags.FIRE_IMMUNE) || isAlexBody(type, ALEX_FIREPROOF);
    }

    private static boolean isWaterHurtBody(EntityType<?> type) {
        return type == EntityType.BLAZE
                || type == EntityType.STRIDER
                || type.is(ModTags.WATER_HURT)
                || isAlexBody(type, ALEX_WATER_HURT);
    }

    private static boolean isAlexBody(EntityType<?> type, Set<String> paths) {
        String path = alexPath(type);
        return path != null && paths.contains(path);
    }

    private static String alexPath(EntityType<?> type) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return "alexsmobs".equals(id.getNamespace()) ? id.getPath() : null;
    }

    private static void startAlexJump(LivingEntity host) {
        String path = alexPath(host.getType());
        if (!"kangaroo".equals(path) && !"jerboa".equals(path)) {
            return;
        }
        invokeNoArg(host, "startJumping");
    }

    private static void syncAlexMovementSpeed(LivingEntity host, double speed) {
        String path = alexPath(host.getType());
        if (!"kangaroo".equals(path) && !"jerboa".equals(path)) {
            return;
        }
        try {
            host.getClass().getMethod("setMovementSpeed", double.class).invoke(host, speed);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static void triggerAlexAttackCue(LivingEntity host, String path) {
        switch (path) {
            case "anteater" -> triggerAlexAnimation(host, "ANIMATION_SLASH_R", "ANIMATION_SLASH_L");
            case "bison" -> triggerAlexAnimation(host, "ANIMATION_ATTACK", "ANIMATION_PREPARE_CHARGE");
            case "bunfungus" -> triggerAlexAnimation(host, "ANIMATION_SLAM", "ANIMATION_BELLY");
            case "capuchin_monkey" -> triggerAlexAnimation(host, "ANIMATION_THROW", "ANIMATION_SCRATCH");
            case "catfish" -> invokeNoArg(host, "spit");
            case "crimson_mosquito" -> invokeNoArg(host, "setupShooting");
            case "crocodile" -> triggerAlexAnimation(host, "ANIMATION_LUNGE", "ANIMATION_DEATHROLL");
            case "dropbear" -> triggerAlexAnimation(host, "ANIMATION_BITE", "ANIMATION_SWIPE_R", "ANIMATION_SWIPE_L");
            case "elephant" -> triggerAlexAnimation(host, "ANIMATION_STOMP", "ANIMATION_FLING");
            case "emu" -> triggerAlexAnimation(host, "ANIMATION_SCRATCH");
            case "endergrade" -> invokeNoArg(host, "bite");
            case "frilled_shark" -> triggerAlexAnimation(host, "ANIMATION_ATTACK");
            case "froststalker" -> triggerAlexAnimation(host, "ANIMATION_BITE", "ANIMATION_SLASH_L", "ANIMATION_SLASH_R", "ANIMATION_SHOVE");
            case "gelada_monkey" -> triggerAlexAnimation(host, "ANIMATION_SWIPE_R", "ANIMATION_SWIPE_L", "ANIMATION_CHEST");
            case "gorilla" -> triggerAlexAnimation(host, "ANIMATION_ATTACK", "ANIMATION_POUNDCHEST");
            case "grizzly_bear" -> triggerAlexAnimation(host, "ANIMATION_MAUL", "ANIMATION_SWIPE_R", "ANIMATION_SWIPE_L");
            case "kangaroo" -> triggerAlexAnimation(host, "ANIMATION_KICK", "ANIMATION_PUNCH_R", "ANIMATION_PUNCH_L");
            case "leafcutter_ant" -> triggerAlexAnimation(host, "ANIMATION_BITE");
            case "mantis_shrimp" -> invokeNoArg(host, "punch");
            case "moose" -> triggerAlexAnimation(host, "ANIMATION_ATTACK");
            case "orca" -> triggerAlexAnimation(host, "ANIMATION_BITE", "ANIMATION_TAILSWING");
            case "raccoon" -> triggerAlexAnimation(host, "ANIMATION_ATTACK");
            case "rattlesnake" -> triggerAlexAnimation(host, "ANIMATION_BITE");
            case "rhinoceros" -> triggerAlexAnimation(host, "ANIMATION_FLING", "ANIMATION_SLASH");
            case "sea_bear" -> triggerAlexAnimation(host, "ANIMATION_ATTACK");
            case "shoebill" -> triggerAlexAnimation(host, "ANIMATION_ATTACK", "ANIMATION_BEAKSHAKE");
            case "skelewag" -> triggerAlexAnimation(host, "ANIMATION_STAB", "ANIMATION_SLASH");
            case "straddler" -> triggerAlexAnimation(host, "ANIMATION_LAUNCH");
            case "tasmanian_devil" -> triggerAlexAnimation(host, "ANIMATION_ATTACK", "ANIMATION_HOWL");
            case "tiger" -> triggerAlexAnimation(host, "ANIMATION_PAW_R", "ANIMATION_PAW_L", "ANIMATION_LEAP");
            case "tusklin" -> triggerAlexAnimation(host, "ANIMATION_GORE_L", "ANIMATION_GORE_R", "ANIMATION_FLING", "ANIMATION_BUCK");
            case "warped_mosco" -> triggerAlexAnimation(host, "ANIMATION_PUNCH_R", "ANIMATION_PUNCH_L", "ANIMATION_SLAM", "ANIMATION_SPIT");
            default -> {
            }
        }
    }

    private static void triggerAlexAnimation(LivingEntity host, String animationField) {
        try {
            Object animation = host.getClass().getField(animationField).get(null);
            host.getClass().getMethod("setAnimation", animation.getClass()).invoke(host, animation);
            host.getClass().getMethod("setAnimationTick", int.class).invoke(host, 0);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static void triggerAlexAnimation(LivingEntity host, String firstField, String... fallbackFields) {
        int index = host.getRandom().nextInt(fallbackFields.length + 1);
        if (index == 0) {
            triggerAlexAnimation(host, firstField);
        } else {
            triggerAlexAnimation(host, fallbackFields[index - 1]);
        }
    }

    private static void invokeNoArg(LivingEntity host, String methodName) {
        try {
            host.getClass().getMethod(methodName).invoke(host);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static void knockTarget(LivingEntity host, LivingEntity target, double horizontal, double vertical) {
        Vec3 direction = target.position().subtract(host.position());
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = host.getLookAngle();
        }
        direction = direction.normalize();
        target.push(direction.x * horizontal, vertical, direction.z * horizontal);
        target.hasImpulse = true;
    }

    private static boolean blinkForward(LivingEntity host) {
        if (!(host.level() instanceof ServerLevel level)) {
            return false;
        }

        Vec3 look = host.getLookAngle().normalize();
        Vec3 start = host.getEyePosition();
        Vec3 end = start.add(look.scale(32.0D));
        BlockHitResult hit = level.clip(new ClipContext(
                start,
                end,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                host
        ));

        Vec3 target = hit.getType() == HitResult.Type.MISS
                ? findNearestStandingTeleportTarget(level, host, BlockPos.containing(end))
                : findHitBlockTeleportTarget(level, host, hit.getBlockPos());
        if (target == null) {
            return false;
        }

        level.playSound(null, host.getX(), host.getY(), host.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, host.getSoundSource(), 1.0F, 1.0F);
        teleportControlledBody(host, target.x, target.y, target.z);
        level.playSound(null, target.x, target.y, target.z,
                SoundEvents.ENDERMAN_TELEPORT, host.getSoundSource(), 1.0F, 1.0F);
        return true;
    }

    private static void teleportControlledBody(LivingEntity host, double x, double y, double z) {
        PossessionControl control = usesExtendedPlayerBody(host) ? findPossessionControl(host) : null;
        if (control != null) {
            ServerPlayer player = control.player();
            if (player.connection != null) {
                player.connection.teleport(x, y, z, player.getYRot(), player.getXRot());
            } else {
                player.absMoveTo(x, y, z, player.getYRot(), player.getXRot());
            }
            syncBeta16HostToPlayer(player, host);
        } else {
            host.teleportTo(x, y, z);
        }
    }

    private static Vec3 findHitBlockTeleportTarget(ServerLevel level, LivingEntity host, BlockPos hitBlock) {
        BlockPos feet = hitBlock.above();
        if (canStandAt(level, host, feet)) {
            return Vec3.atBottomCenterOf(feet);
        }
        return null;
    }

    private static Vec3 findNearestStandingTeleportTarget(ServerLevel level, LivingEntity host, BlockPos origin) {
        for (int y = 0; y <= 4; y++) {
            BlockPos feet = origin.below(y);
            if (canStandAt(level, host, feet)) {
                return Vec3.atBottomCenterOf(feet);
            }
        }
        return null;
    }

    private static boolean canStandAt(ServerLevel level, LivingEntity host, BlockPos feet) {
        if (!level.getWorldBorder().isWithinBounds(feet)) {
            return false;
        }
        BlockState support = level.getBlockState(feet.below());
        if (support.getCollisionShape(level, feet.below()).isEmpty()) {
            return false;
        }
        Vec3 target = Vec3.atBottomCenterOf(feet);
        AABB targetBox = host.getBoundingBox().move(
                target.x - host.getX(),
                target.y - host.getY(),
                target.z - host.getZ()
        );
        return level.noCollision(host, targetBox);
    }

    public static LivingEntity findAttackTarget(ServerPlayer player, LivingEntity host, double reach) {
        return findAttackTarget(player, host, reach, entity -> true);
    }

    static LivingEntity findAttackTarget(ServerPlayer player, LivingEntity host, double baseReach,
                                         java.util.function.Predicate<LivingEntity> filter) {
        double reach = baseReach + largeBodyReach(host);
        Vec3 origin = host.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB searchBox = host.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0D);
        List<LivingEntity> candidates = host.level().getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                entity -> entity != host
                        && entity != player
                        && entity.isAlive()
                        && !entity.isPassengerOfSameVehicle(player)
                        && !PossessionAbilityManager.isSameBody(host, entity)
                        && filter.test(entity)
        );

        // Primary: exact crosshair ray against the target hitboxes (what the player actually sees).
        Vec3 end = origin.add(look.scale(reach));
        LivingEntity rayTarget = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity entity : candidates) {
            AABB box = entity.getBoundingBox().inflate(Math.max(0.1D, entity.getPickRadius()) + 0.05D);
            Optional<Vec3> hit = box.clip(origin, end);
            double distance = box.contains(origin) ? 0.0D : hit.map(origin::distanceToSqr).orElse(Double.MAX_VALUE);
            if (distance < best) {
                best = distance;
                rayTarget = entity;
            }
        }
        if (rayTarget != null) {
            return rayTarget;
        }
        // Fallback for long-range hosts: a narrow cone around the look vector.
        return candidates.stream()
                .filter(entity -> isInAttackCone(origin, look, entity, reach))
                .min(Comparator.comparingDouble(entity -> origin.distanceToSqr(entity.getEyePosition())))
                .orElse(null);
    }

    /** Очі дракона чи гідри далеко від краю тіла: без поправки ближній бій не дістав би навіть впритул. */
    private static double largeBodyReach(LivingEntity host) {
        return host.getBbWidth() <= 2.5F || host.getType() == EntityType.GHAST ? 0.0D
                : host.getBbWidth() * 0.5D + host.getEyeHeight() * 0.5D;
    }

    public static boolean isInAttackCone(Vec3 origin, Vec3 look, LivingEntity target, double reach) {
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
        double distance = toTarget.length();
        return distance <= reach
                && distance > 1.0E-4D
                && toTarget.normalize().dot(look) >= 0.97D;
    }

    private static void release(ServerPlayer player, LivingEntity host, boolean notify) {
        release(player, host, notify, true);
    }

    /**
     * Releases the player from the host WITHOUT transferring the player's inventory
     * to the host. Used by {@link #restorePlayerBodyFromHost} when the host body is
     * about to be discarded (healing, death), so the items stay with the soul.
     */
    public static void releaseWithoutInventoryTransfer(ServerPlayer player, LivingEntity host) {
        release(player, host, false, false);
    }

    private static void release(ServerPlayer player, LivingEntity host, boolean notify, boolean transferInventory) {
        boolean wasPossessing = SoulManager.getPossessedEntityId(player) != null;
        Vec3 releasePosition = host == null ? player.position() : findReleasePosition(host);
        player.stopUsingItem();
        if (host != null) {
            host.stopUsingItem();
        }
        if (host != null) {
            // The body must always get its own physics/AI back (gravity, collisions, NoAI): a
            // failure in the bookkeeping below must never leave it a floating, POSSESSED proxy.
            try {
                storeHostFoodData(player, host);
                if (transferInventory) {
                    PossessionInventoryManager.onPossessionEnded(player, host);
                }
                clearPossessorNameTag(host);
            } catch (RuntimeException exception) {
                RequiemUnofficial.LOGGER.error("Failed to finish releasing possessed host {}", host, exception);
            } finally {
                restoreHost(host);
            }
        }
        restorePlayerFoodData(player);
        SoulLifecycleManager.clearReclamation(player);
        if (host != null && host.getVehicle() != null) {
            RIDDEN_VEHICLE_DRIVE.remove(host.getVehicle().getUUID());
            SPIDER_AI_HOLD.remove(host.getVehicle().getUUID());
        }
        if (host != null) {
            LAST_HOST_RELEASE_AT.put(player.getUUID(), player.level().getGameTime());
        }
        player.stopRiding();
        if (player.connection != null && player.getCamera() != player) {
            player.setCamera(player);
        }
        if (notify && host != null) {
            if (player.connection != null) {
                player.teleportTo(
                        (ServerLevel) host.level(),
                        releasePosition.x,
                        releasePosition.y,
                        releasePosition.z,
                        player.getYRot(),
                        player.getXRot()
                );
            } else {
                player.absMoveTo(
                        releasePosition.x,
                        releasePosition.y,
                        releasePosition.z,
                        player.getYRot(),
                        player.getXRot()
                );
            }
        }
        SoulManager.clearPossessionSilently(player);
        ACTIVE_POSSESSORS.remove(player.getUUID());
        POSSESSION_INPUTS.remove(player.getUUID());
        POSSESSION_TARGET_HINTS.remove(player.getUUID());
        POSSESSION_STARTED_AT.remove(player.getUUID());
        POSSESSED_RIDING_STATE.remove(player.getUUID());
        clearVagrantSenseTargets(player);
        // Прибираємо нічний зір, яке накладали ми від тіла господаря (воно більше не
        // актуальне і, коли стихає до <=200 тиків, мерехтіло б). Чужий нічний зір
        // (зілля/маяк) не чіпаємо — прибираємо лише власне (див. HOST_NIGHT_VISION_OWNED).
        if (HOST_NIGHT_VISION_OWNED.remove(player.getUUID())) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
        ModNetwork.sendToConnectedPlayer(player, new PossessionTargetHintPacket(false));
        restoreBeta16PlayerBodyParameters(player);
        restorePossessorBody(player);
        VagrantEvents.refreshAfterSoulStateChange(player);
        if (wasPossessing) {
            ApiEvents.possessionEnded(player, host, false);
        }
    }

    private static void releaseFromHostDeath(ServerPlayer player, LivingEntity host) {
        if (host == null) {
            release(player, null, false);
            applyHostDeathExperienceLoss(player, null, player.position());
            return;
        }

        ServerLevel level = (ServerLevel) host.level();
        Vec3 deathPosition = host.position();
        float yRot = host.getYRot();
        float xRot = host.getXRot();
        // When host dies with player inside, inventory must stay with the player.
        // Use releaseWithoutInventoryTransfer to avoid transferring items to the dying host.
        releaseWithoutInventoryTransfer(player, host);
        // Clear visual equipment mirrors from the dying host so they don't drop with dropChance=2.0
        PossessionInventoryManager.clearVisualMirrors(host);
        // Тіло, що носило речі, загинуло: усе випадає на місці смерті (крім possessionKeepInventory=ALWAYS).
        // LivingDeathEvent іде до dropAllDeathLoot, тож дзеркала вже прибрані і не задублюються.
        if (ModGameRules.shouldTransferPossessionInventory(level.getGameRules(), false)) {
            PossessionInventoryManager.dropSoulInventoryAtDeath(player, host, deathPosition);
        }
        applyHostDeathExperienceLoss(player, level, deathPosition);
        if (player.connection != null) {
            player.teleportTo(level, deathPosition.x, deathPosition.y, deathPosition.z, yRot, xRot);
        } else {
            player.absMoveTo(deathPosition.x, deathPosition.y, deathPosition.z, yRot, xRot);
        }
        player.fallDistance = 0.0F;
        player.setDeltaMovement(Vec3.ZERO);
        VagrantEvents.refreshAfterSoulStateChange(player);
    }

    private static void applyHostDeathExperienceLoss(ServerPlayer player, ServerLevel level, Vec3 deathPosition) {
        int droppedExperience = Math.min(100, player.experienceLevel * 7);
        if (level != null && droppedExperience > 0) {
            ExperienceOrb.award(level, deathPosition, droppedExperience);
        }
        player.experienceLevel = 0;
        player.experienceProgress = 0.0F;
        player.totalExperience = 0;
        player.takeXpDelay = 20;
    }

    public static Vec3 findReleasePosition(LivingEntity host) {
        BlockPos base = host.blockPosition();
        BlockPos[] candidates = {
                base.north(),
                base.south(),
                base.east(),
                base.west(),
                base.above(),
                base.north().above(),
                base.south().above(),
                base.east().above(),
                base.west().above()
        };

        for (BlockPos candidate : candidates) {
            if (isSafeReleasePosition(host, candidate)) {
                return Vec3.atBottomCenterOf(candidate);
            }
        }
        return host.position().add(0.0D, host.getBbHeight() + 0.25D, 0.0D);
    }

    public static boolean isSafeReleasePosition(LivingEntity host, BlockPos pos) {
        return host.level().getWorldBorder().isWithinBounds(pos)
                && host.level().getBlockState(pos).getCollisionShape(host.level(), pos).isEmpty()
                && host.level().getBlockState(pos.above())
                .getCollisionShape(host.level(), pos.above()).isEmpty();
    }

    private static void restoreHost(LivingEntity host) {
        // Physics first, so nothing below can leave the released body hanging in the air.
        restoreHostPhysics(host);
        PossessionMovementController.restoreFlightState(host);
        HELD_TARGETS.remove(host.getUUID());
        host.xxa = host.yya = host.zza = 0.0F;
        host.setShiftKeyDown(false);
        host.setJumping(false);
        host.setSprinting(false);
        UUID possessor = getPossessor(host);
        if (possessor != null) {
            host.getPersistentData().putUUID(LAST_POSSESSOR, possessor);
        }
        host.getPersistentData().remove(POSSESSED);
        host.getPersistentData().remove(POSSESSOR);
        host.getPersistentData().remove(NEXT_ATTACK_TIME);
        host.getPersistentData().remove(BLAZE_ATTACK_STEP);
        host.getPersistentData().remove(BLAZE_ATTACK_TIME);
        host.getPersistentData().remove(BLAZE_ATTACK_TARGET);
        host.getPersistentData().remove(BLAZE_ATTACK_FORWARD);
        setBlazeCharged(host, false);
        if (host instanceof Guardian guardian) {
            clearGuardianBeam(guardian);
        } else {
            host.getPersistentData().remove(GUARDIAN_BEAM_TARGET);
            host.getPersistentData().remove(GUARDIAN_BEAM_END_TIME);
        }
        if (host instanceof Axolotl axolotl) {
            axolotl.setPlayingDead(false);
            AttributeInstance speed = axolotl.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                speed.removeModifier(AXOLOTL_PLAYING_DEAD_SLOWDOWN);
            }
        }
        host.getPersistentData().remove(AXOLOTL_PLAYING_DEAD_END_TIME);
        restoreCustomName(host);
    }

    private static void restoreHostPhysics(LivingEntity host) {
        host.setNoGravity(host.getPersistentData().getBoolean(ORIGINAL_NO_GRAVITY));
        host.getPersistentData().remove(ORIGINAL_NO_GRAVITY);
        host.noPhysics = host.getPersistentData().getBoolean(ORIGINAL_NO_PHYSICS);
        host.getPersistentData().remove(ORIGINAL_NO_PHYSICS);
        if (host.getPersistentData().contains(ORIGINAL_MAX_UP_STEP, Tag.TAG_FLOAT)) {
            ua.meekeyn.requiemunofficial.common.possession.StepHeight.set(host, 
                    host.getPersistentData().getFloat(ORIGINAL_MAX_UP_STEP)
            );
            host.getPersistentData().remove(ORIGINAL_MAX_UP_STEP);
        }
        if (host instanceof Mob mob) {
            mob.setNoAi(host.getPersistentData().getBoolean(ORIGINAL_NO_AI));
            host.getPersistentData().remove(ORIGINAL_NO_AI);
        }
        // The Player Body proxy was teleported every tick with onGround/collision flags copied from
        // the player; let the body's own physics take over from this tick on (falls, lands and
        // takes fall damage through its own travel/move) and push the state to clients now.
        host.hasImpulse = true;
        if (!host.level().isClientSide()) {
            FALL_ASSISTS.put(host.getUUID(), new FallAssist(host));
        }
    }

    /**
     * Visible healing effect at the moment the host body is discarded and the soul
     * returns to its living form. Spawned at the body's position, independently of
     * the host entity (which is about to be removed), so it is visible from a
     * first-person camera located inside the body. Totem-style particles and the
     * zombie-villager cure sound, ~1-2 seconds, cheap.
     */
    private static void playHealingFx(ServerLevel level, Vec3 position) {
        level.playSound(
                null,
                position.x,
                position.y,
                position.z,
                SoundEvents.ZOMBIE_VILLAGER_CURE,
                SoundSource.HOSTILE,
                1.0F,
                1.0F
        );
        level.sendParticles(
                ParticleTypes.TOTEM_OF_UNDYING,
                position.x,
                position.y + 1.0D,
                position.z,
                80,
                1.2D,
                1.2D,
                1.2D,
                0.05D
        );
        level.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                position.x,
                position.y + 1.0D,
                position.z,
                40,
                1.0D,
                1.0D,
                1.0D,
                0.05D
        );
    }

    private static void applyPossessedStepHeight(LivingEntity host) {
        if (!host.getPersistentData().contains(ORIGINAL_MAX_UP_STEP, Tag.TAG_FLOAT)) {
            host.getPersistentData().putFloat(ORIGINAL_MAX_UP_STEP, ua.meekeyn.requiemunofficial.common.possession.StepHeight.get(host));
        }
        ua.meekeyn.requiemunofficial.common.possession.StepHeight.set(host, 
                Math.max(ua.meekeyn.requiemunofficial.common.possession.StepHeight.get(host), MIN_POSSESSED_STEP_HEIGHT)
        );
    }

    private static void applyHostFoodData(ServerPlayer player, LivingEntity host) {
        if (!host.getType().is(ModTags.REGULAR_EATERS)) {
            return;
        }

        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_FOOD, Tag.TAG_COMPOUND)) {
            CompoundTag playerFood = new CompoundTag();
            player.getFoodData().addAdditionalSaveData(playerFood);
            player.getPersistentData().put(ORIGINAL_PLAYER_FOOD, playerFood);
        }

        CompoundTag hostFood = host.getPersistentData().contains(HOST_FOOD, Tag.TAG_COMPOUND)
                ? host.getPersistentData().getCompound(HOST_FOOD)
                : defaultFoodData();
        player.getFoodData().readAdditionalSaveData(hostFood);
    }

    private static void storeHostFoodData(ServerPlayer player, LivingEntity host) {
        if (!host.getType().is(ModTags.REGULAR_EATERS)) {
            return;
        }

        CompoundTag hostFood = new CompoundTag();
        player.getFoodData().addAdditionalSaveData(hostFood);
        host.getPersistentData().put(HOST_FOOD, hostFood);
    }

    private static void restorePlayerFoodData(ServerPlayer player) {
        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_FOOD, Tag.TAG_COMPOUND)) {
            return;
        }

        player.getFoodData().readAdditionalSaveData(
                player.getPersistentData().getCompound(ORIGINAL_PLAYER_FOOD)
        );
        player.getPersistentData().remove(ORIGINAL_PLAYER_FOOD);
    }

    private static CompoundTag defaultFoodData() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("foodLevel", 20);
        tag.putInt("foodTickTimer", 0);
        tag.putFloat("foodSaturationLevel", 5.0F);
        tag.putFloat("foodExhaustionLevel", 0.0F);
        return tag;
    }

    private static void applyPossessorName(ServerPlayer player, LivingEntity host) {
        if (!host.level().getGameRules().getBoolean(ModGameRules.SHOW_POSSESSOR_NAME_TAG)) {
            return;
        }

        boolean hadCustomName = host.hasCustomName();
        host.getPersistentData().putBoolean(HAD_CUSTOM_NAME, hadCustomName);
        host.getPersistentData().putBoolean(
                ORIGINAL_CUSTOM_NAME_VISIBLE,
                host.isCustomNameVisible()
        );
        if (hadCustomName && host.getCustomName() != null) {
            host.getPersistentData().putString(
                    ORIGINAL_CUSTOM_NAME,
                    Component.Serializer.toJson(host.getCustomName(), host.registryAccess())
            );
        }
        host.setCustomName(player.getDisplayName().copy());
        host.setCustomNameVisible(true);
    }

    private static void syncPossessorNameTag(ServerPlayer player, LivingEntity host) {
        Component name = host.level().getGameRules().getBoolean(ModGameRules.SHOW_POSSESSOR_NAME_TAG)
                ? player.getDisplayName().copy()
                : null;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(host, new PossessionNameTagPacket(host.getId(), name));
    }

    private static void clearPossessorNameTag(LivingEntity host) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(host, new PossessionNameTagPacket(host.getId(), null));
    }

    private static void restoreCustomName(LivingEntity host) {
        if (!host.getPersistentData().contains(HAD_CUSTOM_NAME)) {
            return;
        }

        Component originalName = null;
        if (host.getPersistentData().getBoolean(HAD_CUSTOM_NAME)
                && host.getPersistentData().contains(ORIGINAL_CUSTOM_NAME)) {
            originalName = Component.Serializer.fromJson(
                    host.getPersistentData().getString(ORIGINAL_CUSTOM_NAME), host.registryAccess()
            );
        }
        host.setCustomName(originalName);
        host.setCustomNameVisible(
                host.getPersistentData().getBoolean(ORIGINAL_CUSTOM_NAME_VISIBLE)
        );
        host.getPersistentData().remove(HAD_CUSTOM_NAME);
        host.getPersistentData().remove(ORIGINAL_CUSTOM_NAME);
        host.getPersistentData().remove(ORIGINAL_CUSTOM_NAME_VISIBLE);
    }

    private static boolean canPossess(ServerPlayer player, LivingEntity target) {
        return possessionFailureMessage(player, target) == null;
    }

    private static Component possessionFailureMessage(ServerPlayer player, LivingEntity target) {
        if (SoulManager.getState(player) != SoulState.VAGRANT) {
            return Component.translatable("message.requiemunofficial.possession.not_vagrant");
        }
        if (SoulManager.getPossessedEntityId(player) != null) {
            return Component.translatable("message.requiemunofficial.possession.already_possessing");
        }
        return possessionTargetFailure(player, target);
    }

    /** Умови, що не залежать від поточного стану душі гравця. */
    private static Component possessionTargetFailure(ServerPlayer player, LivingEntity target) {
        if (hasPossessionBlockingPenance(player)) {
            return Component.translatable("message.requiemunofficial.possession.penance");
        }
        if (target instanceof net.minecraft.world.entity.player.Player) {
            return Component.translatable("message.requiemunofficial.possession.player_body");
        }
        if (!target.isAlive()) {
            return Component.translatable("message.requiemunofficial.possession.dead");
        }
        if (ModTags.isPossessionBlocked(target.getType())) {
            return Component.translatable("message.requiemunofficial.possession.blacklisted");
        }
        if (isActivelyPossessed(target)) {
            return Component.translatable("message.requiemunofficial.possession.already_possessed");
        }
        if (!target.getPassengers().isEmpty()) {
            return Component.translatable("message.requiemunofficial.possession.occupied");
        }
        boolean listedPossessable = target.getType().is(ModTags.POSSESSABLES);
        boolean soullessHost = EntitySoulManager.canBePossessionHost(target);
        if (!listedPossessable && !soullessHost) {
            return Component.translatable("message.requiemunofficial.possession.invalid_host");
        }
        if (!soullessHost) {
            return Component.translatable("message.requiemunofficial.possession.has_soul");
        }
        return null;
    }

    private static boolean hasPossessionBlockingPenance(ServerPlayer player) {
        return PenanceMobEffect.blocksPossession(player.getEffect(ModEffects.PENANCE));
    }

    private static void sendSystemMessage(ServerPlayer player, Component message) {
        if (player.connection != null && player.connection.getConnection() != null) {
            player.sendSystemMessage(message);
        }
    }

    public static void preparePossessedHostForAiStep(LivingEntity entity) {
        PossessionControl control = findPossessionControl(entity);
        if (control == null) {
            restoreStalePossessedHost(entity);
        }
        if (control != null) {
            if (isRiddenVehicleControl(control, entity)) {
                prepareRiddenVehicleControl(control.player(), control.host(), entity);
                return;
            }
            if (control.host() == entity && entity.isPassenger()) {
                // A ridden host is a passive passenger; its vehicle's own aiStep drives movement.
                return;
            }
            if (usesBeta16PlayerBody(control.host())) {
                suppressControlledMobAi(control.host());
                return;
            }
            controlHost(control.player(), control.host(), true);
        }
    }

    /**
     * A body still flagged POSSESSED whose online possessor no longer possesses it was never
     * restored (e.g. released while unloaded/not found): it would keep the Player Body proxy state
     * (NoGravity + noPhysics + NoAI) and hang in the air forever, and could never be possessed
     * again. Offline possessors are left alone: the disconnect logic owns their body.
     */
    private static void restoreStalePossessedHost(LivingEntity entity) {
        if (!entity.getPersistentData().getBoolean(POSSESSED)
                || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        UUID possessorId = getPossessor(entity);
        if (possessorId != null) {
            ServerPlayer possessor = getActivePossessor(level, possessorId);
            if (possessor == null || entity.getUUID().equals(SoulManager.getPossessedEntityId(possessor))) {
                return;
            }
        }
        restoreHost(entity);
    }

    public static void finishPossessedHostAiStep(LivingEntity entity) {
        RIDDEN_VEHICLE_DRIVE.remove(entity.getUUID());
        PossessionControl control = findPossessionControl(entity);
        if (control == null) {
            return;
        }
        if (isRiddenVehicleControl(control, entity)) {
            finishRiddenVehicleControl(control.player(), control.host());
            return;
        }
        if (control.host() == entity && entity.isPassenger()) {
            return;
        }
        if (usesBeta16PlayerBody(control.host())) {
            suppressControlledMobAi(control.host());
            return;
        }
        PossessionInput input = inputForPlayer(control.player());
        LivingEntity movementHost = controlledMovementEntity(control.host());
        applyControlledRotation(control.host(), input.yRot(), input.xRot(), false);
        if (movementHost != control.host()) {
            applyControlledRotation(movementHost, input.yRot(), input.xRot(), false);
        }
        suppressControlledMobAi(control.host());
        if (movementHost != control.host()) {
            suppressControlledMobAi(movementHost);
        }
    }

    public static Vec3 redirectPossessedTravelVector(LivingEntity entity, Vec3 originalTravelVector) {
        PossessionControl control = findPossessionControl(entity);
        if (control == null) {
            return originalTravelVector;
        }
        if (isRiddenVehicleControl(control, entity)) {
            RiddenDrive drive = RIDDEN_VEHICLE_DRIVE.remove(entity.getUUID());
            // Нова ціль або навігація, запущена в цьому aiStep, також має пріоритет.
            if (entity instanceof Spider spider && isSpiderAiActive(spider)) {
                holdSpiderAi(spider);
                return originalTravelVector;
            }
            if (drive != null) {
                applyRiddenDrive(entity, drive);
                return new Vec3(drive.strafe(), entity.yya, drive.forward());
            }
            return new Vec3(entity.xxa, entity.yya, entity.zza);
        }
        if (control.host() == entity && entity.isPassenger()) {
            return originalTravelVector;
        }
        if (usesBeta16PlayerBody(control.host())) {
            return Vec3.ZERO;
        }
        LivingEntity movementHost = controlledMovementEntity(control.host());
        return entity == movementHost
                ? PossessionMovementController.prepareTravel(entity,
                        new Vec3(entity.xxa, entity.yya, entity.zza), EntityMobilityManager.get(entity))
                : originalTravelVector;
    }

    private static boolean isRiddenVehicleControl(PossessionControl control, LivingEntity entity) {
        LivingEntity host = control.host();
        return host.isPassenger() && host.getVehicle() == entity;
    }

    private static void prepareRiddenVehicleControl(ServerPlayer player, LivingEntity host, LivingEntity vehicle) {
        PossessionInput input = inputForPlayer(player);
        if (input.shifting()) {
            // Shift always dismounts the rider from its vehicle (spider or horse).
            RIDDEN_VEHICLE_DRIVE.remove(vehicle.getUUID());
            SPIDER_AI_HOLD.remove(vehicle.getUUID());
            host.stopRiding();
            if (vehicle instanceof Spider) {
                host.setDeltaMovement(host.getDeltaMovement().add(0.0D, 0.08D, 0.0D));
                host.hasImpulse = true;
            }
            return;
        }
        // The rider (camera body) always faces the player's look so bow/aim stay independent
        // of whether the player or the vehicle's AI is currently driving movement.
        applyControlledRotation(host, input.yRot(), input.xRot(), true);
        RiddenDrive drive = null;
        if (vehicle instanceof Spider spider && PossessedMountRules.isSpiderRide(spider, host)) {
            drive = driveRiddenSpider(player, spider, input);
        } else if (PossessedMountRules.isSteerableRide(vehicle, host)) {
            drive = driveSteerableMount(vehicle, input);
        }
        if (drive == null) {
            // Під час керування AI не підміняємо ввід транспорту.
            RIDDEN_VEHICLE_DRIVE.remove(vehicle.getUUID());
        } else {
            RIDDEN_VEHICLE_DRIVE.put(vehicle.getUUID(), drive);
        }
    }

    private static void finishRiddenVehicleControl(ServerPlayer player, LivingEntity host) {
        PossessionInput input = inputForPlayer(player);
        applyControlledRotation(host, input.yRot(), input.xRot(), true);
    }

    private static RiddenDrive driveRiddenSpider(ServerPlayer player, Spider spider, PossessionInput input) {
        UUID spiderId = spider.getUUID();
        // A ridden spider only walks: drop the sprint flag (and with it vanilla's sprint speed
        // modifier) on the spider, its rider and the possessing player, whose sprint key is ignored.
        suppressSpiderRideSprint(player, spider);
        if (isSpiderAiActive(spider)) {
            // Spider AI (chase/flee) has full priority: leave the spider's navigation and rotation
            // untouched and never suppress its AI.
            holdSpiderAi(spider);
            return null;
        }
        int hold = SPIDER_AI_HOLD.getOrDefault(spiderId, 0);
        if (hold > 0) {
            // Small delay after AI stops before handing control back, to avoid jitter.
            if (hold > 1) {
                SPIDER_AI_HOLD.put(spiderId, hold - 1);
            } else {
                SPIDER_AI_HOLD.remove(spiderId);
            }
            return null;
        }

        // Player drives the spider at walking pace: the input is a full 1.0 forward/strafe, so the
        // raw attribute (0.3) would move it ~3x faster than its own AI walk (MoveControl feeds
        // speed as zza too). Scale it like the humanoid Player Body on foot; no jump input, and
        // sprint is ignored so it cannot accelerate. Wall climbing happens naturally through
        // the spider's own travel because the entity_mobility profile marks it climbsWalls.
        RiddenDrive drive = new RiddenDrive(
                input.strafe(),
                input.forward(),
                (float) (spider.getAttributeValue(Attributes.MOVEMENT_SPEED) * RIDDEN_SPIDER_WALK_SPEED_SCALE),
                input.yRot()
        );
        applyRiddenDrive(spider, drive);
        return drive;
    }

    private static void suppressSpiderRideSprint(ServerPlayer player, Spider spider) {
        if (spider.isSprinting()) {
            spider.setSprinting(false);
        }
        for (Entity passenger : spider.getPassengers()) {
            if (passenger.isSprinting()) {
                passenger.setSprinting(false);
            }
        }
        if (player.isSprinting()) {
            player.setSprinting(false);
        }
    }

    // Кінь, спустошувач, курка, страйдер: спільне керування, як у beta.16 MobEntityMixin
    // (копія HorseBaseEntity#travel): стрейф навпіл, рух назад - чверть швидкості.
    private static RiddenDrive driveSteerableMount(LivingEntity vehicle, PossessionInput input) {
        float forward = input.forward();
        float strafe = input.strafe() * 0.5F;
        if (forward <= 0.0F) {
            forward *= 0.25F;
        }
        RiddenDrive drive = new RiddenDrive(
                strafe,
                forward,
                PossessedMountRules.steeringSpeed(vehicle),
                input.yRot()
        );
        applyRiddenDrive(vehicle, drive);
        if (input.jumping() && vehicle.onGround()) {
            jump(vehicle, EntityMobilityManager.get(vehicle));
        }
        return drive;
    }

    // Відновлюємо лише ввід, не повторюючи фізику або стрибок.
    private static void applyRiddenDrive(LivingEntity vehicle, RiddenDrive drive) {
        vehicle.setSpeed(drive.speed());
        vehicle.xxa = drive.strafe();
        vehicle.zza = drive.forward();
        vehicle.hasImpulse = Math.abs(drive.strafe()) > 1.0E-4F || Math.abs(drive.forward()) > 1.0E-4F;
        applyControlledYaw(vehicle, drive.yRot(), true);
    }

    private static boolean isSpiderAiActive(Spider spider) {
        return spider.getTarget() != null || spider.getNavigation().isInProgress();
    }

    public static float playerBodyVerticalInput(ServerPlayer player) {
        return verticalInput(inputForPlayer(player));
    }

    private static PossessionInput inputForPlayer(ServerPlayer player) {
        PossessionInput input = POSSESSION_INPUTS.get(player.getUUID());
        long age = input == null ? -1L : player.level().getGameTime() - input.receivedAt();
        if (input != null && age >= 0L && age <= 10L
                && input.hostId().equals(SoulManager.getPossessedEntityId(player))
                && input.dimension().equals(player.level().dimension())) {
            return input;
        }
        if (input != null) {
            POSSESSION_INPUTS.remove(player.getUUID());
            player.setShiftKeyDown(false);
        }
        return new PossessionInput(0.0F, 0.0F, false, false, player.getYRot(), player.getXRot());
    }

    // Called from the vehicle mixin so a ridden spider keeps its MOVE/JUMP/LOOK goals enabled even
    // though its controlling passenger is a Mob (which would otherwise disable them). Horses must
    // NOT be preserved here so their panic/wander AI stays off while a rider steers them.
    public static boolean shouldPreserveVehicleAi(Mob vehicle) {
        return vehicle instanceof Spider && possessedRiderPassenger(vehicle) != null;
    }

    // Керованому транспорту (кінь, спустошувач, курка, страйдер) вимикаємо власний ШІ,
    // щоб MoveControl і цілі не затирали ввід вершника.
    public static boolean shouldSuppressRiddenVehicleAi(Mob vehicle) {
        LivingEntity rider = possessedRiderPassenger(vehicle);
        return rider != null && PossessedMountRules.isSteerableRide(vehicle, rider);
    }

    private static void handlePossessedRiderTransition(ServerPlayer player, LivingEntity host) {
        UUID playerId = player.getUUID();
        boolean riding = host.isPassenger();
        boolean wasRiding = POSSESSED_RIDING_STATE.getOrDefault(playerId, false);
        POSSESSED_RIDING_STATE.put(playerId, riding);
        if (!wasRiding || riding) {
            return;
        }

        // The rider just dismounted: hand the player's own body back and re-enter the beta16
        // player-body mode (only humanoid hosts use it) so the host snaps back to being a body
        // the player walks around in instead of a ridden vehicle.
        restorePossessorBody(player);
        if (player.connection != null && player.getCamera() != player) {
            player.setCamera(player);
        }
        if (usesBeta16PlayerBody(host)) {
            if (host instanceof Mob mob) {
                mob.setNoAi(true);
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            host.noPhysics = true;
            host.setNoGravity(true);
            if (player.connection != null) {
                player.connection.teleport(host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
            } else {
                player.absMoveTo(host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
            }
            player.setDeltaMovement(host.getDeltaMovement());
            player.fallDistance = host.fallDistance;
            syncBeta16HostToPlayer(player, host);
        } else {
            // Non-beta16 host: just re-anchor the camera/suppressed body onto the host.
            syncPossessorToHost(player, host, true);
        }
    }

    private static PossessionControl findPossessionControl(LivingEntity entity) {
        LivingEntity host = entity;
        UUID possessorId = getPossessor(host);
        if (possessorId == null) {
            host = possessedRiderPassenger(entity);
            possessorId = host == null ? null : getPossessor(host);
        }
        if (host == null || possessorId == null || !(entity.level() instanceof ServerLevel level)) {
            return null;
        }
        ServerPlayer player = getActivePossessor(level, possessorId);
        if (player == null || SoulManager.getPossessedEntityId(player) == null
                || !host.getUUID().equals(SoulManager.getPossessedEntityId(player))) {
            return null;
        }
        return new PossessionControl(player, host);
    }

    private static LivingEntity possessedRiderPassenger(LivingEntity entity) {
        if (!entity.isVehicle()) {
            return null;
        }
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof LivingEntity living && getPossessor(living) != null
                    && PossessedMountRules.canMount(entity, living)) {
                return living;
            }
        }
        return null;
    }

    private static void controlHost(ServerPlayer player, LivingEntity host, boolean allowJump) {
        PossessionInput input = inputForPlayer(player);
        if (tryDismountControlledSpider(host, input)) {
            return;
        }
        LivingEntity movementHost = controlledMovementEntity(host);
        applyControlledRotation(host, input.yRot(), input.xRot(), true);
        if (movementHost != host) {
            applyControlledRotation(movementHost, input.yRot(), input.xRot(), true);
        }
        suppressControlledMobAi(host);
        if (movementHost != host) {
            suppressControlledMobAi(movementHost);
        }
        host.setShiftKeyDown(input.shifting());
        movementHost.setJumping(false);

        float forwardInput = input.forward();
        float strafeInput = input.strafe();
        EntityMobilityManager.MobilityProfile mobility = EntityMobilityManager.get(movementHost);
        boolean creativeFlying = player.isCreative() && player.getAbilities().flying;
        boolean verticalMovement = creativeFlying || canMoveVertically(movementHost, mobility, input);
        if (mobility != EntityMobilityManager.MobilityProfile.DEFAULT) {
            movementHost.noPhysics = mobility.phasesThroughWalls();
        }
        movementHost.setNoGravity(creativeFlying || mobility.forcesFlight()
                || mobility == EntityMobilityManager.MobilityProfile.DEFAULT
                && movementHost.getPersistentData().getBoolean(ORIGINAL_NO_GRAVITY));

        if (allowJump && !verticalMovement && input.jumping()) {
            jump(movementHost, mobility);
        }

        movementHost.setSprinting(input.sprinting() && forwardInput > 0.0F && !input.shifting()
                && !mobility.canFly() && !movementHost.getType().is(ModTags.IMMOVABLE));
        double controlledSpeed = Math.max(0.02D, movementHost.getAttributeValue(Attributes.MOVEMENT_SPEED));
        double environmentModifier = movementHost.isInWater() || isInPossessedLavaFluid(movementHost)
                ? mobility.waterSpeedModifier() : movementHost.onGround() ? mobility.landedSpeedModifier() : 0.0D;
        controlledSpeed *= Math.max(0.05D, 1.0D + environmentModifier);
        boolean vanillaTravel = usesVanillaTravel(movementHost, mobility, verticalMovement);
        movementHost.setSpeed((float) controlledTravelSpeed(movementHost, controlledSpeed, vanillaTravel));
        syncAlexMovementSpeed(movementHost, controlledSpeed);

        if (mobility.climbsWalls() && movementHost.horizontalCollision && forwardInput > 0.0F) {
            Vec3 current = movementHost.getDeltaMovement();
            movementHost.setDeltaMovement(current.x, Math.max(current.y, 0.22D), current.z);
            movementHost.hasImpulse = true;
        } else if (allowJump && !input.jumping()
                && mobility.walkMode() == EntityMobilityManager.WalkMode.JUMPY
                && (Math.abs(forwardInput) > 1.0E-4F || Math.abs(strafeInput) > 1.0E-4F)
                && movementHost.onGround()) {
            jump(movementHost, mobility);
        }

        boolean movingHorizontally = Math.abs(forwardInput) > 1.0E-4F || Math.abs(strafeInput) > 1.0E-4F;
        float verticalInput = verticalMovement ? verticalInput(input) : 0.0F;
        movementHost.xxa = strafeInput;
        movementHost.yya = verticalInput;
        movementHost.zza = forwardInput;
        movementHost.hasImpulse = movingHorizontally || verticalInput != 0.0F;
        applyPassiveMobility(movementHost, mobility, movingHorizontally);
    }

    private static double controlledTravelSpeed(LivingEntity host, double movementSpeed, boolean vanillaTravel) {
        if (vanillaTravel && isHumanoidWalkingHost(host)) {
            return movementSpeed * HUMANOID_PLAYER_BODY_SPEED_SCALE;
        }
        return movementSpeed;
    }

    private static boolean isHumanoidWalkingHost(LivingEntity host) {
        return host.getType().is(ModTags.HUMANOID_SKELETONS)
                || host.getType().is(ModTags.HUMANOID_ZOMBIES);
    }

    private static void suppressControlledMobAi(LivingEntity entity) {
        if (entity instanceof Mob mob) {
            mob.setTarget(heldTarget(entity));
            mob.getNavigation().stop();
        }
    }

    /**
     * Дозволяє тілу певний час мати ціль: атаки інших модів, розтягнуті на кілька тіків, читають getTarget().
     * Без цього ціль одержимого тіла завжди порожня, і його власний ШІ нікого не атакує.
     */
    public static void holdTarget(LivingEntity host, LivingEntity target, int ticks) {
        HELD_TARGETS.put(host.getUUID(), new HeldTarget(target, host.level().getGameTime() + ticks));
        if (host instanceof Mob mob) {
            mob.setTarget(target);
        }
    }

    /** Багато модів у doHurtTarget лише запускають анімацію, а шкоду завдають пізніше тому, хто в getTarget(). */
    static void holdTargetForModdedAttack(LivingEntity host, LivingEntity target) {
        if (!"minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getNamespace())) {
            holdTarget(host, target, MODDED_ATTACK_TICKS);
        }
    }

    private static LivingEntity heldTarget(LivingEntity host) {
        HeldTarget held = HELD_TARGETS.get(host.getUUID());
        if (held == null) {
            return null;
        }
        if (host.level().getGameTime() >= held.until() || !held.target().isAlive()
                || held.target().level() != host.level()) {
            HELD_TARGETS.remove(host.getUUID());
            return null;
        }
        return held.target();
    }

    private static boolean tryDismountControlledSpider(LivingEntity host, PossessionInput input) {
        if (!input.shifting()
                || !host.getType().is(ModTags.HUMANOID_SKELETONS)
                || !(host.getVehicle() instanceof Spider)) {
            return false;
        }
        host.stopRiding();
        host.setDeltaMovement(host.getDeltaMovement().add(0.0D, 0.08D, 0.0D));
        host.hasImpulse = true;
        return true;
    }

    private static LivingEntity controlledMovementEntity(LivingEntity host) {
        Entity vehicle = host.getVehicle();
        if (host.getType().is(ModTags.HUMANOID_SKELETONS)
                && vehicle instanceof Spider spider
                && spider.isAlive()) {
            return spider;
        }
        return host;
    }

    public static void controlHostForTest(ServerPlayer player, LivingEntity host) {
        if (usesBeta16PlayerBody(host)) {
            updateBeta16PlayerBodyParameters(player, host);
            applyBeta16MobilityToPlayer(player, host);
            syncBeta16HostToPlayer(player, host);
            return;
        }
        controlHost(player, host, true);
    }

    public static void processHostAbilitiesForTest(LivingEntity host) {
        processBlazeAttack(host);
    }

    private static float verticalInput(PossessionInput input) {
        if (input.jumping() == input.shifting()) {
            return 0.0F;
        }
        return input.jumping() ? 1.0F : -1.0F;
    }

    private static double specialMobilitySpeed(LivingEntity host, EntityMobilityManager.MobilityProfile mobility) {
        double multiplier = 1.0D;
        if (host.isInWater() || isInPossessedLavaFluid(host)) {
            multiplier += mobility.waterSpeedModifier();
        } else if (host.onGround()) {
            multiplier += mobility.landedSpeedModifier();
        }
        return Math.max(0.02D, host.getAttributeValue(Attributes.MOVEMENT_SPEED))
                * Math.max(0.05D, multiplier)
                * SPECIAL_MOBILITY_CONTROL_SCALE;
    }

    private static boolean usesVanillaTravel(LivingEntity host,
                                             EntityMobilityManager.MobilityProfile mobility,
                                             boolean verticalMovement) {
        return !verticalMovement
                && !mobility.phasesThroughWalls()
                && !mobility.forcesFlight()
                && !mobility.canFly()
                && mobility.walkMode() == EntityMobilityManager.WalkMode.NORMAL
                && mobility.fallSpeedModifier() <= 0.0D
                && !mobility.flopsOnLand()
                && !host.isInWater()
                && !isInPossessedLavaFluid(host);
    }

    private static void applyControlledRotation(LivingEntity entity, float yRot, float xRot, boolean preservePrevious) {
        float previousYRot = entity.getYRot();
        float previousXRot = entity.getXRot();
        float previousYHeadRot = entity.yHeadRot;
        float previousYBodyRot = entity.yBodyRot;
        entity.setYRot(yRot);
        entity.setYHeadRot(yRot);
        entity.yBodyRot = yRot;
        entity.yRotO = preservePrevious ? previousYRot : yRot;
        entity.yHeadRotO = preservePrevious ? previousYHeadRot : yRot;
        entity.yBodyRotO = preservePrevious ? previousYBodyRot : yRot;
        entity.setXRot(xRot);
        entity.xRotO = preservePrevious ? previousXRot : xRot;
    }

    private static void applyControlledYaw(LivingEntity entity, float yRot, boolean preservePrevious) {
        float previousYRot = entity.getYRot();
        float previousYHeadRot = entity.yHeadRot;
        float previousYBodyRot = entity.yBodyRot;
        entity.setYRot(yRot);
        entity.setYHeadRot(yRot);
        entity.yBodyRot = yRot;
        entity.yRotO = preservePrevious ? previousYRot : yRot;
        entity.yHeadRotO = preservePrevious ? previousYHeadRot : yRot;
        entity.yBodyRotO = preservePrevious ? previousYBodyRot : yRot;
    }

    private static boolean hasGroundSupport(LivingEntity host) {
        return host.onGround();
    }

    private static void applyPassiveMobility(LivingEntity host,
                                             EntityMobilityManager.MobilityProfile mobility,
                                             boolean moving) {
        Vec3 current = host.getDeltaMovement();
        boolean changed = false;
        double y = current.y;

        if (!host.isNoGravity() && !host.onGround() && mobility.fallSpeedModifier() > 0.0D && y < 0.0D) {
            y *= Math.max(0.0D, 1.0D - mobility.fallSpeedModifier());
            host.fallDistance = 0.0F;
            changed = true;
        }
        if (mobility.canFly()) {
            host.fallDistance = 0.0F;
        }

        if (mobility.flopsOnLand() && !host.isInWater() && host.onGround()) {
            y = moving ? Math.max(y, 0.18D) : Math.max(y, 0.08D);
            changed = true;
        }

        boolean inSupportedFluid = host.isInWater() || isInPossessedLavaFluid(host);
        if (mobility.swimMode() == EntityMobilityManager.MobilityMode.SINKING && inSupportedFluid) {
            y = Math.min(y, -Math.max(0.02D, mobility.gravity()));
            changed = true;
        } else if (mobility.swimMode() == EntityMobilityManager.MobilityMode.FLOATING && inSupportedFluid) {
            y = Math.max(y, 0.04D);
            changed = true;
        }

        if (changed) {
            host.setDeltaMovement(current.x, y, current.z);
            host.hasImpulse = true;
        }
    }

    private static boolean canMoveVertically(LivingEntity host, EntityMobilityManager.MobilityProfile mobility) {
        return mobility.canFly() || mobility.canSwim() && (host.isInWater() || isInPossessedLavaFluid(host));
    }

    private static boolean canMoveVertically(LivingEntity host,
                                             EntityMobilityManager.MobilityProfile mobility,
                                             PossessionInput input) {
        return mobility.forcesFlight()
                || mobility.canSwim() && (host.isInWater() || isInPossessedLavaFluid(host))
                || mobility.canFly() && (!host.onGround() || input.jumping() || input.shifting());
    }

    private static boolean isInPossessedLavaFluid(LivingEntity host) {
        return host.isInLava() && hasFireVision(host.getType());
    }

    private static void syncPossessorToHost(ServerPlayer player, LivingEntity host, boolean forcePosition) {
        if (usesBeta16PlayerBody(host)) {
            syncBeta16HostToPlayer(player, host);
            return;
        }
        player.stopRiding();
        player.fallDistance = 0.0F;
        player.setDeltaMovement(Vec3.ZERO);
        suppressPossessorBody(player);
        if (player.connection != null && player.getCamera() != host) {
            player.setCamera(host);
        }

        boolean mustResyncPosition = forcePosition
                || player.level() != host.level()
                || player.distanceToSqr(host) > POSSESSOR_RESYNC_DISTANCE_SQR;
        if (!mustResyncPosition) {
            return;
        }

        if (player.connection != null) {
            player.connection.teleport(
                    host.getX(),
                    host.getY(),
                    host.getZ(),
                    player.getYRot(),
                    player.getXRot()
            );
        } else {
            player.absMoveTo(
                    host.getX(),
                    host.getY(),
                    host.getZ(),
                    player.getYRot(),
                    player.getXRot()
            );
        }
    }

    private static void rememberOriginalFlight(ServerPlayer player) {
        player.getPersistentData().putBoolean(ORIGINAL_PLAYER_MAYFLY, player.getAbilities().mayfly);
        player.getPersistentData().putBoolean(ORIGINAL_PLAYER_FLYING, player.getAbilities().flying);
        player.getPersistentData().putBoolean(ORIGINAL_PLAYER_FLIGHT_CREATIVE, player.isCreative());
    }

    /** Extended bodies (enderman, ...): only a creative possessor may fly; survival never gets flight. */
    private static void enforceExtendedBodyFlightPolicy(ServerPlayer player) {
        if (player.isSpectator()) {
            return;
        }
        boolean allowed = player.isCreative();
        if (player.getAbilities().mayfly != allowed || !allowed && player.getAbilities().flying) {
            player.getAbilities().mayfly = allowed;
            if (!allowed) {
                player.getAbilities().flying = false;
            }
            updateAbilities(player);
        }
    }

    private static void suppressPossessorBody(ServerPlayer player) {
        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_NO_PHYSICS, Tag.TAG_BYTE)) {
            boolean originalNoPhysics = player.getPersistentData().contains(ORIGINAL_NO_PHYSICS, Tag.TAG_BYTE)
                    ? player.getPersistentData().getBoolean(ORIGINAL_NO_PHYSICS)
                    : player.noPhysics;
            player.getPersistentData().putBoolean(ORIGINAL_PLAYER_NO_PHYSICS, originalNoPhysics);
        }
        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_MAYFLY, Tag.TAG_BYTE)) {
            rememberOriginalFlight(player);
        }
        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_NO_GRAVITY, Tag.TAG_BYTE)) {
            player.getPersistentData().putBoolean(ORIGINAL_PLAYER_NO_GRAVITY, player.isNoGravity());
        }
        player.noPhysics = true;
        player.setNoGravity(true);
        if (player.isCreative()) {
            // Креатив літає в будь-якому тілі; виживання — ні (див. enforceExtendedBodyFlightPolicy).
            player.getAbilities().mayfly = true;
            updateAbilities(player);
        } else if (!player.isSpectator()) {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            updateAbilities(player);
        }
        player.setInvisible(false);
    }

    private static void startBeta16PlayerBodyPossession(ServerPlayer player, LivingEntity host) {
        player.getPersistentData().putBoolean(BETA16_PLAYER_BODY, true);
        restorePossessorBody(player);
        player.stopRiding();
        if (player.connection != null && player.getCamera() != player) {
            player.setCamera(player);
        }
        if (host instanceof Mob mob) {
            mob.setNoAi(true);
            mob.getNavigation().stop();
            mob.setTarget(null);
        }
        host.noPhysics = true;
        host.setNoGravity(true);
        applyBeta16PlayerBodyParameters(player, host);
        if (player.connection != null) {
            player.connection.teleport(host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
        } else {
            player.absMoveTo(host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
        }
        player.setDeltaMovement(host.getDeltaMovement());
        player.fallDistance = host.fallDistance;
        syncBeta16HostToPlayer(player, host);
    }

    private static void applyBeta16PlayerBodyParameters(ServerPlayer player, LivingEntity host) {
        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_MAX_UP_STEP, Tag.TAG_FLOAT)) {
            player.getPersistentData().putFloat(ORIGINAL_PLAYER_MAX_UP_STEP, ua.meekeyn.requiemunofficial.common.possession.StepHeight.get(player));
        }
        ua.meekeyn.requiemunofficial.common.possession.StepHeight.set(player, Math.max(ua.meekeyn.requiemunofficial.common.possession.StepHeight.get(player), MIN_POSSESSED_STEP_HEIGHT));

        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_NO_GRAVITY, Tag.TAG_BYTE)) {
            player.getPersistentData().putBoolean(ORIGINAL_PLAYER_NO_GRAVITY, player.isNoGravity());
        }
        updateBeta16PlayerBodyParameters(player, host);
        player.refreshDimensions();
        player.setInvisible(false);
        player.noPhysics = false;
        applyBeta16FlightAbilities(player, host);
    }

    private static void updateBeta16PlayerBodyParameters(ServerPlayer player, LivingEntity host) {
        AttributeInstance playerSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (playerSpeed != null) {
            playerSpeed.removeModifier(BETA16_PLAYER_SPEED_MODIFIER);
            double targetSpeed = beta16PlayerBodyMovementSpeed(player, host);
            double amount = targetSpeed - playerSpeed.getBaseValue();
            if (Math.abs(amount) > 1.0E-6D) {
                playerSpeed.addTransientModifier(new AttributeModifier(
                        BETA16_PLAYER_SPEED_MODIFIER,
                        amount,
                        AttributeModifier.Operation.ADD_VALUE
                ));
            }
        }
    }

    private static double beta16PlayerBodyMovementSpeed(ServerPlayer player, LivingEntity host) {
        double hostSpeed = Math.max(0.0D, hostMovementSpeedIgnoringWitchDrinking(host));
        if (host.isSprinting()) {
            // syncBeta16HostToPlayer дзеркалить прапорець спринту гравця на хоста, тому ванільний
            // множник спринту вже вбудовано в атрибут хоста; фізичний гравець застосовує власний
            // множник спринту поверх тому він не має подвоюватись для жодної категорії тіл.
            hostSpeed /= 1.3D;
        }
        EntityMobilityManager.MobilityProfile mobility = EntityMobilityManager.get(host);
        double targetSpeed;
        if (PlayerBodyMovement.usesGroundMoveControl(host) && !player.isInWater() && !player.isInLava()) {
            // Cat.customServerAiStep selects MoveControl's 1.33 speed modifier when sprinting.
            double controlSpeed = host instanceof net.minecraft.world.entity.npc.Villager
                    ? net.minecraft.world.entity.npc.Villager.SPEED_MODIFIER
                    : host instanceof net.minecraft.world.entity.animal.Cat && player.isSprinting() ? 1.33D : 1.0D;
            targetSpeed = hostSpeed * controlSpeed;
        } else if (isHumanoidWalkingHost(host)) {
            targetSpeed = hostSpeed * HUMANOID_PLAYER_BODY_SPEED_SCALE;
        } else if (mobility.canFly()
                || mobility.canSwim() && (host.isInWater() || isInPossessedLavaFluid(host))) {
            // Плавці й літуни задають абсолютну швидкість напряму (PlayerBodyMovement.prepareTravel),
            // а їхні ванільні атрибути не призначені для player-travel (дельфін має attr 1.2!), тому
            // вони використовують ту саму special-mobility шкалу, що й польоти.
            targetSpeed = hostSpeed * SPECIAL_MOBILITY_CONTROL_SCALE;
        } else {
            // shortcut: custom ground controllers retain the WIP mapping; validate their own physics before extending the adapter.
            targetSpeed = hostSpeed * hostSpeed;
        }
        return Math.max(0.0D, targetSpeed);
    }

    /**
     * Host MOVEMENT_SPEED as vanilla computes it, but without the witch drinking penalty: a
     * possessed witch must never pass that transient -0.25 (speed 0) on to the Player Body.
     */
    private static double hostMovementSpeedIgnoringWitchDrinking(LivingEntity host) {
        AttributeInstance speed = host.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return host.getAttributeValue(Attributes.MOVEMENT_SPEED);
        }
        if (speed.getModifier(WITCH_DRINKING_SPEED_MODIFIER) == null) {
            return speed.getValue();
        }
        double base = speed.getBaseValue();
        for (AttributeModifier modifier : speed.getModifiers()) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_VALUE
                    && !WITCH_DRINKING_SPEED_MODIFIER.equals(modifier.id())) {
                base += modifier.amount();
            }
        }
        double value = base;
        for (AttributeModifier modifier : speed.getModifiers()) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                    && !WITCH_DRINKING_SPEED_MODIFIER.equals(modifier.id())) {
                value += base * modifier.amount();
            }
        }
        for (AttributeModifier modifier : speed.getModifiers()) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                    && !WITCH_DRINKING_SPEED_MODIFIER.equals(modifier.id())) {
                value *= 1.0D + modifier.amount();
            }
        }
        return speed.getAttribute().value().sanitizeValue(value);
    }

    /**
     * The Player Body writes the host movement speed onto the physical player so the vanilla
     * travel pipeline keeps the host's mobility, but vanilla also derives the FOV modifier from
     * that same attribute, which would widen the camera for every possessed body. The FOV
     * calculation therefore removes the body substitution and keeps the speed an unpossessed
     * player would have, so sprint, Speed and Slowness still move the FOV like vanilla.
     */
    public static double beta16BodyFovMovementSpeed(Player player, double bodySpeed) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return bodySpeed;
        }
        AttributeModifier body = speed.getModifier(BETA16_PLAYER_SPEED_MODIFIER);
        if (body == null) {
            return bodySpeed;
        }
        double base = speed.getBaseValue();
        double substituted = base + body.amount();
        if (Math.abs(substituted) < 1.0E-6D) {
            return base;
        }
        // The body speed is the substituted base multiplied by the remaining (sprint, effect)
        // multipliers, so scaling by the pure base ratio restores the vanilla FOV speed exactly.
        return bodySpeed * (base / substituted);
    }

    private static void applyBeta16MobilityToPlayer(ServerPlayer player, LivingEntity host) {
        EntityMobilityManager.MobilityProfile mobility = EntityMobilityManager.get(host);
        if (usesExtendedPlayerBody(host)) {
            enforceExtendedBodyFlightPolicy(player);
            return;
        }
        applyBeta16FlightAbilities(player, host);
        PossessionInput input = inputForPlayer(player);
        if (!isBeta16FlyingHost(host)) {
            return;
        }

        Vec3 current = player.getDeltaMovement();
        double y = PossessionMovementController.verticalSpeed(current.y, specialMobilitySpeed(host, mobility),
                mobility.inertia(), input.jumping(), input.shifting());
        if (Math.abs(y - current.y) > 1.0E-5D) {
            player.setDeltaMovement(current.x, y, current.z);
            player.hasImpulse = true;
        }
        player.fallDistance = 0.0F;
    }

    private static void applyBeta16FlightAbilities(ServerPlayer player, LivingEntity host) {
        boolean flyingHost = isBeta16FlyingHost(host);
        player.setNoGravity(flyingHost);
        if (player.isSpectator()) {
            return;
        }
        if (!player.getPersistentData().contains(ORIGINAL_PLAYER_MAYFLY, Tag.TAG_BYTE)) {
            rememberOriginalFlight(player);
        }
        // Креатив-власник літає в будь-якому тілі, виживання — лише у природно літаючих.
        boolean mayFly = flyingHost || player.isCreative();
        boolean changed = player.getAbilities().mayfly != mayFly
                || player.getAbilities().flying && !mayFly;
        player.getAbilities().mayfly = mayFly;
        if (!mayFly) {
            player.getAbilities().flying = false;
        }
        if (changed) {
            updateAbilities(player);
        }
    }

    private static void restoreBeta16PlayerBodyParameters(ServerPlayer player) {
        player.getPersistentData().remove(BETA16_PLAYER_BODY);
        AttributeInstance playerSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (playerSpeed != null) {
            playerSpeed.removeModifier(BETA16_PLAYER_SPEED_MODIFIER);
        }
        if (player.getPersistentData().contains(ORIGINAL_PLAYER_MAX_UP_STEP, Tag.TAG_FLOAT)) {
            ua.meekeyn.requiemunofficial.common.possession.StepHeight.set(player, 
                    player.getPersistentData().getFloat(ORIGINAL_PLAYER_MAX_UP_STEP)
            );
            player.getPersistentData().remove(ORIGINAL_PLAYER_MAX_UP_STEP);
        }
        player.refreshDimensions();
    }

    private static void restorePossessorBody(ServerPlayer player) {
        if (player.getPersistentData().contains(ORIGINAL_PLAYER_NO_PHYSICS, Tag.TAG_BYTE)) {
            player.noPhysics = player.getPersistentData().getBoolean(ORIGINAL_PLAYER_NO_PHYSICS);
            player.getPersistentData().remove(ORIGINAL_PLAYER_NO_PHYSICS);
        } else if (SoulManager.getPossessedEntityId(player) == null) {
            player.noPhysics = false;
        }
        if (player.getPersistentData().contains(ORIGINAL_PLAYER_MAYFLY, Tag.TAG_BYTE)) {
            boolean wasCreative = player.getPersistentData().getBoolean(ORIGINAL_PLAYER_FLIGHT_CREATIVE);
            if (player.isSpectator()) {
                // Наблюдатель всегда летает: не отнимаем полёт, иначе игрок падает сквозь мир.
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
            } else if (!player.isCreative() && wasCreative) {
                // Режим змінили з креативу під час одержимості: креативний політ не повертаємо.
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
            } else if (!player.isCreative()) {
                player.getAbilities().mayfly = player.getPersistentData().getBoolean(ORIGINAL_PLAYER_MAYFLY);
                player.getAbilities().flying = player.getAbilities().mayfly
                        && player.getPersistentData().getBoolean(ORIGINAL_PLAYER_FLYING);
            } else if (!player.isSpectator()) {
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = player.getPersistentData().getBoolean(ORIGINAL_PLAYER_FLYING);
            }
            player.getPersistentData().remove(ORIGINAL_PLAYER_MAYFLY);
            player.getPersistentData().remove(ORIGINAL_PLAYER_FLYING);
            player.getPersistentData().remove(ORIGINAL_PLAYER_FLIGHT_CREATIVE);
            updateAbilities(player);
        }
        if (player.getPersistentData().contains(ORIGINAL_PLAYER_NO_GRAVITY, Tag.TAG_BYTE)) {
            player.setNoGravity(player.getPersistentData().getBoolean(ORIGINAL_PLAYER_NO_GRAVITY));
            player.getPersistentData().remove(ORIGINAL_PLAYER_NO_GRAVITY);
        }
    }

    private static void updateAbilities(ServerPlayer player) {
        if (player.connection != null && player.connection.getConnection() != null) {
            player.onUpdateAbilities();
        }
    }

    private static LivingEntity findHost(ServerPlayer player, UUID hostId) {
        for (ServerLevel level : player.getServer().getAllLevels()) {
            Entity entity = level.getEntity(hostId);
            if (entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    private static UUID getPossessor(LivingEntity host) {
        return host.getPersistentData().hasUUID(POSSESSOR)
                ? host.getPersistentData().getUUID(POSSESSOR)
                : null;
    }

    private static void holdSpiderAi(Spider spider) {
        SPIDER_AI_HOLD.put(spider.getUUID(), SPIDER_CONTROL_RETURN_TICKS);
    }

    private static boolean isWithinOwnBodySplitGuard(ServerPlayer player) {
        Long releasedAt = LAST_HOST_RELEASE_AT.get(player.getUUID());
        if (releasedAt == null) {
            return false;
        }
        long elapsed = player.level().getGameTime() - releasedAt;
        if (elapsed >= 0 && elapsed < OWN_BODY_SPLIT_AFTER_RELEASE_GUARD_TICKS) {
            return true;
        }
        LAST_HOST_RELEASE_AT.remove(player.getUUID());
        return false;
    }

    private static boolean isWithinReleaseInputGrace(ServerPlayer player) {
        Long startedAt = POSSESSION_STARTED_AT.get(player.getUUID());
        return startedAt != null
                && player.level().getGameTime() - startedAt < RELEASE_INPUT_GRACE_TICKS;
    }

    private static float clampInput(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0.0F;
        }
        return Math.max(-1.0F, Math.min(1.0F, value));
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private record HeldTarget(LivingEntity target, long until) {
    }

    private record PendingPossession(UUID targetId, long completeGameTime) {
    }

    private record PossessionInput(float forward,
                                   float strafe,
                                   boolean jumping,
                                   boolean shifting,
                                   float yRot,
                                   float xRot,
                                   boolean sprinting,
                                   long receivedAt, UUID hostId, ResourceKey<Level> dimension) {
        private PossessionInput(float forward, float strafe, boolean jumping, boolean shifting,
                                float yRot, float xRot) {
            this(forward, strafe, jumping, shifting, yRot, xRot, false, Long.MIN_VALUE, null, null);
        }
    }

    private record PossessionControl(ServerPlayer player, LivingEntity host) {
    }

    private record RiddenDrive(float strafe, float forward, float speed, float yRot) {
    }
}
