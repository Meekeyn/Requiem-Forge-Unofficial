package ua.meekeyn.requiemunofficial.common.compat.borninchaos;

import net.minecraftforge.eventbus.api.Event;
import ua.meekeyn.requiemunofficial.common.hook.LivingPostTickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Здібності мобів Born in Chaos (born_in_chaos_v1). Викликається, лише якщо мод встановлено.
 *
 * <p>Тут немає власних імітацій: клавіша запускає ту саму процедуру, яку мод виконує, коли моба поранено, або його
 * власний постріл. Умови (здоров'я, вогонь), ефекти-перезарядки, шкоду й дальність перевіряє і задає сам мод.
 * Ефекти звичайного удару мод додає своїми обробниками, тож ближній бій лишається вбудованим.
 */
public final class BornInChaosAbilities {

    private static final String MOD_ID = "born_in_chaos_v1";
    private static final String PACKAGE = "net.mcreator.borninchaosv.";
    private static final String DEPLETION = "magic_depletion";
    private static final String BLOCK_BREAK = "block_break";

    private BornInChaosAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        registerShots(registrar);
        registerWoundReactions(registrar);

        registrar.attack("lifestealer", 20, 3.5D, BornInChaosAbilities::reveal);
        registrar.attack("spiritof_chaos", 20, 3.5D,
                ctx -> ctx.target() != null && anonymousHit(ctx, ctx.target()));
        registrar.attack("corpse_fly", 20, 3.5D, BornInChaosAbilities::infest);
        registrar.ability("phantom_creeper", 20, 16.0D, BornInChaosAbilities::split);
        registrar.ability("baby_spider", 20, 4.5D, BornInChaosAbilities::leap);

        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingEvent.LivingTickEvent.class, BornInChaosForms::onTickStart);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingPostTickEvent.class, BornInChaosForms::onTickEnd);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, EntityJoinLevelEvent.class, event -> {
            if (!BornInChaosForms.onJoin(event)) {
                BornInChaosMinions.onJoin(event);
            }
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, MobEffectEvent.Applicable.class, BornInChaosAbilities::spareFromEffects);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingAttackEvent.class, BornInChaosAbilities::filterDamage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ProjectileImpactEvent.class, BornInChaosAbilities::passOwnPlayer);
    }

    // ---------------------------------------------------------------- постріли: у моді це єдина атака цих мобів

    private static void registerShots(CompatRegistrar registrar) {
        for (String entity : List.of("bonescaller", "bonescaller_not_despawn", "supreme_bonescaller",
                "supreme_bonescaller_not_despawn")) {
            shot(registrar, entity, 45, 10.0D, "StaffofMagicArrows2ProjectileEntity");
        }
        shot(registrar, "supreme_bonescaller_stage_2", 35, 10.0D, "StaffofMagicArrows2ProjectileEntity");
        shot(registrar, "dark_vortex", 50, 14.0D, "StaffofBlindnessProjectileEntity");
        shot(registrar, "pumpkinhead", 25, 10.0D, "PumpkinStaff2ProjectileEntity");
        shot(registrar, "sir_pumpkinhead_without_horse", 50, 10.0D, "PumpkinStaff2ProjectileEntity");
        shot(registrar, "mrs_pumpkin", 60, 15.0D, "PumpkinStaff2ProjectileEntity");
        shot(registrar, "lord_pumpkinhead_withouta_horse", 30, 16.0D, "PumpkinPistol2ProjectileEntity");
        shot(registrar, "lord_pumpkinhead_head", 25, 20.0D, "PumpkinPistol2ProjectileEntity");
        shot(registrar, "missioner", 60, 15.0D, "MissionaryChargeEntity");
        shot(registrar, "missionary_raider", 60, 15.0D, "MissionaryChargeEntity");
    }

    /** Перезарядка й дальність ті самі, що в RangedAttackGoal цього моба. */
    private static void shot(CompatRegistrar registrar, String entity, int interval, double radius,
                             String projectile) {
        registrar.attack(entity, interval, radius, ctx -> shoot(ctx, PACKAGE + "entity." + projectile));
    }

    private static boolean shoot(AbilityContext ctx, String projectile) {
        LivingEntity host = ctx.host();
        if (ctx.target() != null && host instanceof RangedAttackMob ranged) {
            ranged.performRangedAttack(ctx.target(), 1.0F);
        } else {
            // Без цілі: постріл того самого снаряда мода за поглядом, з тією самою шкодою.
            host.setYRot(ctx.player().getYRot());
            host.setYHeadRot(ctx.player().getYRot());
            host.setXRot(ctx.player().getXRot());
            if (!CompatReflection.callStatic(projectile, "shoot", host.level(), host, host.getRandom())) {
                return false;
            }
        }
        // Анімацію пострілу мод вмикає прапорцем SHOOT на один тік.
        AbilityTasks.whilePossessed(ctx, 3, 1, elapsed -> {
            setShooting(host, true);
            return true;
        }, () -> setShooting(host, false));
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void setShooting(LivingEntity host, boolean shooting) {
        if (CompatReflection.field(host, "SHOOT") instanceof EntityDataAccessor<?> accessor) {
            host.getEntityData().set((EntityDataAccessor<Boolean>) accessor, shooting);
        }
    }

    // ---------------------------------------------------------------- відповідь на поранення

    /** Аргументи процедури мода: світ і координати, лише висота чи саме тіло; дехто хоче ще й нападника. */
    private enum Arguments { POSITION, POSITION_AND_SOURCE, HEIGHT, BODY }

    /** marker — ефект, який процедура накладає на тіло, коли справді спрацювала; він же її перезарядка в моді. */
    private record Reaction(String procedure, Arguments arguments, String... markers) {
    }

    private static void registerWoundReactions(CompatRegistrar registrar) {
        Reaction bonescaller = new Reaction("BonescallerKoghdaSushchnostRaniena", Arguments.POSITION, DEPLETION);
        Reaction supreme = new Reaction("BonecallerSupRan", Arguments.POSITION, DEPLETION);
        Reaction clown = new Reaction("ZombieClownPriRanieniiSushchnosti", Arguments.BODY, "stimulatingsurge");
        Reaction door = new Reaction("ZombieswithDoorKoghdaSushchnostRaniena", Arguments.POSITION_AND_SOURCE,
                "minecraft:resistance");
        Reaction thrasher = new Reaction("SheldBloc", Arguments.POSITION_AND_SOURCE, "minecraft:resistance");
        for (String suffix : List.of("", "_not_despawn")) {
            reaction(registrar, "bonescaller" + suffix, 160, bonescaller);
            reaction(registrar, "supreme_bonescaller" + suffix, 240, supreme);
            reaction(registrar, "zombie_clown" + suffix, 400, clown);
            reaction(registrar, "door_knight" + suffix, 20, door);
            reaction(registrar, "skeleton_thrasher" + suffix, 20, thrasher);
        }
        reaction(registrar, "supreme_bonescaller_stage_2", 260,
                new Reaction("Bonecall", Arguments.POSITION, DEPLETION));
        reaction(registrar, "spirit_guide", 260, new Reaction("SpiritGudSpro", Arguments.POSITION, DEPLETION));
        reaction(registrar, "sir_pumpkinhead", 200, new Reaction("SerPumpkinheadPi", Arguments.POSITION, DEPLETION));
        reaction(registrar, "sir_pumpkinhead_without_horse", 200,
                new Reaction("SerPumpkinheadWTel", Arguments.POSITION, DEPLETION));
        // Без ефекту-перезарядки: спрацювання видно з самого переміщення.
        reaction(registrar, "pumpkinhead", 20, new Reaction("PumpkinheadTel", Arguments.POSITION));
        reaction(registrar, "lord_pumpkinhead", 140,
                new Reaction("LordPumpkinheadPriRanieniiSushchnosti", Arguments.POSITION, BLOCK_BREAK));
        reaction(registrar, "lord_pumpkinhead_withouta_horse", 120,
                new Reaction("LordPumpkinheadhit", Arguments.POSITION, BLOCK_BREAK));
        reaction(registrar, "lord_pumpkinhead_head", 40,
                new Reaction("LordPumpkinheadHeadhit", Arguments.POSITION, BLOCK_BREAK));
        reaction(registrar, "dire_hound_leader", 140,
                new Reaction("DireHoundLeadercall", Arguments.HEIGHT, BLOCK_BREAK));
        reaction(registrar, "mother_spider", 100, new Reaction("MotherSpiderSummon", Arguments.HEIGHT, BLOCK_BREAK));
        reaction(registrar, "swarmer", 80,
                new Reaction("SwarmerPriRanieniiSushchnosti", Arguments.POSITION, BLOCK_BREAK));
        reaction(registrar, "skeleton_demoman", 80,
                new Reaction("SkeletonBombKoghdaSushchnostRaniena", Arguments.POSITION, "detonation"));
        // Сплеск на 50-му тіку, далі 260 тіків перезарядки.
        reaction(registrar, "lifestealer_true_form", 310, new Reaction("LifestealerTrueFormPriRanieniiSushchnosti",
                Arguments.POSITION_AND_SOURCE, "dark_splash"));
        // Перше натискання кличе мертвих, друге (поки магія виснажена) оглушує: чергу веде сама процедура.
        reaction(registrar, "missioner", 20,
                new Reaction("MissionerPriRanieniiSushchnosti", Arguments.POSITION, DEPLETION, "stunning_strike"));
        reaction(registrar, "missionary_raider", 20,
                new Reaction("MissionaryRaiderHit", Arguments.POSITION, DEPLETION, "stunning_strike"));

        Reaction storm = new Reaction("KrampusPriRanieniiSushchnosti", Arguments.POSITION_AND_SOURCE, "snow_storm");
        // Після бурі мод відлічує п'ять отриманих ударів; натискання не повинні скорочувати цей відлік.
        registrar.ability("krampus", 800, 16.0D,
                ctx -> ctx.host().getPersistentData().getDouble("icyfury") == 0.0D && react(ctx, storm));
    }

    private static void reaction(CompatRegistrar registrar, String entity, int cooldown, Reaction reaction) {
        registrar.ability(entity, cooldown, 16.0D, ctx -> react(ctx, reaction));
    }

    /** false, якщо умови мода не виконано або його перезарядка ще триває. */
    private static boolean react(AbilityContext ctx, Reaction reaction) {
        LivingEntity host = ctx.host();
        Vec3 from = host.position();
        List<MobEffect> waiting = List.of(reaction.markers()).stream().map(BornInChaosAbilities::effect)
                .filter(marker -> marker != null && !host.hasEffect(marker)).toList();
        if (reaction.markers().length > 0 && waiting.isEmpty()) {
            return false;
        }
        List<Mob> summoned = BornInChaosMinions.collect(() -> run(reaction, host));
        boolean moved = host.position().distanceToSqr(from) > 1.0D;
        if (moved) {
            carryPlayer(ctx, from);
        }
        if (ctx.target() != null && ctx.target().isAlive()) {
            summoned.forEach(mob -> mob.setTarget(ctx.target()));
        }
        return reaction.markers().length == 0 ? moved : waiting.stream().anyMatch(host::hasEffect);
    }

    private static void run(Reaction reaction, LivingEntity host) {
        String procedure = PACKAGE + "procedures." + reaction.procedure() + "Procedure";
        double x = host.getX();
        double y = host.getY();
        double z = host.getZ();
        switch (reaction.arguments()) {
            case POSITION -> CompatReflection.callStatic(procedure, "execute", host.level(), x, y, z, host);
            // Нападник потрібен процедурі лише для перевірки, чи то гравець або моб; гравця вона б ще й покарала.
            case POSITION_AND_SOURCE ->
                    CompatReflection.callStatic(procedure, "execute", host.level(), x, y, z, host, host);
            case HEIGHT -> CompatReflection.callStatic(procedure, "execute", host.level(), y, host);
            case BODY -> CompatReflection.callStatic(procedure, "execute", host);
        }
    }

    /** Мод переносить лише моба, а тілом керує гравець; у стіну, куди мод інколи влучає, не пускаємо. */
    private static void carryPlayer(AbilityContext ctx, Vec3 from) {
        LivingEntity host = ctx.host();
        ServerPlayer player = ctx.player();
        Vec3 to = from;
        for (int lift = 0; lift <= 3; lift++) {
            Vec3 spot = host.position().add(0.0D, lift, 0.0D);
            AABB box = host.getDimensions(host.getPose()).makeBoundingBox(spot);
            if (host.level().noCollision(host, box) && host.level().getWorldBorder().isWithinBounds(box)) {
                to = spot;
                break;
            }
        }
        host.teleportTo(to.x, to.y, to.z);
        host.fallDistance = 0.0F;
        if (PossessionManager.getBeta16PlayerBodyHost(player) == host) {
            if (player.connection != null) {
                player.connection.teleport(to.x, to.y, to.z, player.getYRot(), player.getXRot());
            } else {
                player.absMoveTo(to.x, to.y, to.z, player.getYRot(), player.getXRot());
            }
            player.fallDistance = 0.0F;
            PossessionManager.syncBeta16HostToPlayer(player, host);
        }
    }

    // ---------------------------------------------------------------- решта

    /** Розпад на дві копії, як від удару: гравець переходить в одну, друга стає його союзницею. */
    private static boolean split(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        BornInChaosForms.begin(host);
        try {
            run(new Reaction("PhantomCreeperKoghdaSushchnostRaniena", Arguments.POSITION_AND_SOURCE), host);
        } finally {
            BornInChaosForms.end(host);
        }
        return host.isRemoved();
    }

    /** Стрибок із власної цілі ШІ моба: ціль за 2-4 блоки, тіло на землі. */
    private static boolean leap(AbilityContext ctx) {
        if (ctx.target() == null || !(ctx.host() instanceof Mob mob)) {
            return false;
        }
        LeapAtTargetGoal goal = mob.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal)
                .filter(LeapAtTargetGoal.class::isInstance).map(LeapAtTargetGoal.class::cast).findFirst().orElse(null);
        if (goal == null) {
            return false;
        }
        PossessionManager.holdTarget(mob, ctx.target(), 20);
        // canUse ще й кидає жереб; натискання замінює лише його, решту умов перевіряє ціль.
        boolean ready = false;
        for (int attempt = 0; attempt < 40 && !ready; attempt++) {
            ready = goal.canUse();
        }
        if (!ready) {
            return false;
        }
        goal.start();
        ServerPlayer player = ctx.player();
        if (PossessionManager.getBeta16PlayerBodyHost(player) == mob) {
            player.setDeltaMovement(mob.getDeltaMovement());
            player.hasImpulse = true;
            if (player.connection != null) {
                player.connection.send(new ClientboundSetEntityMotionPacket(player));
            }
        }
        return true;
    }

    /** Удар викрадача життя: мод знімає з нього личину, і гравець лишається вже у справжній формі. */
    private static boolean reveal(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        BornInChaosForms.begin(host);
        try {
            host.doHurtTarget(target);
        } finally {
            BornInChaosForms.end(host);
        }
        LivingEntity form = PossessionManager.findPossessedHost(ctx.player());
        if (form != null && form != host) {
            PossessionManager.markProvokedByPossessedHost(form, target);
        }
        return true;
    }

    /** Розкладеному зомбі мод підсаджує мух ціною самої мухи; тут тіло гравця лишається. */
    private static boolean infest(AbilityContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null) {
            return false;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (!type.equals(id("decaying_zombie")) && !type.equals(id("decaying_zombie_not_despawn"))) {
            return ctx.host().doHurtTarget(target);
        }
        MobEffect flies = effect("infestationof_flies");
        if (!anonymousHit(ctx, target)) {
            return false;
        }
        if (flies != null) {
            target.addEffect(new MobEffectInstance(flies, 400), ctx.host());
        }
        return true;
    }

    /**
     * Удар без винуватця в джерелі шкоди: обробники мода знищують духа хаосу й трупну муху, щойно
     * DamageSource#getEntity повертає саме їх, і гравець утратив би тіло.
     */
    private static boolean anonymousHit(AbilityContext ctx, LivingEntity victim) {
        LivingEntity host = ctx.host();
        DamageSource source = new DamageSource(host.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamageTypes.MOB_ATTACK), host, null);
        if (victim.isInvulnerableTo(source)) {
            return false;
        }
        // Джерело безіменне, тож помсту й авторство вбивства записуємо самі.
        victim.setLastHurtByMob(host);
        boolean hurt = victim.hurt(source, (float) host.getAttributeValue(Attributes.ATTACK_DAMAGE));
        PossessionManager.markProvokedByPossessedHost(host, victim);
        return hurt;
    }

    // ---------------------------------------------------------------- захист гравця у тілі

    /** Аури мода діють на всіх гравців довкола, зокрема на того, хто сидить у самому тілі. */
    private static void spareFromEffects(MobEffectEvent.Applicable event) {
        MobEffectInstance effect = event.getEffectInstance();
        if (effect == null) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            LivingEntity host = PossessionManager.isPossessing(player) ? PossessionManager.findPossessedHost(player) : null;
            boolean harmful = !effect.getEffect().isBeneficial() && BuiltInRegistries.MOB_EFFECT.getResourceKey(effect.getEffect())
                    .filter(key -> key.location().getNamespace().equals(MOD_ID)).isPresent();
            if (host != null && (harmful || effect.getEffect() == MobEffects.WITHER && is(host, "nightmare_stalker"))) {
                event.setResult(Event.Result.DENY);
            }
        } else if (is(event.getEntity(), "missionary_raider") && effect.getDuration() == 40
                && id("stun").equals(BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect())) && PossessionManager.getPossessorId(event.getEntity()) != null) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Захист PvP, команд і прикликаних для шкоди від імені тіла; удар рейдера об землю не ранить його самого. */
    private static void filterDamage(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) {
            return;
        }
        DamageSource source = event.getSource();
        // Мод виключає з власного оглушливого удару місіонера, але забув рейдера з тією самою процедурою.
        if (source.getEntity() == null && source.is(DamageTypes.GENERIC) && event.getAmount() == 9.0F
                && is(victim, "missionary_raider") && PossessionManager.getPossessorId(victim) != null) {
            event.setCanceled(true);
            return;
        }
        if (!(source.getEntity() instanceof Mob host) || host == victim
                || !MOD_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getNamespace())
                || PossessionManager.getPossessorId(host) == null) {
            return;
        }
        ServerPlayer player = PossessionManager.getActivePossessor(level, PossessionManager.getPossessorId(host));
        if (player == null || PossessionManager.findPossessedHost(player) != host) {
            return;
        }
        if (PossessionAbilityManager.canAffect(player, host, victim)) {
            PossessionManager.markProvokedByPossessedHost(host, victim);
        } else {
            event.setCanceled(true);
        }
    }

    /** Снаряд вилітає з тіла, де стоїть і сам гравець. */
    private static void passOwnPlayer(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer player
                && event.getProjectile().getOwner() instanceof LivingEntity host
                && MOD_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()).getNamespace())
                && PossessionManager.findPossessedHost(player) == host) {
            event.setCanceled(true);
        }
    }

    private static boolean is(LivingEntity entity, String path) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).equals(id(path));
    }

    @Nullable
    private static MobEffect effect(String path) {
        return BuiltInRegistries.MOB_EFFECT.getOptional(path.contains(":") ? new ResourceLocation(path) : id(path))
                .orElse(null);
    }

    static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
