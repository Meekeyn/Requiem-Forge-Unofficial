package ua.meekeyn.requiemunofficial.common.compat.iceandfire;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.event.PossessionStartedEvent;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityElement;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Власні здібності мобів Ice and Fire (iceandfire). Викликається, лише якщо мод встановлено.
 *
 * <p>Шкоду завжди завдають наші AbilityEffects (PvP-правила, команди), а з мода беремо анімації, частинки, звуки,
 * снаряди та ефекти. Назви членів звірено з Community Edition 2.1; в інших портах бракуватиме лише вигляду.
 */
public final class IceAndFireAbilities {

    private static final String MOD = "iceandfire";
    /** Скільки триває один подих: стільки часу гравець «тримає кнопку вогню», як вершник у моді. */
    private static final int MOUNTED_BREATH_TICKS = 100;
    /** Скільки дракон розкриває пащу перед струменем. */
    private static final int BREATH_WINDUP = 10;
    /** Горгона перетворює на камінь лише слабших; міцніші жертви отримують шкоду. */
    private static final float PETRIFY_MAX_HEALTH = 40.0F;

    private IceAndFireAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registrar
                .ability("fire_dragon", MOUNTED_BREATH_TICKS, 40.0D,
                        ctx -> mountedBreath(ctx, AbilityElement.FIRE, "firedragon_breath"))
                .ability("ice_dragon", MOUNTED_BREATH_TICKS, 40.0D,
                        ctx -> mountedBreath(ctx, AbilityElement.FROST, "icedragon_breath"))
                .ability("lightning_dragon", MOUNTED_BREATH_TICKS, 40.0D,
                        ctx -> mountedBreath(ctx, AbilityElement.LIGHTNING, "lightningdragon_breath"))
                .ability("cyclops", 160, 8.0D, IceAndFireAbilities::cyclopsGrab)
                .ability("hydra", 120, 24.0D, IceAndFireAbilities::hydraBreath)
                .ability("gorgon", 200, 16.0D, IceAndFireAbilities::gorgonStare)
                .ability("siren", 200, 16.0D, IceAndFireAbilities::sirenSong)
                .ability("cockatrice", 120, 16.0D, IceAndFireAbilities::cockatriceStare)
                .ability("sea_serpent", 140, 24.0D, IceAndFireAbilities::seaSerpentBreath)
                .ability("deathworm", 100, 16.0D, IceAndFireAbilities::deathWormLunge)
                .ability("troll", 80, 8.0D, IceAndFireAbilities::trollSmash)
                .ability("amphithere", 80, 12.0D, IceAndFireAbilities::amphithereWingBlast)
                .ability("hippogryph", 60, 6.0D, IceAndFireAbilities::hippogryphTalons)
                .ability("hippocampus", 60, 6.0D, IceAndFireAbilities::hippocampusDash)
                .ability("stymphalian_bird", 60, 32.0D, IceAndFireAbilities::stymphalianFeathers)
                .ability("pixie", 120, 10.0D, IceAndFireAbilities::pixieCurse)
                .ability("ghost", 80, 16.0D, IceAndFireAbilities::ghostCharge)
                .ability("dread_lich", 160, 24.0D, IceAndFireAbilities::lichSummon);

        // Випадкова атака дракона (doHurtTarget) може виявитися «подихом» і нічого не зробити, а циклоп і
        // стимфалійський птах б'ють ближче, ніж дістає приціл. Горгону утримана ціль змусила б одразу скам'яніти її.
        List<Swing> dragon = List.of(new Swing("ANIMATION_BITE", 16, 0.4D), new Swing("ANIMATION_TAILWHACK", 21, 1.8D),
                new Swing("ANIMATION_WINGBLAST", 15, 1.8D));
        for (String id : List.of("fire_dragon", "ice_dragon", "lightning_dragon")) {
            registrar.attack(id, 40, 4.5D, ctx -> swing(ctx, dragon, 4.0D));
        }
        registrar
                .attack("cyclops", 30, 8.0D, ctx -> swing(ctx, List.of(new Swing("ANIMATION_KICK", 12, 2.0D),
                        new Swing("ANIMATION_STOMP", 14, 0.4D)), 3.5D))
                .attack("stymphalian_bird", 20, 4.0D,
                        ctx -> swing(ctx, List.of(new Swing("ANIMATION_PECK", 7, 0.3D)), 3.0D))
                .attack("gorgon", 20, 4.0D, ctx -> swing(ctx, List.of(new Swing("ANIMATION_HIT", 4, 0.3D)), 3.0D));

        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                syncDragonFlight(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, IceAndFireAbilities::spareOwnRider);

