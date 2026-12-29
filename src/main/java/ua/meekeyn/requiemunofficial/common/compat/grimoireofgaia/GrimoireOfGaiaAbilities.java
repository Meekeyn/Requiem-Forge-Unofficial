package ua.meekeyn.requiemunofficial.common.compat.grimoireofgaia;

import ua.meekeyn.requiemunofficial.common.compat.CompatRules;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.compat.CompatRegistrar;
import ua.meekeyn.requiemunofficial.common.possession.AbilityEffects;
import ua.meekeyn.requiemunofficial.common.possession.AbilityTasks;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

/**
 * Здібності мобів Grimoire of Gaia (grimoireofgaia). Викликається, лише якщо мод встановлено.
 *
 * <p>Клавіша запускає атаку самого моба: його performRangedAttack, його ціль ШІ або його метод. Дозвіл, дальність
 * і паузу беремо з цілей ШІ в goalSelector: мод сам прибирає звідти стрільбу, коли моб поранений чи без зброї.
 * Те, що мод робить сам у aiStep чи hurt (лють і прикликання за малого здоров'я, лікування, аури), працює в
 * одержимому тілі й без клавіші, тому окремої здібності не має.
 */
public final class GrimoireOfGaiaAbilities {

    private static final String MOD_ID = "grimoireofgaia";
    private static final String NEXT_SHOT = "RequiemGaiaNextShot";
    private static final int HOLD_TICKS = 20;
    /** Стільки RangedBowAttackGoal натягує лук. */
    private static final int BOW_DRAW_TICKS = 20;
    /** Пауза LookForPlayerGoal перед телепортом до далекої цілі. */
    private static final int TELEPORT_DELAY = 30;
    /** Менша відстань до точки прицілу дала б випадковий напрямок через розкид мода. */
    private static final double MIN_AIM_DISTANCE = 4.0D;
    private static final double STAND_HEIGHT = 1.975D;
    /** На скільки вище ніг цілі летять кулі: вони цілять у середину, але з'являються на пів блока вище. */
    private static final double MAGIC_AIM = STAND_HEIGHT * 0.5D + 0.5D;
    /** Стріли цілять у третину зросту, зілля й бомби — на 1.1 нижче очей. */
    private static final double THROWN_AIM = 0.67D;
    /** Кидають зілля отрути; самі тіла до неї несприйнятливі, а гравець усередині — ні. */
    private static final Set<String> POTION_THROWERS = Set.of("shaman", "witch");
    /** Аури тіл, які в моді діють і на гравця поруч, і (дехто) на самого моба. */
    private static final Map<String, Holder<MobEffect>> OWN_AURAS = Map.of(
            "mandragora", MobEffects.CONFUSION,
            "mimic", MobEffects.HUNGER,
            "wither_cow", MobEffects.MOVEMENT_SLOWDOWN,
            "gelatinous_slime", MobEffects.MOVEMENT_SLOWDOWN);

    @Nullable
    private static volatile Map<EntityType<?>, Consumer<Mob>> tickGuards;

    private GrimoireOfGaiaAbilities() {
    }

