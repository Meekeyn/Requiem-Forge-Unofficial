package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraft.util.Mth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.PossessionAbility;

/** Здібність із датапаку: список дій, що виконуються по черзі за одне натискання. */
final class PossessionAbilityActions implements PossessionAbility {

    private static final Set<String> REPORTED_FAILURES = ConcurrentHashMap.newKeySet();

    private final String source;
    private final List<Entry> entries;

    private PossessionAbilityActions(String source, List<Entry> entries) {
        this.source = source;
        this.entries = entries;
    }

    /** Повертає null, якщо дії були задані, але всі посилаються на незареєстровані об'єкти. */
    @Nullable
    static PossessionAbilityActions parse(String source, JsonArray array, boolean warnAboutMissing) {
        List<Entry> entries = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject object = GsonHelper.convertToJsonObject(element, "action");
            String type = GsonHelper.getAsString(object, "type");
            try {
                entries.add(withTiming(parseEntry(type, object), object));
            } catch (MissingObjectException exception) {
                if (warnAboutMissing) {
                    RequiemUnofficial.LOGGER.warn("Skipping action '{}' in {}: {}", type, source, exception.getMessage());
                } else {
                    RequiemUnofficial.LOGGER.debug("Skipping action '{}' in {}: {}", type, source, exception.getMessage());
                }
            }
        }
        return entries.isEmpty() && !array.isEmpty() ? null : new PossessionAbilityActions(source, List.copyOf(entries));
    }

    private static Entry parseEntry(String type, JsonObject json) {
        return switch (type) {
            case "melee" -> onTarget(type, PossessionAbilityActions::melee);
            case "damage" -> {
                float amount = number(json, "amount", null, 0.0F, 1.0E6F);
                yield onTarget(type, ctx -> hurt(ctx, ctx.target(), amount));
            }
            case "effect" -> {
                EffectSpec effect = effect(json);
                yield onTarget(type, ctx -> {
                    ctx.target().addEffect(effect.create(), ctx.host());
                    return Result.HIT;
                });
            }
            case "self_effect" -> {
                EffectSpec effect = effect(json);
                yield onSelf(type, ctx -> selfEffect(ctx, effect));
            }
            case "knockback" -> {
                float horizontal = number(json, "horizontal", 1.0F, 0.0F, 10.0F);
                float vertical = number(json, "vertical", 0.35F, -10.0F, 10.0F);
                yield onTarget(type, ctx -> {
                    push(ctx.target(), flatDirection(ctx, ctx.target()).scale(horizontal).add(0.0D, vertical, 0.0D));
                    return Result.HIT;
                });
            }
            case "pull" -> {
                float strength = number(json, "strength", 0.85F, 0.0F, 10.0F);
                yield onTarget(type, ctx -> pull(ctx, strength));
            }
            case "ignite" -> {
                float seconds = number(json, "seconds", 4.0F, 0.0F, 3600.0F);
                yield onTarget(type, ctx -> {
                    ctx.target().setSecondsOnFire(Mth.ceil(seconds));
                    return Result.HIT;
                });
            }
            case "freeze" -> {
                int ticks = integer(json, "ticks", 100, 1, 72000);
                yield onTarget(type, ctx -> freeze(ctx.target(), ticks));
            }
            case "leap" -> {
                float horizontal = number(json, "horizontal", 1.2F, -10.0F, 10.0F);
                float vertical = number(json, "vertical", 0.5F, -10.0F, 10.0F);
                yield onSelf(type, ctx -> leap(ctx, horizontal, vertical));
            }
            case "teleport" -> {
                float distance = number(json, "distance", 16.0F, 1.0F, 64.0F);
                yield onSelf(type, ctx -> teleportForward(ctx, distance));
            }
            case "teleport_behind" -> onTarget(type, PossessionAbilityActions::teleportBehind);
            case "projectile" -> {
                EntityType<?> entity = registered(json, "entity", BuiltInRegistries.ENTITY_TYPE).value();
                float speed = number(json, "speed", 1.5F, 0.01F, 20.0F);
                float inaccuracy = number(json, "inaccuracy", 1.0F, 0.0F, 100.0F);
                yield onSelf(type, ctx -> shoot(ctx, entity, speed, inaccuracy));
            }
            case "gust" -> {
                float radius = number(json, "radius", 6.0F, 0.5F, 32.0F);
                float strength = number(json, "strength", 1.1F, 0.0F, 10.0F);
                float damage = number(json, "damage", 0.0F, 0.0F, 1.0E6F);
                yield onSelf(type, ctx -> gust(ctx, radius, strength, damage));
            }
            case "ranged_attack" -> onTarget(type, ctx -> {
                if (!(ctx.host() instanceof RangedAttackMob ranged)) {
                    return Result.SKIPPED;
                }
                PossessionManager.holdTargetForModdedAttack(ctx.host(), ctx.target());
                ranged.performRangedAttack(ctx.target(), 1.0F);
                return Result.HIT;
            });
            case "sound" -> {
                Holder<SoundEvent> sound = registered(json, "sound", BuiltInRegistries.SOUND_EVENT);
                yield new Entry(type, false, true, 0, ctx -> {
                    playSound(ctx.host(), sound.value());
                    return Result.DONE;
                });
            }
            case "breath" -> {
                AbilityEffects.Style style = style(json, AbilityElement.GENERIC);
                float range = number(json, "range", 8.0F, 1.0F, 64.0F);
                float angle = number(json, "angle", 40.0F, 1.0F, 180.0F);
                float damage = number(json, "damage", 2.0F, 0.0F, 1.0E6F);
                int duration = integer(json, "duration_ticks", 40, 1, 600);
                int interval = integer(json, "interval", 10, 1, 600);
                boolean blocks = GsonHelper.getAsBoolean(json, "block_effects", false);
                yield new Entry(type, false, false, duration, ctx -> {
                    AbilityEffects.breath(ctx, style, range, angle, damage, duration, interval, blocks);
                    return Result.DONE;
                });
            }
            case "beam" -> {
                AbilityEffects.Style style = style(json, AbilityElement.GENERIC);
                float range = number(json, "range", 16.0F, 1.0F, 64.0F);
                float radius = number(json, "radius", 0.4F, 0.0F, 8.0F);
                float damage = number(json, "damage", 4.0F, 0.0F, 1.0E6F);
                int duration = integer(json, "duration_ticks", 1, 1, 600);
                int interval = integer(json, "interval", 10, 1, 600);
                boolean pierce = GsonHelper.getAsBoolean(json, "pierce", false);
                yield new Entry(type, false, false, duration, ctx -> {
                    AbilityEffects.beam(ctx, style, range, radius, damage, duration, interval, pierce);
                    return Result.DONE;
                });
            }
            case "explosion" -> {
                float power = number(json, "power", 2.0F, 0.1F, 16.0F);
                boolean blocks = GsonHelper.getAsBoolean(json, "block_damage", false);
                boolean fire = GsonHelper.getAsBoolean(json, "fire", false);
                yield atPlace(type, json, Place.HOST, (ctx, center) -> {
                    AbilityEffects.explosion(ctx, center, power, blocks, fire);
                    return Result.DONE;
                });
            }
            case "slam" -> {
                AbilityEffects.Style style = style(json, AbilityElement.GENERIC);
                float radius = number(json, "radius", 4.0F, 0.5F, 32.0F);
                float damage = number(json, "damage", 6.0F, 0.0F, 1.0E6F);
                float knockback = number(json, "knockback", 0.8F, -10.0F, 10.0F);
                float lift = number(json, "lift", 0.4F, -10.0F, 10.0F);
                yield atPlace(type, json, Place.HOST, (ctx, center) -> {
                    AbilityEffects.slam(ctx, style, center, radius, damage, knockback, lift);
                    return Result.DONE;
                });
            }
            case "cloud" -> {
                AbilityEffects.Style style = style(json, AbilityElement.POISON);
                float radius = number(json, "radius", 3.0F, 0.5F, 16.0F);
                float damage = number(json, "damage", 0.0F, 0.0F, 1.0E6F);
                int duration = integer(json, "duration_ticks", 100, 1, 1200);
                int interval = integer(json, "interval", 20, 1, 600);
                yield atPlace(type, json, Place.LOOK, (ctx, center) -> {
                    AbilityEffects.cloud(ctx, style, center, radius, damage, duration, interval);
                    return Result.DONE;
                });
            }
            case "summon" -> {
                EntityType<?> entity = registered(json, "entity", BuiltInRegistries.ENTITY_TYPE).value();
                int count = integer(json, "count", 2, 1, 12);
                int lifetime = integer(json, "lifetime", 600, 20, 72000);
                yield atPlace(type, json, Place.HOST, (ctx, center) ->
                        AbilityEffects.summon(ctx, entity, center, count, lifetime) > 0
                                ? Result.DONE : Result.SKIPPED);
            }
            case "place_block" -> {
                BlockState state = registered(json, "block", BuiltInRegistries.BLOCK).value().defaultBlockState();
                int radius = integer(json, "radius", 0, 0, 3);
                int lifetime = integer(json, "lifetime", 200, 1, 12000);
                yield atPlace(type, json, Place.TARGET, (ctx, center) ->
                        AbilityEffects.placeBlocks(ctx, state, center, radius, lifetime) > 0
                                ? Result.DONE : Result.SKIPPED);
            }
            default -> throw new JsonParseException("Unknown action type '" + type + "'");
        };
    }

    /** delay і repeat є в кожної дії: з них складаються серії та комбінації. */
    private static Entry withTiming(Entry entry, JsonObject json) {
        int delay = integer(json, "delay", 0, 0, 200);
        int repeat = integer(json, "repeat", 1, 1, 20);
        int interval = integer(json, "repeat_interval", 5, 1, 100);
        if (delay == 0 && repeat == 1) {
            return entry;
        }
        int channel = delay + (repeat - 1) * interval + entry.channelTicks();
        return new Entry(entry.type(), entry.needsTarget(), entry.cosmetic(), channel, ctx -> {
            Result first = delay == 0 ? entry.action().run(ctx) : Result.DONE;
            for (int i = delay == 0 ? 1 : 0; i < repeat; i++) {
                AbilityTasks.later(ctx, delay + i * interval, () -> runLater(entry, ctx));
            }
            return first == Result.SKIPPED ? Result.DONE : first;
        });
    }

    private static void runLater(Entry entry, AbilityContext ctx) {
        if (entry.needsTarget() && !AbilityEffects.targetValid(ctx)) {
            return;
        }
        if (entry.action().run(ctx) == Result.HIT && AbilityEffects.targetValid(ctx)) {
            PossessionAbilityManager.markHit(ctx.player(), ctx.host(), ctx.target());
        }
    }

    private static Entry atPlace(String type, JsonObject json, Place fallback, PlacedAction action) {
        String name = GsonHelper.getAsString(json, "at", fallback.name().toLowerCase(Locale.ROOT));
        Place place = switch (name) {
            case "host" -> Place.HOST;
            case "target" -> Place.TARGET;
            case "look" -> Place.LOOK;
            default -> throw new JsonParseException("'at' must be host, target or look: " + name);
        };
        return new Entry(type, place == Place.TARGET, false, 0, ctx -> {
            Vec3 center = switch (place) {
                case HOST -> ctx.host().position();
                case TARGET -> ctx.target().position();
                case LOOK -> AbilityEffects.lookPoint(ctx, ctx.reach());
            };
            Result result = action.run(ctx, center);
            return result == Result.DONE && place == Place.TARGET ? Result.HIT : result;
        });
    }

    private static AbilityEffects.Style style(JsonObject json, AbilityElement fallback) {
        String name = GsonHelper.getAsString(json, "element", fallback.name().toLowerCase(Locale.ROOT));
        AbilityElement element = switch (name) {
            case "generic" -> AbilityElement.GENERIC;
            case "fire" -> AbilityElement.FIRE;
            case "frost" -> AbilityElement.FROST;
            case "lightning" -> AbilityElement.LIGHTNING;
            case "poison" -> AbilityElement.POISON;
            case "water" -> AbilityElement.WATER;
            default -> throw new JsonParseException("Unknown element '" + name + "'");
        };
        int duration = integer(json, "effect_duration", 100, 1, 1000000);
        int amplifier = integer(json, "effect_amplifier", 0, 0, 255);
        ParticleOptions particle = null;
        if (json.has("particle")) {
            if (!(registered(json, "particle", BuiltInRegistries.PARTICLE_TYPE).value() instanceof ParticleOptions simple)) {
                throw new JsonParseException("'particle' must be a particle without parameters");
            }
            particle = simple;
        }
        return new AbilityEffects.Style(element, particle,
                json.has("sound") ? registered(json, "sound", BuiltInRegistries.SOUND_EVENT).value() : null,
                json.has("effect") ? new MobEffectInstance(
                        registered(json, "effect", BuiltInRegistries.MOB_EFFECT).value(), duration, amplifier) : null);
    }

    /** Скільки тіків триває найдовша дія: кулдаун не може бути коротшим, інакше подихи накладалися б. */
    int channelTicks() {
        return entries.stream().mapToInt(Entry::channelTicks).max().orElse(0);
    }

    @Override
    public boolean use(AbilityContext context) {
        boolean cosmeticOnly = entries.stream().allMatch(Entry::cosmetic);
        // Промах: без цілі є сенс діяти, лише якщо щось робить саме тіло (звук сам по собі не рахується).
        if (context.target() == null && !cosmeticOnly
                && entries.stream().allMatch(entry -> entry.needsTarget() || entry.cosmetic())) {
            return false;
        }

        boolean used = false;
        boolean hit = false;
        for (Entry entry : entries) {
            if (!stillPossessed(context)) {
                break;
            }
            if (entry.needsTarget() && (context.target() == null || !context.target().isAlive())) {
                continue;
            }
            Result result;
            try {
                result = entry.action().run(context);
            } catch (RuntimeException | LinkageError exception) {
                // Чужий снаряд чи моб може не розраховувати на такий виклик: інші дії мають спрацювати.
                if (REPORTED_FAILURES.add(source + '#' + entry.type())) {
                    RequiemUnofficial.LOGGER.error("Action '{}' in {} failed; further failures are not logged",
                            entry.type(), source, exception);
                }
                result = Result.DONE;
            }
            used |= result != Result.SKIPPED && (cosmeticOnly || !entry.cosmetic());
            hit |= result == Result.HIT;
        }
        if (hit && context.target() != null) {
            PossessionAbilityManager.markHit(context.player(), context.host(), context.target());
        }
        return used;
    }

    private static boolean stillPossessed(AbilityContext ctx) {
        return ctx.host().isAlive() && PossessionManager.findPossessedHost(ctx.player()) == ctx.host();
    }

    private static Result melee(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        // Пасивні моби не мають атрибута атаки, і doHurtTarget на них кидає виняток.
        if (host.getAttribute(Attributes.ATTACK_DAMAGE) == null) {
            return hurt(ctx, ctx.target(), 1.0F);
        }
        PossessionManager.holdTargetForModdedAttack(host, ctx.target());
        boolean hit = host instanceof Mob mob && mob.doHurtTarget(ctx.target())
                || PossessionManager.isVanillaBody(host) && PossessionManager.tryAttributeAttack(host, ctx.target());
        return hit ? Result.HIT : Result.DONE;
    }

    private static Result hurt(AbilityContext ctx, LivingEntity victim, float amount) {
        return victim.hurt(ctx.host().damageSources().mobAttack(ctx.host()), amount) ? Result.HIT : Result.DONE;
    }

    private static Result selfEffect(AbilityContext ctx, EffectSpec effect) {
        ctx.host().addEffect(effect.create());
        // Рух і зір одержимого тіла обчислює клієнт гравця, тож ці ефекти потрібні й самому гравцеві.
        if (ctx.player().connection != null && (effect.holder().value() == (MobEffects.SLOW_FALLING)
                || effect.holder().value() == (MobEffects.LEVITATION)
                || effect.holder().value() == (MobEffects.DOLPHINS_GRACE)
                || effect.holder().value() == (MobEffects.NIGHT_VISION))) {
            ctx.player().addEffect(effect.create());
        }
        return Result.DONE;
    }

    private static Result pull(AbilityContext ctx, float strength) {
        Vec3 offset = ctx.host().position().subtract(ctx.target().position());
        if (offset.lengthSqr() < 1.0E-4D) {
            return Result.DONE;
        }
        Vec3 impulse = offset.normalize().scale(strength);
        push(ctx.target(), new Vec3(impulse.x, Math.max(0.05D, impulse.y), impulse.z));
        return Result.HIT;
    }

    private static Result freeze(LivingEntity target, int ticks) {
        if (!target.canFreeze()) {
            return Result.DONE;
        }
        target.setTicksFrozen(Math.min(target.getTicksRequiredToFreeze() + ticks, target.getTicksFrozen() + ticks));
        return Result.HIT;
    }

    private static Result leap(AbilityContext ctx, float horizontal, float vertical) {
        LivingEntity host = ctx.host();
        Vec3 look = ctx.player().getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        if (host.isPassenger() || flat.lengthSqr() < 1.0E-4D) {
            return Result.SKIPPED;
        }
        flat = flat.normalize().scale(horizontal);
        host.fallDistance = 0.0F;
        setMotion(host, new Vec3(flat.x, vertical, flat.z));
        return Result.DONE;
    }

    private static Result teleportForward(AbilityContext ctx, float distance) {
        LivingEntity host = ctx.host();
        if (host.isPassenger() || !(host.level() instanceof ServerLevel level)) {
            return Result.SKIPPED;
        }
        Vec3 look = ctx.player().getLookAngle();
        Vec3 eye = host.getEyePosition();
        HitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(distance)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, host));
        double range = hit.getType() == HitResult.Type.MISS ? distance : hit.getLocation().distanceTo(eye);
        for (double step = range; step >= 1.0D; step -= 0.5D) {
            Vec3 point = eye.add(look.scale(step));
            // Погляд трохи вниз веде ноги під землю, тому пробуємо й вищі положення тіла на промені.
            for (double lowering : new double[] {1.0D, 0.5D, 0.0D}) {
                Vec3 destination = findStandingSpot(level, host,
                        point.subtract(0.0D, host.getEyeHeight() * lowering, 0.0D));
                if (destination != null) {
                    teleport(ctx, destination);
                    return Result.DONE;
                }
            }
        }
        return Result.SKIPPED;
    }

    private static Result teleportBehind(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (host.isPassenger() || !(host.level() instanceof ServerLevel level)) {
            return Result.SKIPPED;
        }
        double distance = (host.getBbWidth() + target.getBbWidth()) * 0.5D + 0.6D;
        for (int angle : new int[] {0, 30, -30, 60, -60, 90, -90}) {
            Vec3 back = Vec3.directionFromRotation(0.0F, target.getYRot() + 180.0F + angle).scale(distance);
            Vec3 destination = findStandingSpot(level, host, target.position().add(back).add(0.0D, 1.0D, 0.0D));
            if (destination == null) {
                destination = findStandingSpot(level, host, target.position().add(back));
            }
            if (destination != null) {
                // Після стрибка за спину гравець має дивитися на ціль, а не від неї.
                Vec3 delta = target.getEyePosition().subtract(destination.add(0.0D, host.getEyeHeight(), 0.0D));
                float yRot = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0D);
                float xRot = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
                ctx.player().setYRot(yRot);
                ctx.player().setYHeadRot(yRot);
                ctx.player().setXRot(xRot);
                teleport(ctx, destination);
                return Result.HIT;
            }
        }
        return Result.SKIPPED;
    }

    /** Вільне місце у точці або до 4 блоків нижче; наземним тілам потрібна опора, літунам і плавцям — ні. */
    @Nullable
    private static Vec3 findStandingSpot(ServerLevel level, LivingEntity host, Vec3 feet) {
        BlockPos origin = BlockPos.containing(feet);
        if (!level.isLoaded(origin) || !level.getWorldBorder().isWithinBounds(origin)
                || !level.noCollision(host, boxAt(host, feet))) {
            return null;
        }
        if (EntityMobilityManager.get(host).canFly() || !level.getFluidState(origin).isEmpty()) {
            return feet;
        }
        if (level.noCollision(host, boxAt(host, feet).expandTowards(0.0D, -4.0D, 0.0D))) {
            return null;
        }
        // Опускаємо тіло дрібними кроками, доки не впреться в опору.
        for (double drop = 0.0D; drop < 4.0D; drop += 0.0625D) {
            if (!level.noCollision(host, boxAt(host, feet.subtract(0.0D, drop + 0.0625D, 0.0D)))) {
                return feet.subtract(0.0D, drop, 0.0D);
            }
        }
        return null;
    }

    private static AABB boxAt(LivingEntity host, Vec3 feet) {
        return host.getDimensions(host.getPose()).makeBoundingBox(feet);
    }

    private static void teleport(AbilityContext ctx, Vec3 destination) {
        LivingEntity host = ctx.host();
        ServerPlayer driver = PossessionManager.beta16Possessor(host);
        playSound(host, SoundEvents.ENDERMAN_TELEPORT);
        if (driver == null) {
            host.teleportTo(destination.x, destination.y, destination.z);
        } else {
            if (driver.connection != null) {
                driver.connection.teleport(destination.x, destination.y, destination.z,
                        driver.getYRot(), driver.getXRot());
            } else {
                driver.absMoveTo(destination.x, destination.y, destination.z, driver.getYRot(), driver.getXRot());
            }
            driver.fallDistance = 0.0F;
            PossessionManager.syncBeta16HostToPlayer(driver, host);
        }
        host.fallDistance = 0.0F;
        playSound(host, SoundEvents.ENDERMAN_TELEPORT);
    }

    private static Result shoot(AbilityContext ctx, EntityType<?> type, float speed, float inaccuracy) {
        LivingEntity host = ctx.host();
        Entity entity = type.create(host.level());
        if (!(entity instanceof Projectile projectile)) {
            if (entity != null) {
                entity.discard();
            }
            throw new IllegalStateException(BuiltInRegistries.ENTITY_TYPE.getKey(type) + " is not a projectile");
        }
        Vec3 look = ctx.player().getLookAngle();
        Vec3 eye = host.getEyePosition();
        double offset = (host.getBbWidth() + projectile.getBbWidth()) * 0.5D + 0.25D;
        Vec3 spawn = eye.add(look.scale(offset));
        if (host.level().clip(new ClipContext(eye, spawn, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, host)).getType() != HitResult.Type.MISS) {
            // Впритул до стіни: інакше снаряд з'явився б по інший бік.
            spawn = eye;
        }
        projectile.setOwner(host);
        projectile.setPos(spawn.x, spawn.y - projectile.getBbHeight() * 0.5D, spawn.z);
        projectile.shoot(look.x, look.y, look.z, speed, inaccuracy);
        if (projectile instanceof AbstractArrow arrow) {
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        }
        if (!host.level().addFreshEntity(projectile)) {
            return Result.SKIPPED;
        }
        return ctx.target() == null ? Result.DONE : Result.HIT;
    }

    /** Порив у напрямку погляду, як у вбудованого gustForward. */
    private static Result gust(AbilityContext ctx, float radius, float strength, float damage) {
        LivingEntity host = ctx.host();
        Vec3 look = ctx.player().getLookAngle();
        for (LivingEntity victim : host.level().getEntitiesOfClass(LivingEntity.class,
                host.getBoundingBox().inflate(radius), ctx::canAffect)) {
            Vec3 offset = victim.position().subtract(host.position());
            if (offset.length() > radius + host.getBbWidth() * 0.5D
                    || offset.lengthSqr() > 1.0E-4D && offset.normalize().dot(look) < 0.45D
                    || !host.hasLineOfSight(victim)) {
                continue;
            }
            if (damage > 0.0F) {
                hurt(ctx, victim, damage);
            }
            push(victim, new Vec3(look.x * strength, 0.35D * Math.min(1.0F, strength), look.z * strength));
            PossessionManager.markProvokedByPossessedHost(host, victim);
        }
        host.level().playSound(null, host.getX(), host.getY(), host.getZ(),
                SoundEvents.PHANTOM_FLAP, host.getSoundSource(), 1.0F, 0.75F);
        if (host.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, host.getX() + look.x, host.getY(0.5D), host.getZ() + look.z,
                    24, 0.4D, 0.4D, 0.4D, 0.08D);
        }
        return Result.DONE;
    }

    private static Vec3 flatDirection(AbilityContext ctx, LivingEntity target) {
        Vec3 offset = target.position().subtract(ctx.host().position()).multiply(1.0D, 0.0D, 1.0D);
        if (offset.lengthSqr() < 1.0E-4D) {
            offset = ctx.player().getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        }
        return offset.normalize();
    }

    static void push(LivingEntity victim, Vec3 impulse) {
        double scale = 1.0D - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (scale > 0.0D) {
            ServerPlayer driver = PossessionManager.beta16Possessor(victim);
            LivingEntity body = driver == null ? victim : driver;
            setMotion(victim, body.getDeltaMovement().add(impulse.scale(scale)));
        }
    }

    /** Одержимим тілом рухає гравець, тож швидкість треба задати йому, а не тілу. */
    private static void setMotion(LivingEntity entity, Vec3 motion) {
        ServerPlayer driver = PossessionManager.beta16Possessor(entity);
        LivingEntity body = driver == null ? entity : driver;
        body.setDeltaMovement(motion);
        body.hasImpulse = true;
        if (body instanceof ServerPlayer player && player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    private static void playSound(LivingEntity host, SoundEvent sound) {
        host.level().playSound(null, host.getX(), host.getY(), host.getZ(), sound, host.getSoundSource(), 1.0F, 1.0F);
    }

    private static Entry onTarget(String type, Action action) {
        return new Entry(type, true, false, 0, action);
    }

    private static Entry onSelf(String type, Action action) {
        return new Entry(type, false, false, 0, action);
    }

    private static EffectSpec effect(JsonObject json) {
        // Числа перевіряємо раніше за реєстр, щоб помилка у файлі не ховалася за відсутнім модом.
        int duration = integer(json, "duration", 100, 1, 1000000);
        int amplifier = integer(json, "amplifier", 0, 0, 255);
        return new EffectSpec(registered(json, "effect", BuiltInRegistries.MOB_EFFECT), duration, amplifier);
    }

    private static <T> Holder<T> registered(JsonObject json, String key, Registry<T> registry) {
        String value = GsonHelper.getAsString(json, key);
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            throw new JsonParseException("Invalid id '" + value + "' in '" + key + "'");
        }
        Optional<Holder.Reference<T>> holder = registry.getHolder(net.minecraft.resources.ResourceKey.create(registry.key(), id));
        if (holder.isEmpty()) {
            throw new MissingObjectException(id + " is not registered");
        }
        return holder.get();
    }

    private static float number(JsonObject json, String key, @Nullable Float fallback, float min, float max) {
        float value = fallback == null ? GsonHelper.getAsFloat(json, key) : GsonHelper.getAsFloat(json, key, fallback);
        if (!(value >= min && value <= max)) {
            throw new JsonParseException("'" + key + "' must be between " + min + " and " + max + ": " + value);
        }
        return value;
    }

    private static int integer(JsonObject json, String key, int fallback, int min, int max) {
        int value = GsonHelper.getAsInt(json, key, fallback);
        if (value < min || value > max) {
            throw new JsonParseException("'" + key + "' must be between " + min + " and " + max + ": " + value);
        }
        return value;
    }

    private enum Result {
        /** Нічого не сталося, кулдаун не починається. */
        SKIPPED,
        DONE,
        /** Дія подіяла на ціль: вона (і критерій досягнення) дізнається про нападника. */
        HIT
    }

    @FunctionalInterface
    private interface Action {
        Result run(AbilityContext context);
    }

    @FunctionalInterface
    private interface PlacedAction {
        Result run(AbilityContext context, Vec3 center);
    }

    private enum Place {
        HOST,
        TARGET,
        LOOK
    }

    private record Entry(String type, boolean needsTarget, boolean cosmetic, int channelTicks, Action action) {
    }

    private record EffectSpec(Holder<MobEffect> holder, int duration, int amplifier) {
        MobEffectInstance create() {
            return new MobEffectInstance(holder.value(), duration, amplifier);
        }
    }

    private static final class MissingObjectException extends RuntimeException {
        MissingObjectException(String message) {
            super(message);
        }
    }
}
