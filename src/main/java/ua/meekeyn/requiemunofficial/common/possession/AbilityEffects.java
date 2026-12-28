package ua.meekeyn.requiemunofficial.common.possession;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;

/**
 * Готові складові здібностей для JSON-дій і для Java-здібностей у common/compat.
 *
 * <p>Кожна сама перевіряє {@link AbilityContext#canAffect} і видимість цілі, приписує шкоду тілу та позначає жертв
 * спровокованими. Блоки змінюються лише з дозволу mobGriefing.
 */
public final class AbilityEffects {

    private AbilityEffects() {
    }

    /** Вигляд і додатковий ефект; null означає типове для стихії або «немає». */
    public record Style(AbilityElement element, @Nullable ParticleOptions particle, @Nullable SoundEvent sound,
                        @Nullable MobEffectInstance effect) {
        public static Style of(AbilityElement element) {
            return new Style(element, null, null, null);
        }

        public Style withParticle(ParticleOptions value) {
            return new Style(element, value, sound, effect);
        }

        public Style withSound(SoundEvent value) {
            return new Style(element, particle, value, effect);
        }

        public Style withEffect(MobEffectInstance value) {
            return new Style(element, particle, sound, value);
        }

        ParticleOptions particles() {
            return particle != null ? particle : element.particle();
        }

        SoundEvent sounds() {
            return sound != null ? sound : element.sound();
        }
    }

    // ---------------------------------------------------------------- подих і промінь

    /**
     * Подих конусом за поглядом гравця.
     *
     * @param angle        повний кут конуса в градусах
     * @param damage       шкода кожні interval тіків
     * @param blockEffects вогонь підпалює, мороз заморожує воду (лише з mobGriefing)
     */
    public static void breath(AbilityContext ctx, Style style, double range, double angle, float damage,
                              int duration, int interval, boolean blockEffects) {
        AbilityTasks.whilePossessed(ctx, duration, 1, elapsed -> {
            breathTick(ctx, style, range, angle, elapsed % interval == 0 ? damage : -1.0F, blockEffects);
            if (elapsed % 10 == 0) {
                playSound(ctx.host(), style.sounds());
            }
            return true;
        });
    }

    /** Один тік подиху; від'ємна шкода малює лише частинки. */
    public static void breathTick(AbilityContext ctx, Style style, double range, double angle, float damage,
                                  boolean blockEffects) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 look = ctx.player().getLookAngle();
        Vec3 mouth = mouth(host, look);
        BlockHitResult wall = clip(host, mouth, mouth.add(look.scale(range)));
        double visible = wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(mouth);
        double halfAngle = Math.toRadians(angle * 0.5D);

        RandomSource random = host.getRandom();
        double spread = Math.tan(Math.min(halfAngle, 1.3D));
        int count = Mth.clamp((int) (range * 0.8D), 6, 16);
        for (int i = 0; i < count; i++) {
            Vec3 direction = look.add(random.triangle(0.0D, spread), random.triangle(0.0D, spread),
                    random.triangle(0.0D, spread)).normalize();
            Vec3 point = mouth.add(direction.scale(random.nextDouble() * visible));
            // count = 0: зміщення стає напрямком руху частинки.
            particles(level, style.particles(), point, 0, direction, 0.25D);
        }
        if (damage < 0.0F) {
            return;
        }

