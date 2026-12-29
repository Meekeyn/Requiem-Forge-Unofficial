package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraftforge.event.TickEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityContext;

/** Моби, прикликані одержимим тілом: союзні йому, тимчасові й без здобичі. Позначки зберігаються в самому мобі. */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class PossessionSummons {

    private static final String OWNER = "RequiemSummonOwner";
    private static final String EXPIRES = "RequiemSummonExpires";
    /** Захист від нескінченного війська за дуже коротких кулдаунів. */
    private static final int MAX_PER_OWNER = 24;

    private static final List<Mob> ACTIVE = new ArrayList<>();

    private PossessionSummons() {
    }

    static int summon(AbilityContext ctx, EntityType<?> type, Vec3 center, int count, int lifetime,
                      Consumer<Mob> setup) {
        LivingEntity host = ctx.host();
        if (!(host.level() instanceof ServerLevel level)) {
            return 0;
        }
        UUID owner = ctx.player().getUUID();
        long active = ACTIVE.stream().filter(mob -> owner.equals(ownerId(mob))).count();
        int created = 0;
        for (int i = 0; i < count && active + created < MAX_PER_OWNER; i++) {
            Entity entity = type.create(level);
            if (!(entity instanceof Mob mob)) {
                if (entity != null) {
                    entity.discard();
                }
                throw new IllegalStateException(BuiltInRegistries.ENTITY_TYPE.getKey(type) + " is not a mob");
            }
            Vec3 spot = findSpot(level, host, mob, center);
            if (spot == null) {
                mob.discard();
                continue;
            }
            mob.moveTo(spot.x, spot.y, spot.z, host.getYRot(), 0.0F);
            adopt(mob, owner, lifetime);
            ForgeEventFactory.onFinalizeSpawn(mob, level, level.getCurrentDifficultyAt(BlockPos.containing(spot)),
                    MobSpawnType.MOB_SUMMONED, null, null);
            setup.accept(mob);
            if (!level.tryAddFreshEntityWithPassengers(mob) || mob.isRemoved()) {
                continue;
            }
            if (AbilityEffects.targetValid(ctx)) {
                mob.setTarget(ctx.target());
            }
            AbilityEffects.particles(level, ParticleTypes.POOF, spot.add(0.0D, mob.getBbHeight() * 0.5D, 0.0D), 12,
                    new Vec3(0.3D, 0.3D, 0.3D), 0.03D);
            created++;
        }
        if (created > 0) {
            AbilityEffects.playSound(host, SoundEvents.EVOKER_PREPARE_SUMMON);
        }
        return created;
    }

    /**
     * Робить моба, якого створив код іншого мода, тимчасовим союзником гравця. Найкраще викликати до появи моба
     * у світі або під час EntityJoinLevelEvent; Integer.MAX_VALUE — практично безстроково.
     */
    public static void adopt(Mob mob, UUID owner, int lifetime) {
        CompoundTag data = mob.getPersistentData();
        data.putUUID(OWNER, owner);
        data.putLong(EXPIRES, mob.level().getGameTime() + lifetime);
        // Тих, хто ще тільки з'являється, додасть onJoin.
        if (mob.isAddedToWorld() && !ACTIVE.contains(mob)) {
            ACTIVE.add(mob);
        }
    }

    @Nullable
    private static Vec3 findSpot(ServerLevel level, LivingEntity host, Mob mob, Vec3 center) {
        // Центр біля тіла: місце треба шукати за його межами.
        double inner = center.distanceTo(host.position()) < host.getBbWidth() ? host.getBbWidth() * 0.5D + 0.5D : 0.0D;
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = host.getRandom().nextDouble() * Math.PI * 2.0D;
            double distance = inner + mob.getBbWidth() * 0.5D + host.getRandom().nextDouble() * 2.0D;
            for (int lift = 0; lift <= 2; lift++) {
                Vec3 spot = center.add(Math.cos(angle) * distance, lift, Math.sin(angle) * distance);
                AABB box = mob.getDimensions(mob.getPose()).makeBoundingBox(spot);
                if (level.isLoaded(BlockPos.containing(spot)) && level.noCollision(mob, box)) {
                    return spot;
                }
            }
        }
        return null;
    }

    public static boolean isSummon(Entity entity) {
        return ownerId(entity) != null;
    }

    static boolean isSummonOf(Entity entity, ServerPlayer player) {
        return player.getUUID().equals(ownerId(entity));
    }

    @Nullable
    private static UUID ownerId(Entity entity) {
        CompoundTag data = entity.getPersistentData();
        return data.hasUUID(OWNER) ? data.getUUID(OWNER) : null;
    }

    /** Чи мусить прикликаний моб лишити цю істоту в спокої. */
    private static boolean mustSpare(Entity summon, LivingEntity victim) {
        UUID owner = ownerId(summon);
        if (owner == null || !(summon.level() instanceof ServerLevel level)) {
            return false;
        }
        if (owner.equals(victim.getUUID()) || owner.equals(ownerId(victim))
                || owner.equals(PossessionManager.getPossessorId(victim))) {
            return true;
        }
        ServerPlayer player = PossessionManager.getActivePossessor(level, owner);
        LivingEntity host = player == null ? null : PossessionManager.findPossessedHost(player);
        return host != null && !PossessionAbilityManager.canAffect(player, host, victim);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewTarget();
        if (target != null && mustSpare(event.getEntity(), target)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingAttackEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker != null && mustSpare(attacker, event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (isSummon(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (isSummon(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** І щойно прикликані, і завантажені з чанком після перезапуску. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Mob mob && isSummon(mob)) {
            ACTIVE.add(mob);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (ACTIVE.isEmpty()) {
            return;
        }
        List<Mob> expired = new ArrayList<>();
        ACTIVE.removeIf(mob -> {
            if (mob.isRemoved()) {
                return true;
            }
            // Одержиме тіло не забираємо в гравця; воно зникне після його виходу.
            if (mob.level().getGameTime() < mob.getPersistentData().getLong(EXPIRES)
                    || PossessionManager.getPossessorId(mob) != null) {
                return false;
            }
            expired.add(mob);
            return true;
        });
        for (Mob mob : expired) {
            if (mob.level() instanceof ServerLevel level) {
                AbilityEffects.particles(level, ParticleTypes.POOF, mob.position().add(0.0D, 0.5D, 0.0D), 12,
                        new Vec3(0.3D, 0.3D, 0.3D), 0.03D);
            }
            mob.discard();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}