        // Заснути під гравцем дракону не дає IceAndFireDragonMixin; тут будимо того, хто вже спав.
        NeoForge.EVENT_BUS.addListener(PossessionStartedEvent.class, event -> {
            if (isDragon(event.getHost())) {
                wake(event.getHost());
            }
        });
    }

    // ---------------------------------------------------------------- дракони

    /**
     * Подих за правилами самого мода: щотіку викликаємо той самий riderShootFire, що й клавіша вогню вершника.
     * Мод сам вирішує, чи плюнути зарядом чи пустити струмінь, скільки розкривати пащу, яка дальність і шкода
     * за стадією та чи руйнувати блоки. Маля (стадія 1), як і в моді, не дихає.
     */
    private static boolean mountedBreath(AbilityContext ctx, AbilityElement element, String soundId) {
        LivingEntity host = ctx.host();
        if (isDeadBody(host) || Boolean.TRUE.equals(CompatReflection.get(host, "isBaby"))) {
            return false;
        }
        wake(host);
        if (!CompatReflection.call(host, "riderShootFire", ctx.player())) {
            // Інший порт без такого методу: наш власний струмінь.
            return dragonBreath(ctx, element, soundId);
        }
        AbilityTasks.whilePossessed(ctx, MOUNTED_BREATH_TICKS, 1, elapsed -> {
            if (isDeadBody(host)) {
                return false;
            }
            wake(host);
            CompatReflection.call(host, "riderShootFire", ctx.player());
            CompatReflection.setField(host, "fireStopTicks", 10);
            // Ледяний подих мода чіпляє ефект замороження і на того, хто сидить у самому драконі.
            MobEffectInstance chill = element == AbilityElement.FROST ? effect("frozen", 1, 0) : null;
            if (chill != null) {
                ctx.player().removeEffect(chill.getEffect());
            }
            return true;
        }, () -> CompatReflection.call(host, "setBreathingFire", false));
        return true;
    }

    /**
     * Зависання й політ мод перемикає лише під вершником, тому робимо це за нього: на землі — ні того, ні
     * іншого, у повітрі з рухом — політ, на місці — зависання.
     */
    private static void syncDragonFlight(ServerPlayer player) {
        LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(player);
        if (host == null || !isDragon(host) || !MOD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getNamespace())) {
            return;
        }
        boolean airborne = PlayerBodyMovement.isFlying(player) && !player.onGround();
        boolean moving = player.getKnownMovement().horizontalDistanceSqr() > 0.01D;
        CompatReflection.call(host, "setFlying", airborne && moving);
        CompatReflection.call(host, "setHovering", airborne && !moving);
    }

    /** Мод не вважає вершником гравця всередині тіла, тож без цього власний подих палив би його самого. */
    private static void spareOwnRider(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LivingEntity host = PossessionManager.getBeta16PlayerBodyHost(player);
            if (host != null && isDragon(host)
                    && (event.getSource().getEntity() == host || event.getSource().getDirectEntity() == host)) {
                player.clearFire();
                event.setCanceled(true);
            }
        }
    }

    private static boolean dragonBreath(AbilityContext ctx, AbilityElement element, String soundId) {
        LivingEntity host = ctx.host();
        if (isDeadBody(host)) {
            return false;
        }
        int stage = Mth.clamp(CompatReflection.get(host, "getDragonStage") instanceof Integer value ? value : 3, 1, 5);
        double range = Math.min(40.0D, 8.0D + stage * 8.0D);
        MobEffectInstance frozen = element == AbilityElement.FROST ? effect("frozen", 40 + stage * 20, 0) : null;
        AbilityEffects.Style style = AbilityEffects.Style.of(element);
        AbilityEffects.Style hitStyle = frozen == null ? style : style.withEffect(frozen);
        SoundEvent sound = sound(soundId, element.sound());

        AbilityTasks.whilePossessed(ctx, BREATH_WINDUP + 60, 1, elapsed -> {
            if (isDeadBody(host)) {
                return false;
            }
            wake(host);
            // Мод сам гасить прапорець молодим драконам, тому тримаємо його щотіку.
            CompatReflection.call(host, "setBreathingFire", true);
            int firing = elapsed - BREATH_WINDUP;
            if (firing >= 0) {
                if (firing % 10 == 0) {
                    playSound(host, sound, 3.0F);
                }
                double reached = range * Math.min(1.0D, (firing + 4) / 12.0D);
                dragonBreathTick(ctx, style, hitStyle, stage, reached, firing);
            }
            return true;
        }, () -> {
            CompatReflection.call(host, "setBreathingFire", false);
            if (element == AbilityElement.LIGHTNING) {
                CompatReflection.call(host, "setHasLightningTarget", false);
            }
        });
        return true;
    }

    private static void dragonBreathTick(AbilityContext ctx, AbilityEffects.Style style, AbilityEffects.Style hitStyle,
                                         int stage, double range, int firing) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        // Влучаємо туди, куди дивиться гравець, хоча струмінь виходить з голови моделі.
        Vec3 eye = host.getEyePosition();
        Vec3 look = ctx.player().getLookAngle();
        Vec3 aim = clip(host, eye, eye.add(look.scale(range))).getLocation();
        Vec3 head = CompatReflection.get(host, "getHeadPosition") instanceof Vec3 value ? value
                : AbilityEffects.mouth(host, look);
        if (clip(host, eye, head).getType() != HitResult.Type.MISS) {
            head = eye;
        }
        Vec3 direction = aim.subtract(head);
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = look;
        }
        BlockHitResult wall = clip(host, head, aim.add(direction.normalize().scale(0.5D)));
        Vec3 end = wall.getType() == HitResult.Type.MISS ? aim : wall.getLocation();

        breathVisuals(ctx, level, style, head, end);

        if (firing % 10 == 0) {
            double radius = 0.8D + stage * 0.4D;
            for (LivingEntity victim : AbilityEffects.victims(ctx, new AABB(head, end).inflate(radius))) {
                AABB box = victim.getBoundingBox().inflate(radius);
                if (box.contains(head) || box.contains(end) || box.clip(head, end).isPresent()) {
                    AbilityEffects.hit(ctx, victim, stage * 2.0F, hitStyle);
                }
            }
        }
        if (firing % 5 == 0 && wall.getType() == HitResult.Type.BLOCK) {
            scorch(host, level, style.element(), wall);
        }
    }

    private static void breathVisuals(AbilityContext ctx, ServerLevel level, AbilityEffects.Style style, Vec3 head,
                                      Vec3 end) {
        LivingEntity host = ctx.host();
        Vec3 path = end.subtract(head);
        if (style.element() == AbilityElement.LIGHTNING) {
            // Блискавку від голови до цієї точки малює рендерер самого дракона.
            boolean drawn = CompatReflection.call(host, "setHasLightningTarget", true)
                    && CompatReflection.call(host, "setLightningTargetVec", (float) end.x, (float) end.y, (float) end.z);
            if (drawn) {
                AbilityEffects.particles(level, ParticleTypes.ELECTRIC_SPARK, end, 6, new Vec3(0.6D, 0.6D, 0.6D), 0.2D);
                return;
            }
        } else if (CompatReflection.get(host, "createBreathParticle") instanceof ParticleOptions particle) {
            // Як у моді: швидкість частинки — частка шляху до цілі, тож разом вони заповнюють увесь струмінь.
            int count = Mth.clamp((int) (path.length() * 0.5D), 5, 18);
            for (int i = 0; i < count; i++) {
                AbilityEffects.particles(level, particle, head, 0,
                        path.scale(host.getRandom().nextDouble() * 0.5D), 1.0D);
            }
            return;
        }
        for (double at = 0.0D; at <= 1.0D; at += 0.05D) {
            AbilityEffects.particles(level, style.element().particle(), head.add(path.scale(at)), 1,
                    new Vec3(0.2D, 0.2D, 0.2D), 0.02D);
        }
    }

    /** Обвуглює, заморожує чи розтріскує блоки правилами самого мода (і його налаштуванням griefing). */
    private static void scorch(LivingEntity host, ServerLevel level, AbilityElement element, BlockHitResult wall) {
        if (!AbilityEffects.canGrief(host)) {
            return;
        }
        String utilities = modPackage(host) + ".util.dragon.";
        if (Boolean.FALSE.equals(CompatReflection.getStatic(utilities + "DragonUtils", "canGrief", host))) {
            return;
        }
        BlockPos center = wall.getBlockPos();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (host.getRandom().nextInt(3) == 0 && !CompatReflection.callStatic(
                    utilities + "IafDragonDestructionManager", "attackBlock", level, host, pos.immutable())) {
                BlockPos front = center.relative(wall.getDirection());
                if (element == AbilityElement.FIRE && level.getBlockState(front).isAir()) {
                    AbilityEffects.placeBlock(host, front, BaseFireBlock.getState(level, front));
                }
                return;
            }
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

    /** Хапає і надкушує здобич, як у моді; кого не підняти — б'є ногою об землю. */
    private static boolean cyclopsGrab(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target != null && isNear(ctx, 3.0D) && canCyclopsLift(target)) {
            target.stopRiding();
            if (target.startRiding(host, true)) {
                PossessionManager.markProvokedByPossessedHost(host, target);
                animate(host, "ANIMATION_EATPLAYER");
                // Шкоду і відпускання на 32-му тіку робить positionRider самого циклопа; далі — страховка.
                AbilityTasks.whilePossessed(ctx, 45, 1, elapsed -> target.isAlive() && target.getVehicle() == host,
                        () -> {
                            if (target.getVehicle() == host) {
                                target.stopRiding();
                            }
                        });
                return true;
            }
        }
        animate(host, "ANIMATION_STOMP");
        AbilityTasks.later(ctx, 14, () -> AbilityEffects.slam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC),
                ahead(ctx, 1.5D), 5.0D, attackDamage(host, 15.0F), 1.2D, 0.6D));
        return true;
    }

    private static boolean canCyclopsLift(LivingEntity target) {
        return target instanceof Mob && PossessionManager.getPossessorId(target) == null
                && target.getBbWidth() < 1.95F && !target.getType().is(Tags.EntityTypes.BOSSES)
                && !target.getType().is(TagKey.create(Registries.ENTITY_TYPE, id("cyclops_unliftables")))
                && !isDragon(target);
    }

    /** До трьох голів водночас плюють отрутою туди, куди дивиться гравець. */
    private static boolean hydraBreath(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        int heads = CompatReflection.get(host, "getHeadCount") instanceof Integer value ? value : 0;
        if (heads <= 0 || type("hydra_breath") == null) {
            AbilityEffects.breath(ctx, AbilityEffects.Style.of(AbilityElement.POISON), 12.0D, 40.0D, 2.0F, 60, 10, false);
            return true;
        }
        List<Integer> breathing = new ArrayList<>();
        int first = host.getRandom().nextInt(heads);
        for (int i = 0; i < Math.min(3, heads); i++) {
            breathing.add((first + i) % heads);
        }
        // Клієнтська подія відкриває пащі; серверний прапорець мод скинув би без цілі.
        breathing.forEach(head -> host.level().broadcastEntityEvent(host, (byte) (50 + head)));
        SoundEvent sound = sound("hydra_spit", SoundEvents.LLAMA_SPIT);
        AbilityTasks.whilePossessed(ctx, 60, 1, elapsed -> {
            for (int i = 0; i < breathing.size(); i++) {
                if (elapsed % 7 == i * 2) {
                    hydraSpit(ctx, breathing.get(i));
                }
            }
            if (elapsed % 14 == 0) {
                playSound(host, sound, 1.0F);
            }
            return true;
        }, () -> breathing.forEach(head -> host.level().broadcastEntityEvent(host, (byte) (70 + head))));
        return true;
    }

    private static void hydraSpit(AbilityContext ctx, int head) {
        LivingEntity host = ctx.host();
        Vec3 look = ctx.player().getLookAngle();
        Vec3 from = AbilityEffects.mouth(host, look);
        if (CompatReflection.field(host, "headBoxes") instanceof Object[] boxes && head < boxes.length
                && boxes[head] instanceof Entity box) {
            from = box.position().add(look.x, 1.3D, look.z);
        }
        Vec3 eye = host.getEyePosition();
        Vec3 aim = clip(host, eye, eye.add(look.scale(24.0D))).getLocation();
        shoot(ctx, "hydra_breath", from, aim.subtract(from), 0.6F, 4.0F);
    }

    /** Погляд: слабка жертва стає статуєю мода, міцна або гравець отримує шкоду і ціпеніє. */
    private static boolean gorgonStare(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        animate(host, "ANIMATION_SCARE");
        playSound(host, sound("gorgon_attack", SoundEvents.ELDER_GUARDIAN_CURSE), 1.0F);
        AbilityTasks.whilePossessed(ctx, 13, 1, elapsed -> {
            if (!AbilityEffects.targetValid(ctx)) {
                return false;
            }
            boolean met = meetGaze(host, target);
            if (elapsed == 12 && met && host.hasLineOfSight(target)
                    && !Boolean.TRUE.equals(CompatReflection.get(host, "isBlindfolded", target))) {
                petrify(ctx, target);
            }
            return true;
        });
        return true;
    }

    private static void petrify(AbilityContext ctx, LivingEntity target) {
        LivingEntity host = ctx.host();
        ResourceLocation targetId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        boolean stoneable = target instanceof Mob && PossessionManager.getPossessorId(target) == null
                && target.getHealth() <= PETRIFY_MAX_HEALTH && !target.getType().is(Tags.EntityTypes.BOSSES)
                // Циклоп, хробак, привид, статуї та яйця самі вирішують, чи кам'яніти; їх не чіпаємо.
                && !targetId.getNamespace().equals(MOD);
        if (stoneable && CompatReflection.getStatic(modPackage(host) + ".StoneStatueEntity", "buildStatueEntity", target)
                instanceof LivingEntity statue) {
            statue.absMoveTo(target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot());
            statue.yHeadRot = target.getYRot();
            statue.yBodyRot = target.getYRot();
            statue.yBodyRotO = target.getYRot();
            if (host.level().addFreshEntity(statue)) {
                playSound(target, sound("turn_stone", SoundEvents.STONE_PLACE), 1.0F);
                target.remove(Entity.RemovalReason.KILLED);
                return;
            }
        }
        playSound(target, sound("gorgon_petrify", SoundEvents.STONE_PLACE), 1.0F);
        AbilityEffects.hit(ctx, target, 14.0F, AbilityEffects.Style.of(AbilityElement.GENERIC)
                .withEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 4)));
    }

    /** Пісня зачаровує всіх довкола і тягне до сирени. */
    private static boolean sirenSong(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        MobEffectInstance charm = effect("siren_charm", 30, 0);
        ParticleOptions music = particle("siren_music", ParticleTypes.NOTE);
        playSound(host, sound("siren_song", SoundEvents.NOTE_BLOCK_HARP.value()), 2.0F);
        CompatReflection.setField(host, "singCooldown", 0);
        AbilityTasks.whilePossessed(ctx, 100, 1, elapsed -> {
            if (host instanceof Mob siren) {
                // Агресивна сирена не сідає в позу співу.
                siren.setAggressive(false);
            }
            CompatReflection.call(host, "setSinging", true);
            if (elapsed % 5 == 0 && host.level() instanceof ServerLevel level) {
                AbilityEffects.particles(level, music, host.getEyePosition(), 2, new Vec3(0.6D, 0.4D, 0.6D), 0.0D);
            }
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 16.0D)) {
                if (!victim.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                        && Boolean.TRUE.equals(CompatReflection.get(host, "isWearingEarplugs", victim))) {
                    continue;
                }
                if (elapsed % 20 == 0) {
                    victim.addEffect(charm != null ? new MobEffectInstance(charm)
                            : new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1), host);
                    PossessionManager.markProvokedByPossessedHost(host, victim);
                }
                pullTowards(host, victim, 3.0D);
            }
            return true;
        });
        return true;
    }

    /** Той самий крок, що й у SirenEntity.tickCharm: плавно веде жертву до сирени. */
    private static void pullTowards(LivingEntity host, LivingEntity victim, double stopAt) {
        if (victim.distanceTo(host) < stopAt || victim.getType().is(Tags.EntityTypes.BOSSES)) {
            return;
        }
        LivingEntity body = victim;
        UUID possessor = PossessionManager.getPossessorId(victim);
        if (possessor != null && victim.level() instanceof ServerLevel level) {
            // Одержимим тілом рухає його гравець.
            ServerPlayer driver = PossessionManager.getActivePossessor(level, possessor);
            body = driver == null ? victim : driver;
        }
        Vec3 offset = host.position().subtract(victim.position());
        Vec3 velocity = body.getDeltaMovement();
        body.setDeltaMovement(velocity.add((Math.signum(offset.x) * 0.5D - velocity.x) * 0.1D,
                (Math.signum(offset.y + 1.0D) * 0.5D - velocity.y) * 0.1D,
                (Math.signum(offset.z) * 0.5D - velocity.z) * 0.1D));
        body.hurtMarked = true;
    }

    /** Утриманий погляд: промінь і поза мода, в'янення, сповільнення та нудота, доки жертва дивиться у відповідь. */
    private static boolean cockatriceStare(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        AbilityTasks.whilePossessed(ctx, 60, 1, elapsed -> {
            if (!AbilityEffects.targetValid(ctx) || host.distanceTo(target) > 20.0F || !host.hasLineOfSight(target)) {
                return false;
            }
            CompatReflection.call(host, "setTargetedEntity", target.getId());
            CompatReflection.call(host, "setStaring", true);
            if (meetGaze(host, target) && elapsed % 10 == 0
                    && target.getItemBySlot(EquipmentSlot.HEAD).getItem() != item("blindfold")) {
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 40, 2), host);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), host);
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0), host);
                PossessionManager.markProvokedByPossessedHost(host, target);
            }
            return true;
        }, () -> {
            CompatReflection.call(host, "setStaring", false);
            CompatReflection.call(host, "setTargetedEntity", 0);
        });
        return true;
    }

    /** Бульбашки самого мода на сервері не рухаються за живого власника, тому струмінь рахуємо самі. */
    private static boolean seaSerpentBreath(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        float scale = CompatReflection.get(host, "getSeaSerpentScale") instanceof Float value ? value : 2.0F;
        double range = Mth.clamp(10.0D + scale * 2.0D, 10.0D, 26.0D);
        AbilityEffects.Style style = AbilityEffects.Style.of(AbilityElement.WATER)
                .withParticle(particle("serpent_bubble", ParticleTypes.BUBBLE));
        playSound(host, sound("sea_serpent_breath", SoundEvents.GENERIC_SPLASH), 3.0F);
        AbilityTasks.whilePossessed(ctx, 60, 1, elapsed -> {
            CompatReflection.call(host, "setBreathing", true);
            AbilityEffects.breathTick(ctx, style, range, 25.0D, elapsed >= 10 && elapsed % 10 == 0 ? 6.0F : -1.0F, false);
            return true;
        }, () -> CompatReflection.call(host, "setBreathing", false));
        return true;
    }

    /** Вистрибує вперед і вибухає піском там, де приземлиться. */
    private static boolean deathWormLunge(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        float scale = host.getAgeScale();
        CompatReflection.call(host, "setWormJumping", 30);
        playSound(host, sound(scale > 3.0F ? "deathworm_giant_attack" : "deathworm_attack", SoundEvents.SAND_BREAK), 1.0F);
        launch(ctx, 0.9D, scale > 3.0F ? 0.8D : 0.55D);
        AbilityTasks.whilePossessed(ctx, 31, 1, elapsed -> {
            boolean landed = elapsed >= 6 && (host.onGround() || ctx.player().onGround());
            if (!landed && elapsed < 30) {
                return true;
            }
            animate(host, "ANIMATION_BITE");
            AbilityEffects.slam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC), host.position(),
                    Mth.clamp(2.5D + scale * 0.7D, 3.0D, 7.0D), Math.max(4.0F, attackDamage(host, 3.0F) * 1.5F),
                    0.5D, 0.7D);
            return false;
        });
        return true;
    }

    // ---------------------------------------------------------------- решта мобів

    /** Вертикальний удар кийком: у моді він теж закінчується вибухом, що не ламає блоків. */
    private static boolean trollSmash(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        animate(host, "ANIMATION_STRIKE_VERTICAL");
        AbilityTasks.later(ctx, 10, () -> {
            Vec3 center = ahead(ctx, 1.9D);
            AbilityEffects.slam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC)
                            .withSound(SoundEvents.GENERIC_EXPLODE.value()), center, 3.5D,
                    attackDamage(host, 10.0F), 0.9D, 0.5D);
            if (host.level() instanceof ServerLevel level) {
                AbilityEffects.particles(level, ParticleTypes.EXPLOSION, center.add(0.0D, 0.5D, 0.0D), 3,
                        new Vec3(0.8D, 0.3D, 0.8D), 0.0D);
            }
        });
        return true;
    }

    private static boolean amphithereWingBlast(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        animate(host, "ANIMATION_WING_BLAST");
        playSound(host, sound("amphithere_gust", SoundEvents.PHANTOM_FLAP), 1.0F);
        AbilityEffects.Style style = AbilityEffects.Style.of(AbilityElement.GENERIC);
        AbilityTasks.whilePossessed(ctx, 22, 1, elapsed -> {
            if (elapsed < 6 || elapsed % 5 != 0) {
                return true;
            }
            Vec3 look = ctx.player().getLookAngle();
            if (host.level() instanceof ServerLevel level) {
                AbilityEffects.particles(level, ParticleTypes.CLOUD, host.position().add(look).add(0.0D, 0.8D, 0.0D), 16,
                        new Vec3(0.8D, 0.4D, 0.8D), 0.15D);
            }
            for (LivingEntity victim : AbilityEffects.inRadius(ctx, host.position(), 7.0D)) {
                Vec3 offset = victim.position().subtract(host.position());
                if (offset.lengthSqr() < 1.0D || offset.normalize().dot(look) > 0.4D) {
                    AbilityEffects.hit(ctx, victim, attackDamage(host, 7.0F) * 0.5F, style);
                    victim.knockback(0.9D, -look.x, -look.z);
                }
            }
            return true;
        });
        return true;
    }

    /** Удар кігтями знизу вгору: підкидає всіх перед собою. */
    private static boolean hippogryphTalons(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        animate(host, "ANIMATION_SCRATCH");
        AbilityTasks.later(ctx, 6, () -> AbilityEffects.slam(ctx, AbilityEffects.Style.of(AbilityElement.GENERIC)
                        .withSound(sound("hippogryph_idle", SoundEvents.PLAYER_ATTACK_SWEEP)), ahead(ctx, 1.5D), 2.8D,
                attackDamage(host, 5.0F), 0.3D, 0.9D));
        return true;
    }

    /** Швидкий плавець: ривок у воді, на суші лише короткий стрибок. */
    private static boolean hippocampusDash(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (host.isPassenger()) {
            return false;
        }
        boolean water = host.isInWater();
        if (water) {
            setMotion(ctx, ctx.player().getLookAngle().scale(1.6D));
        } else {
            launch(ctx, 0.6D, 0.35D);
        }
        if (host.level() instanceof ServerLevel level) {
            AbilityEffects.particles(level, water ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH,
                    host.position().add(0.0D, 0.5D, 0.0D), 20, new Vec3(0.6D, 0.3D, 0.6D), 0.1D);
        }
        playSound(host, SoundEvents.DOLPHIN_SWIM, 1.0F);
        return true;
    }

    /** Два залпи по чотири бронзові пера, на 7-му і 14-му тіках анімації, як у моді. */
    private static boolean stymphalianFeathers(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        animate(host, "ANIMATION_SHOOT_ARROWS");
        SoundEvent sound = sound("stymphalian_bird_attack", SoundEvents.SKELETON_SHOOT);
        for (int delay : new int[] {7, 14}) {
            AbilityTasks.later(ctx, delay, () -> {
                playSound(host, sound, 1.0F);
                Vec3 look = ctx.player().getLookAngle();
                Vec3 side = new Vec3(-look.z, 0.0D, look.x);
                side = side.lengthSqr() < 1.0E-4D ? Vec3.ZERO : side.normalize().scale(0.6D);
                Vec3 front = host.getEyePosition().add(look.scale(host.getBbWidth() * 0.5D + 0.3D));
                for (int i = 0; i < 4; i++) {
                    Vec3 from = front.add(side.scale(i % 2 == 0 ? 1.0D : -1.0D));
                    if (!shoot(ctx, "stymphalian_feather", from, look, 1.8F, 5.0F)) {
                        shoot(ctx, ResourceLocation.withDefaultNamespace("arrow"), from, look, 1.8F, 5.0F);
                    }
                }
            });
        }
        return true;
    }

    /** Прокляття, яким піксі нагороджує обкраденого; ефект залежить від її кольору. */
    private static boolean pixieCurse(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        int color = CompatReflection.get(host, "getColor") instanceof Integer value ? value : 0;
        Holder<MobEffect> curse = MobEffects.WEAKNESS;
        if (CompatReflection.field(host, "negativePotions") instanceof Holder<?>[] curses
                && color >= 0 && color < curses.length && curses[color].value() instanceof MobEffect effect) {
            curse = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect);
        }
        target.addEffect(new MobEffectInstance(curse, 200, 1), host);
        PossessionManager.markProvokedByPossessedHost(host, target);
        playSound(host, sound("pixie_taunt", SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM), 1.0F);
        if (host.level() instanceof ServerLevel level) {
            // Швидкість цієї частинки — її колір.
            Vec3 rgb = CompatReflection.field(host, "PARTICLE_RGB") instanceof float[][] colors
                    && color >= 0 && color < colors.length ? new Vec3(colors[color][0], colors[color][1], colors[color][2])
                    : new Vec3(1.0D, 0.6D, 1.0D);
            ParticleOptions dust = particle("pixie_dust", ParticleTypes.WITCH);
            Vec3 from = host.getBoundingBox().getCenter();
            Vec3 path = target.getBoundingBox().getCenter().subtract(from);
            for (int i = 0; i <= 24; i++) {
                AbilityEffects.particles(level, dust, from.add(path.scale(i / 24.0D)), 0, rgb, 1.0D);
            }
        }
        return true;
    }

    /** Політ крізь ворогів: кожного зачепленого б'є один раз. */
    private static boolean ghostCharge(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (host.isPassenger()) {
            return false;
        }
        animate(host, "ANIMATION_SCARE");
        CompatReflection.call(host, "setCharging", true);
        playSound(host, sound("ghost_attack", SoundEvents.VEX_CHARGE), 1.0F);
        setMotion(ctx, ctx.player().getLookAngle().scale(1.5D));
        Set<UUID> struck = new HashSet<>();
        AbilityTasks.whilePossessed(ctx, 16, 1, elapsed -> {
            for (LivingEntity victim : AbilityEffects.victims(ctx, host.getBoundingBox().inflate(0.8D))) {
                if (struck.add(victim.getUUID())) {
                    AbilityEffects.hit(ctx, victim, attackDamage(host, 3.0F) * 2.0F,
                            AbilityEffects.Style.of(AbilityElement.GENERIC));
                }
            }
            return true;
        }, () -> CompatReflection.call(host, "setCharging", false));
        return true;
    }

    /** Піднімає двох прислужників і кидає череп, що наводиться на ціль. */
    private static boolean lichSummon(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        EntityType<?> thrall = type("dread_thrall");
        int raised = thrall == null ? 0 : AbilityEffects.summon(ctx, thrall, host.position(), 2, 600);
        if (ctx.target() != null) {
            PossessionManager.holdTarget(host, ctx.target(), 60);
        }
        Vec3 look = ctx.player().getLookAngle();
        boolean shot = shoot(ctx, "dread_lich_skull", host.getEyePosition().add(look.scale(0.8D)), look, 1.2F, 1.0F);
        if (raised == 0 && !shot) {
            return false;
        }
        animate(host, "ANIMATION_SUMMON");
        playSound(host, sound("dread_lich_summon", SoundEvents.EVOKER_CAST_SPELL), 1.0F);
        return true;
    }

    // ---------------------------------------------------------------- ближній бій

    /** Анімація мода, тік удару в ній і сила відкидання. */
    private record Swing(String animation, int hitTick, double knockback) {
    }

    /** Одна з атак мода; шкода припадає на той самий тік анімації. */
    private static boolean swing(AbilityContext ctx, List<Swing> swings, double margin) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || !isNear(ctx, margin)
                || isDragon(host) && isDeadBody(host)) {
            return false;
        }
        wake(host);
        Swing swing = swings.get(host.getRandom().nextInt(swings.size()));
        animate(host, swing.animation());
        AbilityTasks.later(ctx, swing.hitTick(), () -> {
            if (AbilityEffects.targetValid(ctx) && isNear(ctx, margin + 1.0D) && AbilityEffects.hit(ctx, target,
                    attackDamage(host, 3.0F), AbilityEffects.Style.of(AbilityElement.GENERIC))) {
                target.knockback(swing.knockback(), host.getX() - target.getX(), host.getZ() - target.getZ());
            }
        });
        return true;
    }

    private static boolean isDragon(LivingEntity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().endsWith("_dragon");
    }

    private static boolean isNear(AbilityContext ctx, double margin) {
        return ctx.target() != null
                && ctx.host().getBoundingBox().inflate(margin).intersects(ctx.target().getBoundingBox());
    }

    private static float attackDamage(LivingEntity host, float fallback) {
        return host.getAttribute(Attributes.ATTACK_DAMAGE) == null ? fallback
                : (float) host.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    // ---------------------------------------------------------------- спільне

    /** Запускає анімацію мода з початку; клієнтам її надсилає AnimationHandler на нульовому тіку. */
    private static void animate(LivingEntity host, String name) {
        Object animation = CompatReflection.field(host, name);
        if (animation != null) {
            CompatReflection.call(host, "setAnimationTick", 0);
            CompatReflection.call(host, "setAnimation", animation);
        }
    }

    /** Моба змушує глянути у відповідь; гравець мусить дивитися сам, тож може відвернутися. */
    private static boolean meetGaze(LivingEntity host, LivingEntity target) {
        if (target instanceof Mob mob && PossessionManager.getPossessorId(target) == null) {
            mob.getLookControl().setLookAt(host, 30.0F, 30.0F);
            return true;
        }
        Vec3 toHost = host.getEyePosition().subtract(target.getEyePosition());
        return toHost.lengthSqr() < 1.0E-4D || target.getViewVector(1.0F).dot(toHost.normalize()) > 0.5D;
    }

    /** Точка на рівні ніг перед тілом. */
    private static Vec3 ahead(AbilityContext ctx, double distance) {
        Vec3 flat = ctx.player().getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        return flat.lengthSqr() < 1.0E-4D ? ctx.host().position()
                : ctx.host().position().add(flat.normalize().scale(distance));
    }

    private static void launch(AbilityContext ctx, double horizontal, double vertical) {
        Vec3 flat = ctx.player().getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        flat = flat.lengthSqr() < 1.0E-4D ? Vec3.ZERO : flat.normalize().scale(horizontal);
        ctx.host().fallDistance = 0.0F;
        setMotion(ctx, new Vec3(flat.x, vertical, flat.z));
    }

    /** Одержимим тілом рухає гравець, тож швидкість треба задати йому. */
    private static void setMotion(AbilityContext ctx, Vec3 motion) {
        LivingEntity body = PossessionManager.usesBeta16PlayerBody(ctx.host()) ? ctx.player() : ctx.host();
        body.setDeltaMovement(motion);
        body.hasImpulse = true;
        if (body instanceof ServerPlayer player && player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    private static boolean shoot(AbilityContext ctx, String path, Vec3 from, Vec3 direction, float speed,
                                 float inaccuracy) {
        return shoot(ctx, id(path), from, direction, speed, inaccuracy);
    }

    private static boolean shoot(AbilityContext ctx, ResourceLocation id, Vec3 from, Vec3 direction, float speed,
                                 float inaccuracy) {
        LivingEntity host = ctx.host();
        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
        Entity entity = type.isEmpty() ? null : type.get().create(host.level());
        if (!(entity instanceof Projectile projectile)) {
            if (entity != null) {
                entity.discard();
            }
            return false;
        }
        // Впритул до стіни снаряд не повинен з'явитися по інший бік.
        Vec3 eye = host.getEyePosition();
        Vec3 start = clip(host, eye, from).getType() == HitResult.Type.MISS ? from : eye;
        projectile.setOwner(host);
        projectile.setPos(start.x, start.y - projectile.getBbHeight() * 0.5D, start.z);
        projectile.shoot(direction.x, direction.y, direction.z, speed, inaccuracy);
        if (projectile instanceof AbstractArrow arrow) {
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        }
        return host.level().addFreshEntity(projectile);
    }

    private static BlockHitResult clip(LivingEntity host, Vec3 from, Vec3 to) {
        return host.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, host));
    }

    private static void playSound(LivingEntity at, SoundEvent sound, float volume) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, at.getSoundSource(), volume, 1.0F);
    }

    /** Пакет сутностей мода: у різних портах він різний, а вкладені назви здебільшого збігаються. */
    private static String modPackage(LivingEntity host) {
        return host.getClass().getPackageName();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    @Nullable
    private static EntityType<?> type(String path) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id(path)).orElse(null);
    }

    @Nullable
    private static Item item(String path) {
        return BuiltInRegistries.ITEM.getOptional(id(path)).orElse(null);
    }

    @Nullable
    private static MobEffectInstance effect(String path, int duration, int amplifier) {
        return BuiltInRegistries.MOB_EFFECT.getHolder(id(path))
                .map(holder -> new MobEffectInstance(holder, duration, amplifier)).orElse(null);
    }

    private static SoundEvent sound(String path, SoundEvent fallback) {
        return BuiltInRegistries.SOUND_EVENT.getOptional(id(path)).orElse(fallback);
    }

    private static ParticleOptions particle(String path, ParticleOptions fallback) {
        return BuiltInRegistries.PARTICLE_TYPE.getOptional(id(path)).orElse(null) instanceof ParticleOptions simple
                ? simple : fallback;
    }
}
