package ua.meekeyn.requiemunofficial.common.compat.alexsmobs;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.PossessionAbility;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects.Style;
import ua.meekeyn.requiemunofficial.common.possession.AbilityElement;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.EntityMobilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionSummons;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.util.ModTags;

/** Власні здібності мобів Alex's Mobs (alexsmobs). Викликається, лише якщо мод встановлено. */
public final class AlexsMobsAbilities {

    private static final String MOD = "alexsmobs";
    private static final String MIMIC_STATE = "com.github.alexthe666.alexsmobs.entity.EntityMimicOctopus$MimicState";
    private static final int MAX_SEGMENTS = 64;
    /** Сом ковтає лише здобич, слабшу за цю межу здоров'я. */
    private static final float SWALLOW_MAX_HEALTH = 30.0F;

    private static final Set<String> SLEEPERS = Set.of("bunfungus", "cachalot_whale", "jerboa", "potoo",
            "snow_leopard", "tiger");
    private static final Set<String> SITTERS = Set.of("gelada_monkey", "seagull", "snow_leopard", "tasmanian_devil",
            "tiger");

    private AlexsMobsAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar.sameBody(AlexsMobsAbilities::isOwnSegment);
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, AlexsMobsAbilities::onEntityTick);
        registerAttacks(registrar);
        registerPounces(registrar);
        registerCharges(registrar);
        registerRanged(registrar);
        registerArea(registrar);
        registerGrabs(registrar);
        registerUtility(registrar);
    }

    // ---------------------------------------------------------------- реєстрація

    /** Вбудована атака цих мобів навмання вибирає анімацію, частина яких не завдає шкоди. */
    private static void registerAttacks(CompatRegistrar registrar) {
        registrar.attack("tasmanian_devil", 15, 4.5D, ctx -> nativeAttack(ctx, "ANIMATION_ATTACK"))
                .attack("gelada_monkey", 18, 4.5D, ctx -> nativeAttack(ctx,
                        ctx.host().getRandom().nextBoolean() ? "ANIMATION_SWIPE_L" : "ANIMATION_SWIPE_R"))
                .attack("shoebill", 22, 4.5D, ctx -> nativeAttack(ctx, "ANIMATION_ATTACK"));
    }

    private static void registerPounces(CompatRegistrar registrar) {
        registrar.ability("roadrunner", 40, 8.0D, ctx -> cue(ctx, "roadrunner_meep") && leap(ctx, 1.8D, 0.25D))
                .ability("gazelle", 40, 8.0D, ctx -> leap(ctx, 1.8D, 0.25D))
                .ability("bone_serpent", 80, 12.0D, ctx -> lunge(ctx, 1.5D, 0.6D, 8.0F, 0.6D,
                        style(AbilityElement.FIRE, null, "bone_serpent_idle")))
                .ability("orca", 80, 12.0D, ctx -> animate(ctx, "ANIMATION_BITE")
                        && lunge(ctx, 1.6D, 0.6D, 12.0F, 0.8D, plain("orca_idle")))
                .ability("hammerhead_shark", 60, 12.0D, ctx -> lunge(ctx, 1.6D, 0.4D, 7.0F, 0.5D, silent()))
                .ability("komodo_dragon", 80, 8.0D, ctx -> lunge(ctx, 1.0D, 0.35D, 6.0F, 0.2D,
                        plain("komodo_dragon_idle").withEffect(vanilla(MobEffects.POISON, 200, 0))))
                .ability("centipede_head", 80, 8.0D, ctx -> lunge(ctx, 1.1D, 0.4D, 8.0F, 0.2D,
                        plain("centipede_attack").withEffect(vanilla(MobEffects.POISON, 200, 1))))
                .ability("raccoon", 50, 6.0D, ctx -> animate(ctx, "ANIMATION_ATTACK")
                        && lunge(ctx, 0.9D, 0.4D, 3.0F, 0.3D, plain("raccoon_idle")))
                .ability("shoebill", 60, 6.0D, ctx -> animate(ctx, "ANIMATION_ATTACK")
                        && lunge(ctx, 0.9D, 0.3D, 6.0F, 0.4D, silent()))
                .ability("soul_vulture", 80, 12.0D, AlexsMobsAbilities::soulTackle)
                .ability("snow_leopard", 80, 10.0D, ctx -> flagged(ctx, "setTackling", 14)
                        && lunge(ctx, 1.4D, 0.5D, 9.0F, 0.4D, plain("snow_leopard_idle")))
                .ability("alligator_snapping_turtle", 80, 5.0D, ctx -> lunge(ctx, 0.8D, 0.25D, 9.0F, 0.0D,
                        silent().withEffect(vanilla(MobEffects.MOVEMENT_SLOWDOWN, 60, 2))))
                .ability("stradpole", 60, 8.0D, ctx -> lunge(ctx, 1.1D, 0.5D, 3.0F, 0.7D,
                        style(AbilityElement.FIRE, null, null)))
                .ability("kangaroo", 40, 8.0D, ctx -> animate(ctx, "ANIMATION_KICK")
                        && lunge(ctx, 1.2D, 0.7D, 6.0F, 1.2D, plain("kangaroo_idle")))
                .ability("leafcutter_ant", 80, 12.0D, AlexsMobsAbilities::callAnts)
                .ability("bald_eagle", 60, 12.0D, ctx -> flagged(ctx, "setTackling", 14)
                        && lunge(ctx, 1.5D, 0.2D, 5.0F, 0.3D, plain("bald_eagle_idle")))
                .ability("tiger", 100, 12.0D, ctx -> animate(ctx, "ANIMATION_LEAP")
                        && lunge(ctx, 1.4D, 0.5D, 12.0F, 0.0D, plain("tiger_angry")
                        .withEffect(vanilla(MobEffects.MOVEMENT_SLOWDOWN, 40, 3))))
                .ability("tarantula_hawk", 100, 10.0D, ctx -> lunge(ctx, 1.2D, 0.3D, 6.0F, 0.0D,
                        withModEffect(plain("tarantula_hawk_wing"), "debilitating_sting", 200, 0)))
                .ability("frilled_shark", 80, 10.0D, ctx -> animate(ctx, "ANIMATION_ATTACK")
                        && lunge(ctx, 1.2D, 0.3D, 6.0F, 0.2D, withModEffect(silent(), "exsanguination", 100, 2)))
                .ability("laviathan", 80, 12.0D, ctx -> lunge(ctx, 1.4D, 0.3D, 10.0F, 1.0D, plain("laviathan_idle")))
                .ability("sea_bear", 80, 12.0D, ctx -> animate(ctx, "ANIMATION_ATTACK")
                        && lunge(ctx, 1.4D, 0.4D, 9.0F, 0.8D, silent()))
                .ability("skelewag", 60, 12.0D, ctx -> animate(ctx, "ANIMATION_STAB")
                        && lunge(ctx, 1.6D, 0.4D, 6.0F, 0.8D, plain("skelewag_idle")))
                .ability("murmur_head", 60, 12.0D, ctx -> lunge(ctx, 1.4D, 0.2D, 6.0F, 0.2D, plain("murmur_attack")))
                .ability("crow", 50, 10.0D, ctx -> perform(ctx, "peck")
                        && lunge(ctx, 1.3D, 0.2D, 2.0F, 0.2D, plain("crow_idle")))
                .ability("seagull", 50, 10.0D, ctx -> perform(ctx, "peck")
                        && lunge(ctx, 1.3D, 0.2D, 2.0F, 0.2D, plain("seagull_idle")))
                .ability("toucan", 50, 10.0D, ctx -> perform(ctx, "peck")
                        && lunge(ctx, 1.3D, 0.2D, 2.0F, 0.2D, plain("toucan_idle")))
                .ability("jerboa", 30, 8.0D, ctx -> perform(ctx, "startJumping") && cue(ctx, "jerboa_idle")
                        && leap(ctx, 1.1D, 0.85D))
                .ability("potoo", 50, 8.0D, ctx -> perform(ctx, "openMouth", 30) && cue(ctx, "potoo_call")
                        && leap(ctx, 1.2D, 0.3D))
                .ability("flying_fish", 50, 8.0D, ctx -> flagged(ctx, "setGliding", 30) && jump(ctx, 1.4D, 0.8D))
                .ability("sugar_glider", 60, 8.0D, AlexsMobsAbilities::glide);
        for (String darting : List.of("fly", "blobfish", "seal", "cockroach", "comb_jelly", "devils_hole_pupfish",
                "triops")) {
            registrar.ability(darting, 30, 8.0D, ctx -> leap(ctx, 1.2D, 0.2D));
        }
        registrar.ability("emu", 40, 8.0D, AlexsMobsAbilities::dodge);
    }

    private static void registerCharges(CompatRegistrar registrar) {
        registrar.ability("moose", 100, 12.0D, ctx -> animate(ctx, "ANIMATION_ATTACK")
                        && charge(ctx, 0.75D, 16, 9.0F, 1.2D, 0.4D, plain("moose_idle"), null, null))
                .ability("tusklin", 100, 12.0D, ctx -> animate(ctx, "ANIMATION_FLING")
                        && charge(ctx, 0.75D, 16, 10.0F, 1.2D, 0.6D, plain("tusklin_idle"), null, null))
                .ability("bison", 120, 12.0D, ctx -> animate(ctx, "ANIMATION_ATTACK")
                        && charge(ctx, 0.85D, 24, 10.0F, 1.5D, 0.5D, plain("bison_idle"), null, null))
                .ability("rhinoceros", 120, 12.0D, ctx -> animate(ctx, "ANIMATION_FLING")
                        && charge(ctx, 0.85D, 24, 12.0F, 1.6D, 0.6D, plain("rhinoceros_idle"), null, null))
                .ability("cachalot_whale", 200, 24.0D, ctx -> charge(ctx, 1.2D, 24, 20.0F, 1.8D, 0.4D,
                        plain("cachalot_whale_click"), null, null))
                .ability("rocky_roller", 120, 12.0D, AlexsMobsAbilities::roll)
                .ability("terrapin", 100, 8.0D, AlexsMobsAbilities::spin);
    }

    private static void registerRanged(CompatRegistrar registrar) {
        registrar.ability("crimson_mosquito", 60, 16.0D, ctx ->
                        volley(ctx, "mosquito_spit", 3, 5, 1.5F, 3.0F, SoundEvents.LLAMA_SPIT))
                .ability("capuchin_monkey", 40, 16.0D, ctx -> {
                    animate(ctx, "ANIMATION_THROW");
                    AbilityTasks.later(ctx, 5, () -> shoot(ctx, "tossed_item", 1.2F, 2.0F, SoundEvents.WITCH_THROW));
                    return true;
                })
                .ability("guster", 100, 6.0D, AlexsMobsAbilities::sandstorm)
                .ability("warped_mosco", 140, 20.0D, AlexsMobsAbilities::mosco)
                .ability("straddler", 100, 24.0D, ctx -> {
                    animate(ctx, "ANIMATION_LAUNCH");
                    AbilityTasks.later(ctx, 20, () -> launchStradpole(ctx));
                    return true;
                })
                .ability("void_worm", 160, 48.0D, ctx -> {
                    // Снаряди наводяться на getTarget() тіла.
                    hold(ctx, 100);
                    perform(ctx, "openMouth", 40);
                    return volley(ctx, "void_worm_shot", 5, 8, 1.0F, 6.0F, SoundEvents.DROWNED_SHOOT);
                })
                .ability("froststalker", 120, 16.0D, ctx -> {
                    AbilityTasks.whilePossessed(ctx, 20, 5, elapsed -> {
                        for (int i = 0; i < 4; i++) {
                            shoot(ctx, "ice_shard", 0.9F, 18.0F, i == 0 ? SoundEvents.GLASS_BREAK : null);
                        }
                        return true;
                    });
                    return true;
                })
                .ability("flutter", 60, 16.0D, ctx -> {
                    hold(ctx, 60);
                    return volley(ctx, "pollen_ball", 3, 10, 0.7F, 5.0F, SoundEvents.LLAMA_SPIT);
                })
                .ability("mudskipper", 40, 16.0D, ctx -> perform(ctx, "openMouth", 10)
                        && shoot(ctx, "mud_ball", 1.6F, 2.0F, sound("mudskipper_spit")))
                .ability("mimicube", 40, 16.0D, AlexsMobsAbilities::mimicubeShot)
                .ability("farseer", 160, 24.0D, AlexsMobsAbilities::farseerBeam)
                .ability("mungus", 160, 16.0D, AlexsMobsAbilities::sporeBeam)
                .ability("skunk", 160, 8.0D, ctx -> {
                    CompatReflection.call(ctx.host(), "setSprayYaw", ctx.player().getYRot());
                    perform(ctx, "setSprayTime", 40);
                    AbilityEffects.breath(ctx, style(AbilityElement.GENERIC, "smelly", "skunk_spray")
                            .withEffect(vanilla(MobEffects.CONFUSION, 200, 0)), 6.0D, 45.0D, 1.0F, 40, 10, false);
                    return true;
                });
    }

    private static void registerArea(CompatRegistrar registrar) {
        registrar.ability("grizzly_bear", 100, 5.0D, ctx -> {
                    CompatReflection.call(ctx.host(), "setStanding", true);
                    animate(ctx, "ANIMATION_MAUL");
                    cue(ctx, "grizzly_bear_idle");
                    AbilityTasks.whilePossessed(ctx, 30, 1, elapsed -> {
                        if (elapsed == 4 || elapsed == 15 || elapsed == 26) {
                            swipe(ctx, 3.0D, 100.0D, 6.0F, 0.3D, 0.1D, silent());
                        }
                        return true;
                    }, () -> CompatReflection.call(ctx.host(), "setStanding", false));
                    return true;
                })
                .ability("anteater", 80, 5.0D, ctx -> {
                    animate(ctx, "ANIMATION_SLASH_L");
                    AbilityTasks.later(ctx, 7, () -> swipe(ctx, 2.5D, 110.0D, 6.0F, 0.3D, 0.1D, silent()));
                    AbilityTasks.later(ctx, 14, () -> animate(ctx, "ANIMATION_SLASH_R"));
                    AbilityTasks.later(ctx, 21, () -> swipe(ctx, 2.5D, 110.0D, 6.0F, 0.5D, 0.2D, silent()));
                    return true;
                })
                .ability("mantis_shrimp", 60, 5.0D, ctx -> {
                    perform(ctx, "punch");
                    AbilityTasks.later(ctx, 4, () -> {
                        cue(ctx, "mantis_shrimp_snap");
                        // Удар кавітацією: на суші підпалює, у воді ні.
                        AbilityElement element = ctx.host().isInWater() ? AbilityElement.GENERIC : AbilityElement.FIRE;
                        swipe(ctx, 3.0D, 50.0D, 8.0F, 1.7D, 0.5D, Style.of(element));
                    });
                    return true;
                })
                .ability("gorilla", 160, 6.0D, ctx -> {
                    animate(ctx, "ANIMATION_POUNDCHEST");
                    AbilityTasks.later(ctx, 10, () -> AbilityEffects.slam(ctx, plain("gorilla_idle")
                            .withEffect(vanilla(MobEffects.WEAKNESS, 100, 0)), ctx.host().position(), 5.0D, 3.0F,
                            1.0D, 0.25D));
                    return true;
                })
                .ability("elephant", 140, 8.0D, ctx -> {
                    animate(ctx, "ANIMATION_STOMP");
                    cue(ctx, "elephant_trumpet");
                    AbilityTasks.later(ctx, 17, () -> AbilityEffects.slam(ctx, Style.of(AbilityElement.GENERIC),
                            ctx.host().position(), 6.0D, 12.0F, 1.0D, 0.6D));
                    return true;
                })
                .ability("dropbear", 100, 8.0D, ctx -> leapSlam(ctx, 0.9D, 0.95D, 3.5D, 7.0F, 0.5D, 0.5D, null))
                .ability("bunfungus", 100, 8.0D, ctx -> cue(ctx, "bunfungus_jump")
                        && leapSlam(ctx, 1.0D, 0.95D, 3.5D, 8.0F, 0.9D, 0.5D, "ANIMATION_BELLY"))
                .ability("sunbird", 200, 8.0D, ctx -> {
                    CompatReflection.call(ctx.host(), "setScorching", true);
                    AbilityTasks.whilePossessed(ctx, 51, 1, elapsed -> {
                        if (elapsed >= 20 && elapsed % 10 == 0) {
                            AbilityEffects.slam(ctx, withModEffect(style(AbilityElement.FIRE, null, "sunbird_idle"),
                                    "sunbird_curse", 200, 0), ctx.host().position(), 7.0D, 3.0F, 0.0D, 0.0D);
                        }
                        return true;
                    }, () -> CompatReflection.call(ctx.host(), "setScorching", false));
                    return true;
                })
                .ability("skreecher", 160, 8.0D, ctx -> {
                    AbilityTasks.whilePossessed(ctx, 25, 8, elapsed -> {
                        AbilityEffects.slam(ctx, style(AbilityElement.GENERIC, "skulk_boom", elapsed == 24
                                ? "skreecher_call" : "skreecher_clap").withEffect(vanilla(MobEffects.DARKNESS, 120, 0)),
                                ctx.host().position(), 8.0D, 2.0F, 0.0D, 0.0D);
                        return true;
                    });
                    return true;
                })
                .ability("banana_slug", 160, 4.0D, ctx -> {
                    AbilityEffects.cloud(ctx, new Style(AbilityElement.GENERIC, ParticleTypes.ITEM_SLIME,
                            sound("banana_slug_slime_expand"), vanilla(MobEffects.MOVEMENT_SLOWDOWN, 60, 2)),
                            ctx.host().position(), 2.5D, 0.0F, 160, 20);
                    return true;
                })
                .ability("mimic_octopus", 160, 16.0D, AlexsMobsAbilities::mimic)
                .ability("tasmanian_devil", 200, 8.0D, ctx -> animate(ctx, "ANIMATION_HOWL")
                        && scare(ctx, 16.0D, "tasmanian_devil_roar"))
                .ability("gelada_monkey", 160, 8.0D, ctx -> animate(ctx, "ANIMATION_CHEST")
                        && scare(ctx, 8.0D, "gelada_monkey_idle"))
                .ability("rattlesnake", 160, 8.0D, ctx -> flagged(ctx, "setRattling", 50)
                        && scare(ctx, 8.0D, "rattlesnake_loop"));
    }

    private static void registerGrabs(CompatRegistrar registrar) {
        registrar.ability("crocodile", 140, 5.0D, ctx -> animate(ctx, "ANIMATION_DEATHROLL")
                        && grab(ctx, 41, 10, 5.0F, plain("crocodile_bite"), null))
                .ability("lobster", 80, 4.0D, ctx -> grab(ctx, 31, 10, 2.0F, plain("lobster_attack"), null))
                .ability("warped_toad", 60, 10.0D, AlexsMobsAbilities::tongue)
                .ability("anaconda", 160, 5.0D, ctx -> {
                    if (ctx.target() == null) {
                        return false;
                    }
                    hold(ctx, 81);
                    CompatReflection.call(ctx.host(), "setStrangling", true);
                    return grab(ctx, 81, 20, 4.0F, plain("anaconda_attack"),
                            () -> CompatReflection.call(ctx.host(), "setStrangling", false));
                })
                .ability("giant_squid", 160, 8.0D, ctx -> grab(ctx, 61, 15, 6.0F, plain("giant_squid_tentacle"), null))
                .ability("caiman", 120, 5.0D, ctx -> {
                    if (ctx.target() == null) {
                        return false;
                    }
                    perform(ctx, "setHeldMobId", ctx.target().getId());
                    return grab(ctx, 41, 10, 3.0F, plain("caiman_splash"), () -> perform(ctx, "setHeldMobId", -1));
                })
                .ability("catfish", 60, 4.0D, AlexsMobsAbilities::swallow);
    }

    private static void registerUtility(CompatRegistrar registrar) {
        registrar.ability("hummingbird", 60, 8.0D, ctx -> pollinate(ctx, 3) || leap(ctx, 1.1D, 0.2D))
                .ability("platypus", 200, 8.0D, ctx -> flagged(ctx, "setSensingVisual", 40)
                        && reveal(ctx, 16.0D, 100, "platypus_idle"))
                .ability("maned_wolf", 200, 8.0D, ctx -> cue(ctx, "maned_wolf_idle")
                        && perform(ctx, "setShakingTime", 100))
                .ability("blue_jay", 400, 8.0D, ctx -> perform(ctx, "setSingTime", 60)
                        && reveal(ctx, 32.0D, 200, "blue_jay_song"))
                .ability("rain_frog", 6000, 8.0D, ctx -> {
                    perform(ctx, "setDanceTime", 60);
                    cue(ctx, "rain_frog_idle");
                    AbilityTasks.later(ctx, 60, () -> CompatReflection.call(ctx.host(), "changeWeather"));
                    return true;
                })
                .ability("underminer", 300, 8.0D, ctx -> {
                    cue(ctx, "underminer_idle");
                    return ctx.host().addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0, false, false));
                })
                .ability("murmur", 200, 16.0D, AlexsMobsAbilities::sendHead);
    }

    // ---------------------------------------------------------------- здібності окремих мобів

    private static boolean soulTackle(AbilityContext ctx) {
        flagged(ctx, "setTackling", 14);
        return lunge(ctx, 1.5D, 0.2D, 6.0F, 0.2D, style(AbilityElement.GENERIC, null, "soul_vulture_idle"), victim -> {
            ctx.host().heal(6.0F);
            if (ctx.host().level() instanceof ServerLevel level) {
                AbilityEffects.particles(level, ParticleTypes.SOUL, victim.getBoundingBox().getCenter(), 8,
                        new Vec3(0.3D, 0.3D, 0.3D), 0.03D);
            }
        });
    }

    private static boolean callAnts(AbilityContext ctx) {
        animate(ctx, "ANIMATION_BITE");
        if (AbilityEffects.targetValid(ctx)) {
            for (Mob ant : ctx.host().level().getEntitiesOfClass(Mob.class, ctx.host().getBoundingBox().inflate(16.0D),
                    mob -> mob != ctx.host() && mob.getType() == ctx.host().getType()
                            && PossessionManager.getPossessorId(mob) == null)) {
                ant.setTarget(ctx.target());
            }
        }
        return lunge(ctx, 0.8D, 0.35D, 4.0F, 0.1D, silent());
    }

    private static boolean glide(AbilityContext ctx) {
        MobEffectInstance falling = new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false);
        flagged(ctx, "setGliding", 60);
        ctx.host().addEffect(new MobEffectInstance(falling));
        // Падіння одержимого тіла обчислює гравець.
        ctx.player().addEffect(falling);
        cue(ctx, "sugar_glider_idle");
        return jump(ctx, 1.2D, 0.8D);
    }

    private static boolean dodge(AbilityContext ctx) {
        if (ctx.host().isPassenger()) {
            return false;
        }
        boolean left = ctx.host().getRandom().nextBoolean();
        animate(ctx, left ? "ANIMATION_DODGE_LEFT" : "ANIMATION_DODGE_RIGHT");
        ctx.host().addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 15, 2, false, false));
        setMotion(body(ctx), flatLook(ctx).yRot((left ? 1.0F : -1.0F) * Mth.HALF_PI).scale(1.0D).add(0.0D, 0.3D, 0.0D));
        return true;
    }

    private static boolean roll(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        CompatReflection.call(host, "setRolling", true);
        // Поки триває пауза, мод лише показує кочення: його власна шкода не розрізняє союзників.
        AbilityTasks.whilePossessed(ctx, 30, 1, elapsed -> CompatReflection.setField(host, "rollCooldown", 2));
        Style quake = withModEffect(plain("rocky_roller_earthquake"), "earthquake", 20, 0);
        return charge(ctx, 0.65D, 30, 6.0F, 1.0D, 0.5D, plain("rocky_roller_idle"),
                () -> AbilityEffects.slam(ctx, quake, host.position(), 6.0D, 5.0F, 0.6D, 0.5D),
                () -> CompatReflection.call(host, "setRolling", false));
    }

    private static boolean spin(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        CompatReflection.setField(host, "spinCounter", 0);
        CompatReflection.call(host, "spinFor", 50);
        // Власне обертання мода б'є всіх без винятку після 5 тіків, тож лічильник не росте; нуль щотіку додавав би розгін.
        AbilityTasks.whilePossessed(ctx, 30, 1, elapsed ->
                CompatReflection.setField(host, "spinCounter", elapsed == 0 ? 0 : 1));
        return charge(ctx, 0.7D, 30, 6.0F, 0.6D, 0.2D, silent(), null, () -> {
            CompatReflection.call(host, "setSpinning", false);
            CompatReflection.setField(host, "spinCounter", 0);
        });
    }

    /** Піщаний вихор: піднімає й крутить усіх поряд. */
    private static boolean sandstorm(AbilityContext ctx) {
        Style sand = style(AbilityElement.GENERIC, "guster_sand_spin", null).withSound(SoundEvents.SAND_BREAK);
        AbilityTasks.whilePossessed(ctx, 50, 1, elapsed -> {
            LivingEntity host = ctx.host();
            Vec3 center = host.position();
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, center, 5.0D)) {
                Vec3 offset = victim.position().subtract(center).multiply(1.0D, 0.0D, 1.0D);
                Vec3 out = offset.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : offset.normalize();
                Vec3 wanted = center.add(out.yRot(0.5F).scale(2.0D + elapsed * 0.03D));
                Vec3 motion = wanted.subtract(victim.position()).multiply(0.5D, 0.0D, 0.5D);
                double free = 1.0D - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                if (free > 0.0D) {
                    setMotion(bodyOf(victim), motion.scale(free).add(0.0D, 0.12D * free, 0.0D));
                    victim.fallDistance = 0.0F;
                }
                if (elapsed % 10 == 0) {
                    AbilityEffects.hit(ctx, victim, 2.0F, sand);
                }
            }
            if (host.level() instanceof ServerLevel level) {
                double angle = elapsed * 0.7D;
                for (int i = 0; i < 6; i++) {
                    double at = angle + i * Math.PI / 3.0D;
                    AbilityEffects.particles(level, sand.particle() == null ? ParticleTypes.CLOUD : sand.particle(),
                            center.add(Math.cos(at) * 3.0D, i * 0.4D, Math.sin(at) * 3.0D), 1, Vec3.ZERO, 0.0D);
                }
            }
            if (elapsed % 10 == 0) {
                AbilityEffects.playSound(host, SoundEvents.SAND_BREAK);
            }
            return true;
        });
        return true;
    }

    private static boolean mosco(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        cue(ctx, "warped_mosco_idle");
        if (ctx.target() != null && host.distanceTo(ctx.target()) < 6.0F) {
            animate(ctx, "ANIMATION_SLAM");
            AbilityTasks.later(ctx, 19, () -> AbilityEffects.slam(ctx, Style.of(AbilityElement.GENERIC),
                    host.position(), 5.0D, 14.0F, 1.2D, 0.6D));
            return true;
        }
        animate(ctx, "ANIMATION_SPIT");
        return volley(ctx, "hemolymph", 6, 6, 1.6F, 5.0F, SoundEvents.LLAMA_SPIT);
    }

    private static void launchStradpole(AbilityContext ctx) {
        Entity pole = create(ctx, "stradpole");
        if (pole == null) {
            return;
        }
        CompatReflection.call(pole, "setParentId", ctx.host().getUUID());
        if (launch(ctx, pole, 2.0F, 0.0F)) {
            AbilityEffects.playSound(ctx.host(), SoundEvents.CROSSBOW_SHOOT);
        }
    }

    private static boolean mimicubeShot(AbilityContext ctx) {
        // Стріляти з інших предметів мімікуб мода не вміє: з луком він сам падає з помилкою.
        if (ctx.target() != null && ctx.host() instanceof RangedAttackMob ranged
                && ctx.host().getMainHandItem().getItem() instanceof TridentItem) {
            ranged.performRangedAttack(ctx.target(), 1.0F);
            PossessionManager.markProvokedByPossessedHost(ctx.host(), ctx.target());
            return true;
        }
        return cue(ctx, "mimicube_jump") && jump(ctx, 1.0D, 0.6D);
    }

    private static boolean farseerBeam(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        cue(ctx, "farseer_beam");
        CompatReflection.call(host, "setAngry", true);
        LivingEntity target = ctx.target();
        if (target != null) {
            hold(ctx, 40);
            setData(host, "LASER_ENTITY_ID", target.getId());
        }
        Style style = new Style(AbilityElement.LIGHTNING, particle("static_spark"), null, null);
        AbilityTasks.whilePossessed(ctx, 40, 1, elapsed -> {
            boolean strike = elapsed % 10 == 9;
            AbilityEffects.beamTick(ctx, style, 24.0D, 0.4D, strike ? 6.0F : -1.0F, false);
            setData(host, "LASER_ATTACK_LVL", elapsed % 10 + 1);
            return true;
        }, () -> {
            setData(host, "LASER_ENTITY_ID", -1);
            setData(host, "LASER_ATTACK_LVL", 0);
            CompatReflection.call(host, "setAngry", false);
        });
        return true;
    }

    /** Споровий промінь: наприкінці вдобрює рослину, на яку дивиться гравець. */
    private static boolean sporeBeam(AbilityContext ctx) {
        AbilityEffects.beam(ctx, new Style(AbilityElement.GENERIC, ParticleTypes.MYCELIUM, sound("mungus_laser_loop"),
                null), 16.0D, 0.4D, 2.0F, 40, 10, false);
        AbilityTasks.later(ctx, 40, () -> {
            LivingEntity host = ctx.host();
            Vec3 eye = host.getEyePosition();
            BlockHitResult hit = host.level().clip(new ClipContext(eye,
                    eye.add(ctx.player().getLookAngle().scale(16.0D)), ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, host));
            boolean grown = hit.getType() == HitResult.Type.BLOCK && AbilityEffects.canGrief(host)
                    && host.level() instanceof ServerLevel level && grow(level, hit.getBlockPos());
            cue(ctx, grown ? "mungus_laser_grow" : "mungus_laser_end");
        });
        return true;
    }

    private static boolean mimic(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        boolean water = host.isInWaterOrBubble();
        Object state = CompatReflection.staticField(MIMIC_STATE, water ? "GUARDIAN" : "CREEPER");
        if (state != null) {
            CompatReflection.call(host, "setMimicState", state);
            // Після цього лічильника мод сам повертає звичайний вигляд.
            CompatReflection.setField(host, "stopMimicCooldown", 60);
        }
        if (water) {
            AbilityTasks.later(ctx, 20, () -> AbilityEffects.beam(ctx, new Style(AbilityElement.GENERIC,
                    ParticleTypes.BUBBLE, SoundEvents.GUARDIAN_ATTACK, null), 14.0D, 0.3D, 6.0F, 1, 1, false));
        } else {
            AbilityEffects.playSound(host, SoundEvents.CREEPER_PRIMED);
            AbilityTasks.later(ctx, 25, () -> AbilityEffects.explosion(ctx, host.position(), 2.0F, false, false));
        }
        return true;
    }

    private static boolean tongue(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        LivingEntity host = ctx.host();
        // З утримуваною ціллю мод сам показує язик, тягне здобич і завдає удару.
        PossessionManager.holdTarget(host, target, 12);
        CompatReflection.call(host, "setTongueLength", host.distanceTo(target));
        CompatReflection.call(host, "setTongueOut", true);
        AbilityEffects.hit(ctx, target, 4.0F, silent());
        Vec3 pull = host.position().subtract(target.position()).normalize().scale(1.2D);
        push(target, new Vec3(pull.x, Math.max(0.25D, pull.y), pull.z));
        AbilityEffects.playSound(host, SoundEvents.FROG_TONGUE);
        return true;
    }

    /** Великий сом ковтає дрібного моба, менші — предмети; повний випльовує. Інакше ривок. */
    private static boolean swallow(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (Boolean.TRUE.equals(CompatReflection.get(host, "canSpit"))) {
            return perform(ctx, "spit");
        }
        if (Integer.valueOf(2).equals(CompatReflection.get(host, "getCatfishSize"))) {
            if (ctx.target() instanceof Mob prey && canSwallow(host, prey)
                    && Boolean.TRUE.equals(CompatReflection.get(host, "swallowEntity", prey))) {
                prey.discard();
                return true;
            }
        } else {
            for (ItemEntity item : host.level().getEntitiesOfClass(ItemEntity.class,
                    host.getBoundingBox().inflate(2.0D), item -> item.isAlive() && !item.hasPickUpDelay())) {
                CompatReflection.call(host, "swallowEntity", item);
                return true;
            }
        }
        return leap(ctx, 1.1D, 0.2D);
    }

    private static boolean canSwallow(LivingEntity host, Mob prey) {
        // Мод зберігає лише власні дані моба, тож одержимих, прикликаних, приручених і названих не чіпаємо.
        return prey.getHealth() <= SWALLOW_MAX_HEALTH && prey.getBbWidth() <= host.getBbWidth()
                && !prey.getType().is(ModTags.POSSESSABLE_BOSSES) && !prey.hasCustomName()
                && !prey.isPersistenceRequired() && !prey.isVehicle() && !prey.isPassenger()
                && !(prey instanceof net.minecraft.world.entity.OwnableEntity owned && owned.getOwnerUUID() != null)
                && PossessionManager.getPossessorId(prey) == null && !PossessionSummons.isSummon(prey);
    }

    /** Голова мурмура — окремий моб із власним ШІ: даємо їй ціль, далі вона нападає сама. */
    private static boolean sendHead(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null || !(CompatReflection.get(ctx.host(), "getHead") instanceof Mob head) || !head.isAlive()) {
            return false;
        }
        hold(ctx, 160);
        head.setTarget(target);
        CompatReflection.call(head, "setPulledIn", false);
        cue(ctx, "murmur_anger");
        PossessionManager.markProvokedByPossessedHost(ctx.host(), target);
        AbilityTasks.whilePossessed(ctx, 160, 1, elapsed -> AbilityEffects.targetValid(ctx) && head.isAlive(), () -> {
            if (head.getTarget() == target) {
                head.setTarget(null);
            }
        });
        return true;
    }

    // ---------------------------------------------------------------- спільні рухи й удари

    private static boolean leap(AbilityContext ctx, double forward, double up) {
        if (ctx.host().isPassenger()) {
            return false;
        }
        ctx.host().fallDistance = 0.0F;
        setMotion(body(ctx), heading(ctx, forward, up));
        return true;
    }

    /** Стрибок угору й уперед навіть у воді та повітрі. */
    private static boolean jump(AbilityContext ctx, double forward, double up) {
        if (ctx.host().isPassenger()) {
            return false;
        }
        ctx.host().fallDistance = 0.0F;
        setMotion(body(ctx), flatLook(ctx).scale(forward).add(0.0D, up, 0.0D));
        return true;
    }

    private static boolean lunge(AbilityContext ctx, double forward, double up, float damage, double knockback,
                                 Style style) {
        return lunge(ctx, forward, up, damage, knockback, style, victim -> {
        });
    }

    /** Стрибок, що вдаряє кожного, кого тіло зачепить у польоті, по одному разу. */
    private static boolean lunge(AbilityContext ctx, double forward, double up, float damage, double knockback,
                                 Style style, java.util.function.Consumer<LivingEntity> onHit) {
        if (!leap(ctx, forward, up)) {
            return false;
        }
        playStyleSound(ctx, style);
        Set<UUID> struck = new HashSet<>();
        AbilityTasks.whilePossessed(ctx, 14, 1, elapsed -> {
            touch(ctx, struck, damage, knockback, 0.2D, style, onHit);
            return true;
        });
        return true;
    }

    /** Розгін за поглядом гравця; wallHit викликається, якщо тіло врізалося в стіну. */
    private static boolean charge(AbilityContext ctx, double speed, int ticks, float damage, double knockback,
                                  double lift, Style style, @Nullable Runnable wallHit, @Nullable Runnable onEnd) {
        if (ctx.host().isPassenger()) {
            if (onEnd != null) {
                onEnd.run();
            }
            return false;
        }
        playStyleSound(ctx, style);
        Set<UUID> struck = new HashSet<>();
        AbilityTasks.whilePossessed(ctx, ticks, 1, elapsed -> {
            LivingEntity body = body(ctx);
            if (elapsed > 4 && body.horizontalCollision) {
                if (wallHit != null) {
                    wallHit.run();
                }
                return false;
            }
            Vec3 motion = movesFreely(ctx.host()) ? ctx.player().getLookAngle().scale(speed)
                    : flatLook(ctx).scale(speed).add(0.0D, Math.min(0.0D, body.getDeltaMovement().y), 0.0D);
            setMotion(body, motion);
            touch(ctx, struck, damage, knockback, lift, style, victim -> {
            });
            return true;
        }, onEnd);
        return true;
    }

    private static void touch(AbilityContext ctx, Set<UUID> struck, float damage, double knockback, double lift,
                              Style style, java.util.function.Consumer<LivingEntity> onHit) {
        for (LivingEntity victim : AbilityEffects.victims(ctx, ctx.host().getBoundingBox().inflate(0.6D))) {
            if (struck.add(victim.getUUID()) && AbilityEffects.hit(ctx, victim, damage, style)) {
                if (knockback > 0.0D) {
                    push(victim, away(ctx, victim).scale(knockback).add(0.0D, lift, 0.0D));
                }
                onHit.accept(victim);
            }
        }
    }

    private static boolean leapSlam(AbilityContext ctx, double forward, double up, double radius, float damage,
                                    double knockback, double lift, @Nullable String landing) {
        if (!jump(ctx, forward, up)) {
            return false;
        }
        AbilityTasks.whilePossessed(ctx, 60, 1, elapsed -> {
            if (elapsed < 6 || !body(ctx).onGround()) {
                return true;
            }
            if (landing != null) {
                animate(ctx, landing);
            }
            ctx.host().fallDistance = 0.0F;
            AbilityEffects.slam(ctx, Style.of(AbilityElement.GENERIC), ctx.host().position(), radius, damage,
                    knockback, lift);
            return false;
        });
        return true;
    }

    /** Удар перед собою: кут повний, дальність від краю тіла. */
    private static void swipe(AbilityContext ctx, double range, double angle, float damage, double knockback,
                              double lift, Style style) {
        LivingEntity host = ctx.host();
        Vec3 look = flatLook(ctx);
        double minDot = Math.cos(Math.toRadians(angle * 0.5D));
        for (LivingEntity victim : AbilityEffects.victims(ctx, host.getBoundingBox().inflate(range))) {
            Vec3 offset = victim.position().subtract(host.position()).multiply(1.0D, 0.0D, 1.0D);
            double touching = (host.getBbWidth() + victim.getBbWidth()) * 0.5D;
            if (offset.length() > touching + range
                    || offset.length() > touching * 0.5D && offset.normalize().dot(look) < minDot) {
                continue;
            }
            if (AbilityEffects.hit(ctx, victim, damage, style) && knockback > 0.0D) {
                push(victim, away(ctx, victim).scale(knockback).add(0.0D, lift, 0.0D));
            }
        }
        if (host.level() instanceof ServerLevel level) {
            AbilityEffects.particles(level, ParticleTypes.SWEEP_ATTACK,
                    host.getEyePosition().add(look.scale(host.getBbWidth() * 0.5D + 1.0D)), 1, Vec3.ZERO, 0.0D);
        }
        AbilityEffects.playSound(host, SoundEvents.PLAYER_ATTACK_SWEEP);
    }

    /** Тримає ціль натискання перед пащею й мне її; без цілі нічого не робить. onEnd викликається завжди. */
    private static boolean grab(AbilityContext ctx, int ticks, int interval, float damage, Style style,
                                @Nullable Runnable onEnd) {
        if (!AbilityEffects.targetValid(ctx)) {
            if (onEnd != null) {
                onEnd.run();
            }
            return false;
        }
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        double reach = ctx.reach() + host.getBbWidth() + target.getBbWidth() + 2.0D;
        AbilityTasks.whilePossessed(ctx, ticks, 1, elapsed -> {
            if (!AbilityEffects.targetValid(ctx) || host.distanceTo(target) > reach) {
                return false;
            }
            Vec3 look = ctx.player().getLookAngle();
            Vec3 point = AbilityEffects.mouth(host, look).add(look.scale(target.getBbWidth() * 0.5D + 0.2D))
                    .subtract(0.0D, target.getBbHeight() * 0.5D, 0.0D);
            Vec3 motion = point.subtract(target.position()).scale(0.4D);
            motion = motion.length() > 0.8D ? motion.normalize().scale(0.8D) : motion;
            double free = 1.0D - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            if (free > 0.0D) {
                setMotion(bodyOf(target), motion.scale(free));
                target.fallDistance = 0.0F;
            }
            if (elapsed % interval == 0) {
                AbilityEffects.hit(ctx, target, damage, style);
                playStyleSound(ctx, style);
            }
            return true;
        }, onEnd);
        return true;
    }

    /** Моби гублять ціль і тікають; усі поряд слабшають. Не провокує. */
    private static boolean scare(AbilityContext ctx, double radius, String soundId) {
        cue(ctx, soundId);
        for (LivingEntity victim : AbilityEffects.inRadius(ctx, ctx.host().position(), radius)) {
            victim.addEffect(vanilla(MobEffects.WEAKNESS, 100, 0), ctx.host());
            if (victim instanceof Mob mob && !mob.getType().is(ModTags.POSSESSABLE_BOSSES)
                    && PossessionManager.getPossessorId(mob) == null) {
                mob.setTarget(null);
                Vec3 away = mob instanceof PathfinderMob walker
                        ? DefaultRandomPos.getPosAway(walker, 16, 7, ctx.host().position()) : null;
                if (away != null) {
                    mob.getNavigation().moveTo(away.x, away.y, away.z, 1.4D);
                }
            }
        }
        return true;
    }

    /** Підсвічує істот навколо, зокрема за стінами. */
    private static boolean reveal(AbilityContext ctx, double radius, int duration, String soundId) {
        cue(ctx, soundId);
        for (LivingEntity victim : ctx.host().level().getEntitiesOfClass(LivingEntity.class,
                ctx.host().getBoundingBox().inflate(radius), ctx::canAffect)) {
            victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, true, false));
        }
        return true;
    }

    private static boolean pollinate(AbilityContext ctx, int limit) {
        if (!(ctx.host().level() instanceof ServerLevel level) || !AbilityEffects.canGrief(ctx.host())) {
            return false;
        }
        int grown = 0;
        BlockPos center = ctx.host().blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 1, 3))) {
            BlockState state = level.getBlockState(pos);
            if (grown < limit && (state.is(BlockTags.CROPS) || state.is(BlockTags.SAPLINGS))
                    && grow(level, pos.immutable())) {
                grown++;
            }
        }
        return grown > 0;
    }

    private static boolean grow(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BonemealableBlock plant) || !plant.isValidBonemealTarget(level, pos, state)) {
            return false;
        }
        if (plant.isBonemealSuccess(level, level.random, pos, state)) {
            plant.performBonemeal(level, level.random, pos, state);
        }
        level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, pos, 15);
        return true;
    }

    // ---------------------------------------------------------------- снаряди мода

    private static boolean volley(AbilityContext ctx, String id, int count, int gap, float speed, float inaccuracy,
                                  SoundEvent sound) {
        AbilityTasks.whilePossessed(ctx, (count - 1) * gap + 1, gap,
                elapsed -> shoot(ctx, id, speed, inaccuracy, sound));
        return true;
    }

    private static boolean shoot(AbilityContext ctx, String id, float speed, float inaccuracy,
                                 @Nullable SoundEvent sound) {
        Entity entity = create(ctx, id);
        if (entity == null) {
            return false;
        }
        if (entity instanceof Projectile projectile) {
            projectile.setOwner(ctx.host());
        } else {
            CompatReflection.call(entity, "setShooter", ctx.host());
        }
        if (!launch(ctx, entity, speed, inaccuracy)) {
            return false;
        }
        if (sound != null) {
            AbilityEffects.playSound(ctx.host(), sound);
        }
        return true;
    }

    @Nullable
    private static Entity create(AbilityContext ctx, String id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id(id)).map(type -> (Entity) type.create(ctx.host().level()))
                .orElse(null);
    }

    /** Більшість снарядів Alex's Mobs не є Projectile, але мають такий самий метод shoot. */
    private static boolean launch(AbilityContext ctx, Entity entity, float speed, float inaccuracy) {
        Vec3 look = ctx.player().getLookAngle();
        Vec3 start = AbilityEffects.mouth(ctx.host(), look);
        entity.setPos(start.x, start.y - entity.getBbHeight() * 0.5D, start.z);
        if (entity instanceof Projectile projectile) {
            projectile.shoot(look.x, look.y, look.z, speed, inaccuracy);
        } else if (!CompatReflection.call(entity, "shoot", look.x, look.y, look.z, speed, inaccuracy)) {
            return false;
        }
        return ctx.host().level().addFreshEntity(entity);
    }

    // ---------------------------------------------------------------- рух

    /** Одержимим тілом рухає гравець, тож швидкість треба задати йому, а не тілу. */
    private static LivingEntity body(AbilityContext ctx) {
        return PossessionManager.usesBeta16PlayerBody(ctx.host()) ? ctx.player() : ctx.host();
    }

    private static LivingEntity bodyOf(LivingEntity entity) {
        UUID possessor = PossessionManager.getPossessorId(entity);
        return possessor != null && PossessionManager.usesBeta16PlayerBody(entity)
                && entity.level().getPlayerByUUID(possessor) instanceof ServerPlayer player
                && entity.getUUID().equals(SoulManager.getPossessedEntityId(player)) ? player : entity;
    }

    private static void setMotion(LivingEntity body, Vec3 motion) {
        body.setDeltaMovement(motion);
        body.hasImpulse = true;
        if (body instanceof ServerPlayer player && player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    private static void push(LivingEntity victim, Vec3 impulse) {
        double free = 1.0D - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (free > 0.0D) {
            LivingEntity body = bodyOf(victim);
            setMotion(body, body.getDeltaMovement().add(impulse.scale(free)));
        }
    }

    private static Vec3 away(AbilityContext ctx, LivingEntity victim) {
        Vec3 offset = victim.position().subtract(ctx.host().position()).multiply(1.0D, 0.0D, 1.0D);
        return offset.lengthSqr() < 1.0E-4D ? flatLook(ctx) : offset.normalize();
    }

    private static Vec3 flatLook(AbilityContext ctx) {
        return Vec3.directionFromRotation(0.0F, ctx.player().getYRot());
    }

    /** Плавці у воді чи лаві та літуни рухаються точно за поглядом, решта стрибає. */
    private static Vec3 heading(AbilityContext ctx, double forward, double up) {
        return movesFreely(ctx.host()) ? ctx.player().getLookAngle().scale(forward).add(0.0D, up * 0.2D, 0.0D)
                : flatLook(ctx).scale(forward).add(0.0D, up, 0.0D);
    }

    private static boolean movesFreely(LivingEntity host) {
        return host.isInWater() || host.isInLava() || EntityMobilityManager.get(host).canFly();
    }

    // ---------------------------------------------------------------- доступ до мода

    private static boolean nativeAttack(AbilityContext ctx, String animation) {
        if (ctx.target() == null) {
            return false;
        }
        // Шкоду в потрібний кадр анімації завдає tick() самого моба тому, хто в getTarget().
        hold(ctx, 20);
        return animate(ctx, animation);
    }

    private static void hold(AbilityContext ctx, int ticks) {
        if (ctx.target() != null) {
            PossessionManager.holdTarget(ctx.host(), ctx.target(), ticks);
        }
    }

    /** Завжди true: без анімації в іншому порті здібність має спрацювати. */
    private static boolean animate(AbilityContext ctx, String field) {
        Object animation = CompatReflection.field(ctx.host(), field);
        if (animation != null && CompatReflection.call(ctx.host(), "setAnimation", animation)) {
            CompatReflection.call(ctx.host(), "setAnimationTick", 0);
        }
        return true;
    }

    private static boolean perform(AbilityContext ctx, String method, Object... args) {
        CompatReflection.call(ctx.host(), method, args);
        return true;
    }

    /** Вмикає прапорець вигляду моба на певний час. */
    private static boolean flagged(AbilityContext ctx, String setter, int ticks) {
        CompatReflection.call(ctx.host(), setter, true);
        AbilityTasks.whilePossessed(ctx, ticks, 1, elapsed -> true,
                () -> CompatReflection.call(ctx.host(), setter, false));
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void setData(LivingEntity host, String field, int value) {
        if (CompatReflection.field(host, field) instanceof EntityDataAccessor<?> accessor) {
            host.getEntityData().set((EntityDataAccessor<Integer>) accessor, value);
        }
    }

    private static boolean cue(AbilityContext ctx, String soundId) {
        SoundEvent sound = sound(soundId);
        if (sound != null) {
            AbilityEffects.playSound(ctx.host(), sound);
        }
        return true;
    }

    private static void playStyleSound(AbilityContext ctx, Style style) {
        if (style.sound() != null) {
            AbilityEffects.playSound(ctx.host(), style.sound());
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    @Nullable
    private static SoundEvent sound(@Nullable String path) {
        return path == null ? null : BuiltInRegistries.SOUND_EVENT.getOptional(id(path)).orElse(null);
    }

    @Nullable
    private static ParticleOptions particle(@Nullable String path) {
        return path != null && BuiltInRegistries.PARTICLE_TYPE.getOptional(id(path)).orElse(null)
                instanceof ParticleOptions simple ? simple : null;
    }

    private static Style style(AbilityElement element, @Nullable String particle, @Nullable String sound) {
        return new Style(element, particle(particle), sound(sound), null);
    }

    private static Style plain(String sound) {
        return style(AbilityElement.GENERIC, null, sound);
    }

    private static Style silent() {
        return Style.of(AbilityElement.GENERIC);
    }

    private static Style withModEffect(Style style, String effect, int duration, int amplifier) {
        return BuiltInRegistries.MOB_EFFECT.getHolder(id(effect))
                .map(holder -> style.withEffect(new MobEffectInstance(holder, duration, amplifier))).orElse(style);
    }

    private static MobEffectInstance vanilla(Holder<MobEffect> effect, int duration, int amplifier) {
        return new MobEffectInstance(effect, duration, amplifier);
    }

    // ---------------------------------------------------------------- виправлення одержимих тіл

    /** Працює з обох боків: гастер підхоплює гравця і на клієнті, який рухає одержиме тіло. */
    private static void onEntityTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        EntityType<?> type = mob.getType();
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (!key.getNamespace().equals(MOD)) {
            return;
        }
        boolean sleeper = SLEEPERS.contains(key.getPath());
        boolean sitter = SITTERS.contains(key.getPath());
        if (sleeper || sitter) {
            // Моба без цілі мод присипляє й саджає сам, а тілом під гравцем керує лише гравець.
            if (!mob.level().isClientSide() && isPossessed(mob)) {
                if (sleeper) {
                    CompatReflection.call(mob, "setSleeping", false);
                }
                if (sitter) {
                    CompatReflection.call(mob, "setSitting", false);
                }
            }
        } else if (key.getPath().equals("guster") && isPossessed(mob)) {
            // Від'ємний час у моді означає паузу між підйомами: інакше він крутить власного гравця.
            CompatReflection.setField(mob, "liftingTime", -20);
            if (!mob.level().isClientSide() && Boolean.TRUE.equals(CompatReflection.get(mob, "hasLiftedEntity"))) {
                CompatReflection.call(mob, "setLiftedEntity", 0);
            }
        } else if (key.getPath().equals("void_worm") && !mob.level().isClientSide() && isPossessed(mob)) {
            // Без наказу гравця хробак не відкриває порталів: вони переносили б тіло разом із ним.
            CompatReflection.setField(mob, "makePortalCooldown", 100);
            CompatReflection.setField(mob, "makeIdlePortalCooldown", 100);
        } else if (key.getPath().equals("murmur_head") && !mob.level().isClientSide() && isPossessed(mob)) {
            CompatReflection.call(mob, "setPulledIn", false);
            // Голова без тіла зникає після 20-го тіка життя.
            if (mob.tickCount > 20) {
                mob.tickCount = mob.tickCount % 20 + 1;
            }
        }
    }

    private static boolean isPossessed(Mob mob) {
        for (Player player : mob.level().players()) {
            if (mob.getUUID().equals(SoulManager.getPossessedEntityId(player))) {
                return true;
            }
        }
        return false;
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