    public static void register(CompatRegistrar registrar) {
        for (String caster : List.of("ant_salvager", "anubis", "arachne", "behender", "cecaelia", "flesh_lich",
                "nine_tails", "orc")) {
            registrar.ability(caster, 20, 15.0D, ctx -> rangedAttack(ctx, MAGIC_AIM));
        }
        // Щойно народженій бджолі мод стрільбу ще не ввімкнув: він робить це лише після завантаження чи зміни бою.
        registrar.ability("bee", 20, 15.0D, ctx -> {
            if (activeGoal(ctx.host(), RangedAttackGoal.class) == null) {
                CompatReflection.call(ctx.host(), "setCombatTask");
            }
            return rangedAttack(ctx, MAGIC_AIM);
        });
        registrar.ability("wizard_harpy", 20, 15.0D, ctx -> holdsSpellBook(ctx.host()) && rangedAttack(ctx, MAGIC_AIM));
        registrar.ability("goblin", 20, 15.0D, ctx -> rangedAttack(ctx, THROWN_AIM));
        registrar.ability("shaman", 60, 15.0D, ctx -> rangedAttack(ctx, THROWN_AIM));
        // П'ючи зілля, відьма не кидає: performRangedAttack тоді мовчки нічого не робить.
        registrar.ability("witch", 60, 10.0D, GrimoireOfGaiaAbilities::witchThrow);
        for (String archer : List.of("centaur", "dwarf", "goblin_feral", "hunter", "kobold", "minotaurus", "siren")) {
            registrar.ability(archer, 40, 15.0D, GrimoireOfGaiaAbilities::bowAttack);
        }
        for (String leaper : List.of("gryphon", "harpy", "toad", "werecat")) {
            registrar.ability(leaper, 10, 4.0D, GrimoireOfGaiaAbilities::leapAtTarget);
        }
        registrar.ability("banshee", 20, 40.0D, GrimoireOfGaiaAbilities::bansheeCharge);
        registrar.ability("deathword", 60, 16.0D, GrimoireOfGaiaAbilities::deathwordSummon);
        registrar.ability("ender_dragon_girl", TELEPORT_DELAY, 40.0D, GrimoireOfGaiaAbilities::teleportTowards);
        registrar.ability("ender_eye", TELEPORT_DELAY, 40.0D, GrimoireOfGaiaAbilities::teleportTowards);
        // Creep.doHurtTarget порожній: іншої атаки, крім вибуху, він не має (так само в Requiem діє кріпер).
        registrar.attack("creep", 10, 4.5D, GrimoireOfGaiaAbilities::toggleFuse);
        registrar.ability("creep", 10, 16.0D, GrimoireOfGaiaAbilities::toggleFuse);

        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, GrimoireOfGaiaAbilities::onEntityTick);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Applicable.class, GrimoireOfGaiaAbilities::onEffectApplicable);
    }

    // ---------------------------------------------------------------- стрільба

    /** Один постріл RangedAttackGoal: та сама сила за відстанню і та сама пауза після нього. */
    private static boolean rangedAttack(AbilityContext ctx, double aimHeight) {
        LivingEntity host = ctx.host();
        RangedAttackGoal goal = activeGoal(host, RangedAttackGoal.class);
        if (goal == null || !readyToShoot(host)
                || !(CompatReflection.field(goal, "attackRadius") instanceof Float radius)
                || !(CompatReflection.field(goal, "attackIntervalMin") instanceof Integer min)
                || !(CompatReflection.field(goal, "attackIntervalMax") instanceof Integer max)) {
            return false;
        }
        LivingEntity target = ctx.target() != null && host.distanceTo(ctx.target()) <= radius ? ctx.target() : null;
        LivingEntity aim = target != null ? target : aimPoint(ctx, radius, aimHeight);
        float distance = Math.min(1.0F, host.distanceTo(aim) / radius);
        if (!perform(host, target, aim, Mth.clamp(distance, 0.1F, 1.0F))) {
            return false;
        }
        pause(host, Mth.floor(distance * (max - min) + min));
        return true;
    }

    /** RangedBowAttackGoal: лук у руках, секунда натягу, постріл у того, на кого гравець дивиться в цю мить. */
    private static boolean bowAttack(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        RangedBowAttackGoal<?> goal = activeGoal(host, RangedBowAttackGoal.class);
        if (goal == null || !holdsBow(host) || !readyToShoot(host)
                || !(CompatReflection.field(goal, "attackIntervalMin") instanceof Integer interval)
                || !(CompatReflection.field(goal, "attackRadiusSqr") instanceof Float radiusSqr)
                || !(host instanceof Mob mob)) {
            return false;
        }
        double radius = Math.sqrt(radiusSqr);
        // Поза стрільця в моделях мода залежить саме від цього прапорця.
        mob.setAggressive(true);
        AbilityTasks.whilePossessed(ctx, BOW_DRAW_TICKS + 1, 1, elapsed -> {
            if (!holdsBow(host)) {
                return false;
            }
            if (elapsed == BOW_DRAW_TICKS) {
                LivingEntity target = PossessionManager.findAttackTarget(ctx.player(), host, radius);
                if (target != null && (!ctx.canAffect(target) || !host.hasLineOfSight(target))) {
                    target = null;
                }
                LivingEntity aim = target != null ? target : aimPoint(ctx, radius, THROWN_AIM);
                perform(host, target, aim, BowItem.getPowerForTime(BOW_DRAW_TICKS));
                pause(host, interval);
            }
            return true;
        }, () -> mob.setAggressive(false));
        return true;
    }

    private static boolean perform(LivingEntity host, @Nullable LivingEntity target, LivingEntity aim, float power) {
        if (!(host instanceof RangedAttackMob ranged)) {
            return false;
        }
        if (target != null) {
            PossessionManager.holdTarget(host, target, HOLD_TICKS);
        }
        ranged.performRangedAttack(aim, power);
        if (target != null) {
            PossessionManager.markProvokedByPossessedHost(host, target);
        }
        return true;
    }

    /**
     * Мод стріляє лише в істоту, тож без цілі даємо йому стійку, якої немає у світі, у точці, куди дивиться
     * гравець.
     */
    private static LivingEntity aimPoint(AbilityContext ctx, double range, double aimHeight) {
        LivingEntity host = ctx.host();
        Vec3 eye = host.getEyePosition();
        Vec3 look = ctx.player().getLookAngle();
        BlockHitResult wall = host.level().clip(new ClipContext(eye, eye.add(look.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, host));
        double distance = wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(eye);
        Vec3 point = eye.add(look.scale(Math.max(MIN_AIM_DISTANCE, distance)));
        return new ArmorStand(host.level(), point.x, point.y - aimHeight, point.z);
    }

    private static boolean readyToShoot(LivingEntity host) {
        return host.getPersistentData().getLong(NEXT_SHOT) <= host.level().getGameTime();
    }

    private static void pause(LivingEntity host, int ticks) {
        host.getPersistentData().putLong(NEXT_SHOT, host.level().getGameTime() + ticks);
    }

    private static boolean holdsBow(LivingEntity host) {
        return host.isHolding(stack -> stack.getItem() instanceof BowItem);
    }

    /** Мод перевіряє книгу лише під час появи гарпії, а з іншим предметом стріляє нічим; книга підсилень теж не стріляє. */
    private static boolean holdsSpellBook(LivingEntity host) {
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(host.getOffhandItem().getItem());
        return item.getNamespace().equals(MOD_ID) && item.getPath().startsWith("weapon_book")
                && !item.getPath().equals("weapon_book_buff");
    }

    /** Ціль ШІ, яку мод зараз дозволяє мобові. */
    @Nullable
    private static <T extends Goal> T activeGoal(LivingEntity host, Class<T> type) {
        if (host instanceof Mob mob) {
            for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
                if (type.isInstance(wrapped.getGoal())) {
                    return type.cast(wrapped.getGoal());
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- рух

    /** LeapAtTargetGoal моба: із землі, коли до цілі 2–4 блоки. */
    private static boolean leapAtTarget(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LeapAtTargetGoal goal = activeGoal(host, LeapAtTargetGoal.class);
        if (goal == null || ctx.target() == null || host.isPassenger()) {
            return false;
        }
        PossessionManager.holdTarget(host, ctx.target(), HOLD_TICKS);
        // Окрім умов, canUse кидає кубик, щоб моб не стрибав щотіку; гравець уже вирішив стрибнути.
        for (int attempt = 0; attempt < 40; attempt++) {
            if (goal.canUse()) {
                goal.start();
                setMotion(ctx, host.getDeltaMovement());
                return true;
            }
        }
        return false;
    }

    /** BansheeChargeAttackGoal разом із BansheeMoveControl: розгін до очей цілі й один удар при дотику. */
    private static boolean bansheeCharge(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || host.isPassenger() || CompatRules.blocks(host.distanceToSqr(target) <= 4.0D)
                || Boolean.TRUE.equals(CompatReflection.get(host, "isCharging"))
                || !CompatReflection.call(host, "setIsCharging", true)) {
            return false;
        }
        host.playSound(SoundEvents.VEX_CHARGE, 1.0F, 1.0F);
        Vec3[] wanted = {target.getEyePosition()};
        Vec3[] motion = {host.getDeltaMovement()};
        int limit = 40 + Mth.ceil(host.distanceTo(target) * 2.0F);
        AbilityTasks.whilePossessed(ctx, limit, 1, elapsed -> {
            if (!AbilityEffects.targetValid(ctx)) {
                return false;
            }
            if (host.getBoundingBox().intersects(target.getBoundingBox())) {
                mobHit(host, target);
                return false;
            }
            if (host.distanceToSqr(target) < 9.0D) {
                wanted[0] = target.getEyePosition();
            }
            Vec3 path = wanted[0].subtract(host.position());
            double distance = path.length();
            if (distance < host.getBoundingBox().getSize()) {
                setMotion(ctx, motion[0].scale(0.5D));
                return false;
            }
            // Опір повітря, який гальмує самого моба, і прискорення його MoveControl.
            motion[0] = motion[0].multiply(0.91D, 0.98D, 0.91D).add(path.scale(0.05D / distance));
            setMotion(ctx, motion[0]);
            return true;
        }, () -> CompatReflection.call(host, "setIsCharging", false));
        return true;
    }

    /** Телепорт ендерських мобів до цілі, що далі 16 блоків. */
    private static boolean teleportTowards(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        LivingEntity target = ctx.target();
        if (target == null || host.isPassenger() || CompatRules.blocks(host.distanceToSqr(target) <= 256.0D)
                || host.distanceTo(target) > host.getAttributeValue(Attributes.FOLLOW_RANGE)) {
            return false;
        }
        // Невдалу спробу мод повторює щотіку, доки не знайде місця.
        for (int attempt = 0; attempt < 20; attempt++) {
            if (Boolean.TRUE.equals(CompatReflection.get(host, "teleportTowards", target))) {
                bringPlayer(ctx);
                return true;
            }
        }
        return false;
    }

    /** Мод переносить лише тіло, а воно щотіку повертається до гравця, тож гравець іде слідом. */
    private static void bringPlayer(AbilityContext ctx) {
        ServerPlayer player = ctx.player();
        Vec3 place = ctx.host().position();
        if (player.connection != null) {
            player.connection.teleport(place.x, place.y, place.z, player.getYRot(), player.getXRot());
        } else {
            player.absMoveTo(place.x, place.y, place.z, player.getYRot(), player.getXRot());
        }
        player.fallDistance = 0.0F;
        PossessionManager.syncBeta16HostToPlayer(player, ctx.host());
    }

    /** Одержимим тілом рухає гравець, тож швидкість треба задати йому. */
    private static void setMotion(AbilityContext ctx, Vec3 motion) {
        ServerPlayer player = ctx.player();
        ctx.host().setDeltaMovement(motion);
        player.setDeltaMovement(motion);
        player.hasImpulse = true;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    // ---------------------------------------------------------------- інше

    /**
     * Прикликання з Deathword.aiStep: випадковий моб, щонайбільше чотири за життя. Там його запускає гравець
     * поруч, тобто сам власник тіла, тому лічильник aiStep зупинено (див. tickGuards), а запускає клавіша.
     */
    private static boolean deathwordSummon(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        if (host.level().getDifficulty() == Difficulty.PEACEFUL
                || !Boolean.TRUE.equals(CompatReflection.field(host, "canSpawn"))
                || !(CompatReflection.field(host, "spawnLimit") instanceof Integer used) || used > 3) {
            return false;
        }
        host.level().broadcastEntityEvent(host, (byte) 9);
        int kind = host.getRandom().nextInt(4);
        // Кріпера мод прикликає лише там, де mobGriefing вимкнено.
        if (!CompatReflection.call(host, "setSpawn", kind == 0 && AbilityEffects.canGrief(host) ? 1 : kind)) {
            return false;
        }
        CompatReflection.setField(host, "spawnLimit", used + 1);
        return true;
    }

    /** Гніт кріпа: повторне натискання гасить, інакше через 30 тіків вибух і загибель тіла. */
    private static boolean toggleFuse(AbilityContext ctx) {
        LivingEntity host = ctx.host();
        boolean burning = CompatReflection.get(host, "getSwellDir") instanceof Integer direction && direction > 0;
        // Невидимий кріп гніту не рахує.
        host.setInvisible(false);
        return CompatReflection.call(host, "setSwellDir", burning ? -1 : 1);
    }

    private static void mobHit(LivingEntity host, LivingEntity victim) {
        if (host instanceof Mob mob) {
            PossessionManager.holdTarget(host, victim, HOLD_TICKS);
            mob.doHurtTarget(victim);
            PossessionManager.markProvokedByPossessedHost(host, victim);
        }
    }

    // ---------------------------------------------------------------- власна поведінка мода проти гравця в тілі

    /**
     * Моби Gaia реагують на гравця поруч, а той, хто в тілі, завжди поруч: ховаються, телепортуються, міняють
     * зброю. Обидві сторони: aiStep мода робить це й на клієнті.
     */
    private static void onEntityTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Mob mob) {
            Consumer<Mob> guard = tickGuards().get(mob.getType());
            if (guard != null && isPossessed(mob)) {
                guard.accept(mob);
            }
        }
    }

    private static Map<EntityType<?>, Consumer<Mob>> tickGuards() {
        Map<EntityType<?>, Consumer<Mob>> guards = tickGuards;
        if (guards == null) {
            guards = new HashMap<>();
            putGuard(guards, "ant_salvager", GrimoireOfGaiaAbilities::keepSalvagerAlive);
            putGuard(guards, "behender", mob -> CompatReflection.setField(mob, "teleportTimer", 0));
            putGuard(guards, "deathword", mob -> CompatReflection.setField(mob, "spawnTimer", 0));
            putGuard(guards, "valkyrie", mob -> CompatReflection.setField(mob, "aggression", 0));
            for (String switcher : List.of("bee", "cecaelia", "hunter", "kobold", "siren")) {
                putGuard(guards, switcher, GrimoireOfGaiaAbilities::keepRanged);
            }
            tickGuards = guards;
        }
        return guards;
    }

    private static void putGuard(Map<EntityType<?>, Consumer<Mob>> guards, String path, Consumer<Mob> guard) {
        BuiltInRegistries.ENTITY_TYPE.getOptional(gaia(path)).ifPresent(type -> guards.put(type, guard));
    }

    /**
     * Ці моби переходять на ближній бій, коли поруч гравець. Власник тіла не рахується; якщо перехід стався ще
     * до вселення (гравець підійшов упритул), повертаємо дальній бій.
     */
    private static void keepRanged(Mob mob) {
        CompatReflection.setField(mob, "timer", 0);
        if (!mob.level().isClientSide && CompatReflection.field(mob, "switchEquip") instanceof Integer mode && mode == 1) {
            CompatReflection.call(mob, "setGoals", 0);
            CompatReflection.setField(mob, "switchEquip", 0);
            returnRangedWeapon(mob);
        }
    }

    /** Замість кинджала, який моб щойно дістав, повертає лук (цецелії — порожню руку), як це робить aiStep мода. */
    private static void returnRangedWeapon(Mob mob) {
        UUID possessor = PossessionManager.getPossessorId(mob);
        // Речі тіла тримає гравець, а рука тіла лише їх повторює, тому міняємо в нього.
        Player player = possessor == null ? null : mob.level().getPlayerByUUID(possessor);
        if (player == null || !BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).equals(gaia("metal_dagger"))) {
            return;
        }
        boolean archer = activeGoal(mob, RangedBowAttackGoal.class) != null;
        player.setItemInHand(InteractionHand.MAIN_HAND, archer ? new ItemStack(Items.BOW) : ItemStack.EMPTY);
    }

    /** Метання не чекає на зілля в руці: під час нього мод нічого не кидає, тож прапорець знімається на мить. */
    private static boolean witchThrow(AbilityContext ctx) {
        boolean holding = Boolean.TRUE.equals(CompatReflection.get(ctx.host(), "isDrinkingPotion"));
        if (holding) {
            CompatReflection.call(ctx.host(), "setUsingItem", false);
        }
        boolean thrown = rangedAttack(ctx, THROWN_AIM);
        if (holding) {
            CompatReflection.call(ctx.host(), "setUsingItem", true);
        }
        return thrown;
    }

    /**
     * AntSalvager.aiStep видаляє мурашку, щойно вона в повітрі після 40 тіків життя, а кожні 60 тіків дозволяє
     * сховатися (невразливість), якщо поруч гравець.
     */
    private static void keepSalvagerAlive(Mob mob) {
        if (mob.tickCount > 40 && (!mob.onGround() || mob.tickCount % 60 == 0)) {
            mob.tickCount = 1;
        }
        CompatReflection.setField(mob, "canHide", false);
        if (!mob.level().isClientSide && Boolean.TRUE.equals(CompatReflection.get(mob, "isHiding"))) {
            CompatReflection.call(mob, "setGoals", 0);
            CompatReflection.call(mob, "setHiding", false);
            mob.removeEffect(MobEffects.INVISIBILITY);
        }
    }

    /** Аури накладають ефекти з ambient = true; удари й зілля цього не роблять. Тіла, що кидають отруту, самі від неї захищені. */
    private static void onEffectApplicable(MobEffectEvent.Applicable event) {
        MobEffectInstance effect = event.getEffectInstance();
        LivingEntity entity = event.getEntity();
        if (effect == null || entity.level().isClientSide) {
            return;
        }
        LivingEntity host = entity instanceof ServerPlayer player ? PossessionManager.findPossessedHost(player)
                : PossessionManager.getPossessorId(entity) != null ? entity : null;
        if (host == null) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
        if (!id.getNamespace().equals(MOD_ID)) {
            return;
        }
        Holder<MobEffect> aura = effect.isAmbient() ? OWN_AURAS.get(id.getPath()) : null;
        boolean ownPoison = entity != host && effect.is(MobEffects.POISON) && POTION_THROWERS.contains(id.getPath());
        if (ownPoison || aura != null && effect.is(aura)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    private static boolean isPossessed(Mob mob) {
        return mob.level().isClientSide
                ? mob.level().players().stream().anyMatch(player -> PossessionManager.isBeta16HostForPlayer(player, mob))
                : PossessionManager.getPossessorId(mob) != null;
    }

    private static ResourceLocation gaia(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