        for (LivingEntity victim : victims(ctx, new AABB(mouth, mouth).inflate(range + 1.0D))) {
            Vec3 offset = victim.getBoundingBox().getCenter().subtract(mouth);
            double distance = offset.length();
            double size = Math.max(victim.getBbWidth(), victim.getBbHeight()) * 0.5D;
            if (distance - size > range) {
                continue;
            }
            // Велика ціль зачіпається краєм, навіть коли її центр поза конусом.
            double off = distance < 1.0E-3D ? 0.0D : Math.acos(Mth.clamp(offset.dot(look) / distance, -1.0D, 1.0D));
            if (distance > size && off > halfAngle + Math.atan2(size, distance)) {
                continue;
            }
            hit(ctx, victim, damage, style);
        }
        if (blockEffects && wall.getType() == HitResult.Type.BLOCK) {
            affectBlocks(host, style.element(), wall);
        }
    }

    /** Промінь за поглядом: влучає в першу ціль або, якщо pierce, у всі до стіни. */
    public static void beam(AbilityContext ctx, Style style, double range, double radius, float damage,
                            int duration, int interval, boolean pierce) {
        AbilityTasks.whilePossessed(ctx, duration, 1, elapsed -> {
            beamTick(ctx, style, range, radius, elapsed % interval == 0 ? damage : -1.0F, pierce);
            if (elapsed % 10 == 0) {
                playSound(ctx.host(), style.sounds());
            }
            return true;
        });
    }

    public static void beamTick(AbilityContext ctx, Style style, double range, double radius, float damage,
                                boolean pierce) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 look = ctx.player().getLookAngle();
        Vec3 start = mouth(host, look);
        BlockHitResult wall = clip(host, start, start.add(look.scale(range)));
        Vec3 end = wall.getType() == HitResult.Type.MISS ? start.add(look.scale(range)) : wall.getLocation();

        double length = end.distanceTo(start);
        LivingEntity first = null;
        double nearest = Double.MAX_VALUE;
        for (LivingEntity victim : victims(ctx, new AABB(start, end).inflate(radius + 1.0D))) {
            AABB box = victim.getBoundingBox().inflate(radius);
            double distance = box.contains(start) ? 0.0D
                    : box.clip(start, end).map(start::distanceTo).orElse(Double.MAX_VALUE);
            if (distance == Double.MAX_VALUE) {
                continue;
            }
            if (pierce) {
                if (damage >= 0.0F) {
                    hit(ctx, victim, damage, style);
                }
            } else if (distance < nearest) {
                nearest = distance;
                first = victim;
            }
        }
        if (first != null) {
            length = Math.min(length, nearest);
            if (damage >= 0.0F) {
                hit(ctx, first, damage, style);
            }
        }
        double step = Math.max(0.5D, length / 32.0D);
        for (double at = 0.0D; at <= length; at += step) {
            particles(level, style.particles(), start.add(look.scale(at)), 1, new Vec3(0.05D, 0.05D, 0.05D), 0.0D);
        }
    }

    // ---------------------------------------------------------------- удари по площі

    /** Вибух, що не зачіпає тіло, гравця в ньому та захищених PvP-правилами. */
    public static void explosion(AbilityContext ctx, Vec3 center, float power, boolean blockDamage, boolean fire) {
        LivingEntity host = ctx.host();
        // Interaction.MOB сама перевіряє mobGriefing для блоків, але не для вогню.
        boolean ignite = fire && canGrief(host);
        host.level().explode(host, Explosion.getDefaultDamageSource(host.level(), host),
                new ExplosionDamageCalculator() {
                    @Override
                    public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
                        return allowed(entity) && super.shouldDamageEntity(explosion, entity);
                    }

                    @Override
                    public float getKnockbackMultiplier(Entity entity) {
                        return allowed(entity) ? super.getKnockbackMultiplier(entity) : 0.0F;
                    }

                    private boolean allowed(Entity entity) {
                        return !(entity instanceof LivingEntity living) || ctx.canAffect(living);
                    }
                }, center.x, center.y, center.z, power, ignite,
                blockDamage ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
        for (LivingEntity victim : victims(ctx, new AABB(center, center).inflate(power * 2.0D))) {
            if (victim.distanceToSqr(center) <= power * power * 4.0D) {
                PossessionManager.markProvokedByPossessedHost(host, victim);
            }
        }
    }

    /** Удар об землю: шкода, відкидання від центра і підкидання. */
    public static void slam(AbilityContext ctx, Style style, Vec3 center, double radius, float damage,
                            double knockback, double lift) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        for (LivingEntity victim : inRadius(ctx, center, radius)) {
            hit(ctx, victim, damage, style);
            Vec3 away = victim.position().subtract(center).multiply(1.0D, 0.0D, 1.0D);
            away = away.lengthSqr() < 1.0E-4D ? ctx.player().getLookAngle().multiply(1.0D, 0.0D, 1.0D) : away;
            PossessionAbilityActions.push(victim, away.normalize().scale(knockback).add(0.0D, lift, 0.0D));
        }
        BlockState ground = level.getBlockState(BlockPos.containing(center).below());
        ParticleOptions dust = ground.isAir() ? ParticleTypes.CLOUD
                : new BlockParticleOption(ParticleTypes.BLOCK, ground);
        int points = Mth.clamp((int) (radius * 6.0D), 12, 64);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0D * i / points;
            double at = radius * (0.35D + 0.65D * host.getRandom().nextDouble());
            Vec3 point = center.add(Math.cos(angle) * at, 0.15D, Math.sin(angle) * at);
            particles(level, dust, point, 3, new Vec3(0.2D, 0.1D, 0.2D), 0.1D);
            if (style.particle() != null || style.element() != AbilityElement.GENERIC) {
                particles(level, style.particles(), point, 1, new Vec3(0.2D, 0.2D, 0.2D), 0.05D);
            }
        }
        playSound(host, style.sound() != null || style.element() != AbilityElement.GENERIC
                ? style.sounds() : SoundEvents.MACE_SMASH_GROUND_HEAVY);
    }

    /** Хмара на місці: не AreaEffectCloud, бо та діяла б і на самого гравця з тілом. */
    public static void cloud(AbilityContext ctx, Style style, Vec3 center, double radius, float damage,
                             int duration, int interval) {
        playSound(ctx.host(), style.sounds());
        AbilityTasks.detached(ctx, duration, 1, elapsed -> {
            if (!(ctx.host().level() instanceof ServerLevel level)) {
                return false;
            }
            if (elapsed % 2 == 0) {
                particles(level, style.particles(), center.add(0.0D, 0.4D, 0.0D),
                        Mth.clamp((int) (radius * 3.0D), 4, 24),
                        new Vec3(radius * 0.45D, 0.3D, radius * 0.45D), 0.01D);
            }
            if (elapsed % interval == 0) {
                for (LivingEntity victim : victims(ctx, new AABB(center, center).inflate(radius, 2.0D, radius))) {
                    if (victim.position().subtract(center).horizontalDistance()
                            <= radius + victim.getBbWidth() * 0.5D) {
                        hit(ctx, victim, damage, style);
                    }
                }
            }
            return true;
        });
    }

    // ---------------------------------------------------------------- прикликання і блоки

    /**
     * Прикликає мобів навколо точки. Вони не нападають на тіло, гравця і тих, кого {@code canAffect} захищає,
     * зникають через lifetime тіків і не лишають здобичі.
     *
     * @return кількість справді прикликаних
     */
    public static int summon(AbilityContext ctx, EntityType<?> type, Vec3 center, int count, int lifetime) {
        return PossessionSummons.summon(ctx, type, center, count, lifetime, mob -> {
        });
    }

    public static int summon(AbilityContext ctx, EntityType<?> type, Vec3 center, int count, int lifetime,
                             Consumer<net.minecraft.world.entity.Mob> setup) {
        return PossessionSummons.summon(ctx, type, center, count, lifetime, setup);
    }

    /** Тимчасові блоки (павутина) на вільних місцях у квадраті radius; потребує mobGriefing. */
    public static int placeBlocks(AbilityContext ctx, BlockState state, Vec3 center, int radius, int lifetime) {
        if (!(ctx.host().level() instanceof ServerLevel level)) {
            return 0;
        }
        int placed = 0;
        BlockPos origin = BlockPos.containing(center);
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, 0, -radius),
                origin.offset(radius, 0, radius))) {
            BlockPos target = pos.immutable();
            // Не ставимо у власне тіло: воно застрягло б у своїй павутині.
            if (!ctx.host().getBoundingBox().intersects(new AABB(target)) && level.getBlockState(target).isAir()
                    && placeBlock(ctx.host(), target, state)) {
                TemporaryBlocks.track(level, target, state, lifetime);
                placed++;
            }
        }
        return placed;
    }

    /** Ставить блок від імені тіла на місце, яке можна замінити; руйнувати нічого не може. */
    public static boolean placeBlock(LivingEntity host, BlockPos pos, BlockState state) {
        Level level = host.level();
        if (!level.isLoaded(pos) || !level.isInWorldBounds(pos) || !canGrief(host)
                || !level.getBlockState(pos).canBeReplaced() || !state.canSurvive(level, pos)) {
            return false;
        }
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        if (!level.setBlockAndUpdate(pos, state)) {
            return false;
        }
        if (EventHooks.onBlockPlace(host, snapshot, Direction.UP)) {
            snapshot.restore();
            return false;
        }
        return true;
    }

    public static boolean canGrief(LivingEntity host) {
        return EventHooks.canEntityGrief(host.level(), host);
    }

    private static void affectBlocks(LivingEntity host, AbilityElement element, BlockHitResult hit) {
        Level level = host.level();
        BlockPos front = hit.getBlockPos().relative(hit.getDirection());
        if (element == AbilityElement.FIRE && level.getBlockState(front).isAir()) {
            placeBlock(host, front, BaseFireBlock.getState(level, front));
        } else if (element == AbilityElement.FROST) {
            BlockPos water = level.getFluidState(front).isSource() ? front : hit.getBlockPos().above();
            if (level.getFluidState(water).is(Fluids.WATER) && level.getFluidState(water).isSource()
                    && level.getBlockState(water).is(Blocks.WATER)) {
                placeBlock(host, water, Blocks.FROSTED_ICE.defaultBlockState());
            } else if (level.getBlockState(front).isAir()) {
                placeBlock(host, front, Blocks.SNOW.defaultBlockState());
            }
        }
    }

    // ---------------------------------------------------------------- спільне

    public static boolean stillPossessed(AbilityContext ctx) {
        return ctx.host().isAlive() && PossessionManager.findPossessedHost(ctx.player()) == ctx.host();
    }

    /** Чи придатна ще ціль натискання (для відкладених кроків). */
    public static boolean targetValid(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        return target != null && target.isAlive() && !target.isRemoved()
                && target.level() == ctx.host().level() && ctx.canAffect(target);
    }

    /** Шкода, наслідок стихії та ефект стилю. Нульова шкода накладає лише ефекти. */
    public static boolean hit(AbilityContext ctx, LivingEntity victim, float damage, Style style) {
        LivingEntity host = ctx.host();
        float amount = damage * style.element().damageMultiplier(victim);
        boolean hurt = amount > 0.0F && victim.hurt(host.damageSources().mobAttack(host), amount);
        if (damage > 0.0F && !hurt && victim.isInvulnerableTo(host.damageSources().mobAttack(host))) {
            return false;
        }
        style.element().afterHit(victim, host);
        if (style.effect() != null) {
            victim.addEffect(new MobEffectInstance(style.effect()), host);
        }
        PossessionManager.markProvokedByPossessedHost(host, victim);
        return true;
    }

    /** Видимі тілу цілі у ділянці, на які дозволено діяти. */
    public static List<LivingEntity> victims(AbilityContext ctx, AABB area) {
        return ctx.host().level().getEntitiesOfClass(LivingEntity.class, area,
                entity -> ctx.canAffect(entity) && ctx.host().hasLineOfSight(entity));
    }

    public static List<LivingEntity> inRadius(AbilityContext ctx, Vec3 center, double radius) {
        return victims(ctx, new AABB(center, center).inflate(radius)).stream()
                .filter(victim -> victim.position().distanceTo(center) <= radius + victim.getBbWidth() * 0.5D)
                .toList();
    }

    /** Точка, куди дивиться гравець: ціль натискання, інакше блок або кінець дальності. */
    public static Vec3 lookPoint(AbilityContext ctx, double range) {
        if (targetValid(ctx)) {
            return ctx.target().position();
        }
        Vec3 eye = ctx.host().getEyePosition();
        Vec3 look = ctx.player().getLookAngle();
        BlockHitResult hit = clip(ctx.host(), eye, eye.add(look.scale(range)));
        // Трохи назад від стіни, щоб точка не опинилася всередині блока.
        return hit.getType() == HitResult.Type.MISS ? hit.getLocation()
                : hit.getLocation().subtract(look.scale(0.1D));
    }

    /** Звідки виходить подих: край тіла в напрямку погляду, але не по інший бік стіни. */
    public static Vec3 mouth(LivingEntity host, Vec3 look) {
        Vec3 eye = host.getEyePosition();
        BlockHitResult hit = clip(host, eye, eye.add(look.scale(host.getBbWidth() * 0.5D)));
        return hit.getType() == HitResult.Type.MISS ? hit.getLocation() : eye;
    }

    private static BlockHitResult clip(LivingEntity host, Vec3 from, Vec3 to) {
        return host.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, host));
    }

    public static void playSound(LivingEntity host, SoundEvent sound) {
        host.level().playSound(null, host.getX(), host.getY(), host.getZ(), sound, host.getSoundSource(), 1.0F, 1.0F);
    }

    /** Частинки, видимі далі за ванільні 32 блоки: промені й подихи босів довші. */
    public static void particles(ServerLevel level, ParticleOptions particle, Vec3 at, int count, Vec3 spread,
                                 double speed) {
        for (ServerPlayer viewer : level.players()) {
            if (viewer.connection != null && viewer.distanceToSqr(at) < 96.0D * 96.0D) {
                level.sendParticles(viewer, particle, true, at.x, at.y, at.z, count,
                        spread.x, spread.y, spread.z, speed);
            }
        }
    }
}
