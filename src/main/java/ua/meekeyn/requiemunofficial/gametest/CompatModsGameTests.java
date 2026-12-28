package ua.meekeyn.requiemunofficial.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.PlayerSoulState;
import ua.meekeyn.requiemunofficial.api.RequiemApi;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.entity.PlayerShellEntity;
import ua.meekeyn.requiemunofficial.common.network.PossessionActionPacket;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.soul.EntitySoulManager;
import ua.meekeyn.requiemunofficial.common.util.ModTags;

/**
 * Перевірка здібностей на справжніх модах: gradlew runGameTestServer -PcompatMods. Вселяється в кожного дозволеного
 * моба сумісних модів, натискає обидві клавіші без цілі та з ціллю і пише звіт у build/compat-report.
 *
 * <p>Шаблон minecraft: тут навмисний: звичайний запуск вмикає лише простір імен мода, тож цей тест не реєструється.
 */
@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public final class CompatModsGameTests {

    private static final List<String> MODS = List.of(
            "born_in_chaos_v1", "mowziesmobs", "iceandfire", "grimoireofgaia", "hmag", "alexsmobs");
    /** Здібності, що змінюють лише стан самого тіла: який метод його показує. */
    /** Метод мода або, з #, його поле. */
    private static final Map<String, String> STATES = Map.of("mowziesmobs:foliaath", "getActivateTarget",
            "alexsmobs:maned_wolf", "getShakingTime", "iceandfire:siren", "isSinging",
            "alexsmobs:hummingbird", "getCropsPollinated", "alexsmobs:tasmanian_devil", "#scareMobsTime",
            "alexsmobs:mimic_octopus", "getMimickedBlock");
    private static final int RADIUS = 24;
    private static final int HEIGHT = 20;
    /** Стільки тіків тіло звикає до арени (вода, політ, предмет у руці) перед натисканням. */
    private static final int SETTLE = 6;
    private static final Setup PLAIN = new Setup();
    /** Умови, без яких мод не дає своїм мобам скористатися здібністю. */
    private static final Map<String, Setup> SETUPS = setups();

    @GameTest(templateNamespace = "minecraft", template = "igloo/top", batch = "compat_mods",
            timeoutTicks = 10_000_000)
    public static void possessEveryModdedMob(GameTestHelper helper) {
        String report = System.getProperty("requiem.compatReport");
        if (report == null || MODS.stream().noneMatch(ModList.get()::isLoaded)) {
            helper.succeed();
            return;
        }
        new Run(helper, Path.of(report), System.getProperty("requiem.compatFilter", "")).start();
    }

    /** Обставини випробування одного моба. */
    private static final class Setup {
        /** Частка здоров'я під час натискань здібності. */
        private float health = 0.9F;
        /** Відстань від краю тіла до цілі для натискання «здалеку». */
        private double gap = 5.0D;
        private double attackGap = 1.0D;
        /** Глибина басейну; 0 — суша. */
        private int water;
        /** Висота тіла над підлогою. */
        private double lift;
        private boolean flying;
        private Block floor = Blocks.STONE;
        /** Блок перед тілом, на який гравець дивиться без цілі. */
        private Block block;
        private String mainHand;
        private String offHand;
        private String target = "minecraft:vindicator";
        /** Моб поруч, якого потребує здібність. */
        private String kin;
        /** Ціль уже спіймано: вона сидить на тілі. */
        private boolean prey;
        private int window;
        /** Тіки між підготовкою арени й натисканням. */
        private int settle = SETTLE;
        /** Скільки блоків за тік гравець сам веде тіло до цілі: розгони й пікірування без нього не влучають. */
        private double drive;
        private int driveAfter;
        private boolean nearBlock;
        private Consumer<Mob> tweak = mob -> {
        };
        /** Повертає тіло до стану, з якого починається кожне натискання (перезарядки в полях мода тощо). */
        private Consumer<Mob> reset = mob -> {
        };
        /** Мод вибирає спорядження випадково; моба створюємо знову, доки не трапиться потрібний. */
        private Predicate<Mob> variant = mob -> true;

        private Setup health(float value) {
            health = value;
            return this;
        }

        private Setup gap(double value) {
            gap = value;
            return this;
        }

        private Setup attackGap(double value) {
            attackGap = value;
            return this;
        }

        private Setup water(int depth, double height) {
            water = depth;
            lift = height;
            return this;
        }

        private Setup flying(double height) {
            flying = true;
            lift = height;
            return this;
        }

        private Setup floor(Block value) {
            floor = value;
            return this;
        }

        private Setup block(Block value) {
            block = value;
            return this;
        }

        private Setup hold(String item) {
            mainHand = item;
            return this;
        }

        private Setup offHand(String item) {
            offHand = item;
            return this;
        }

        private Setup target(String value) {
            target = value;
            return this;
        }

        private Setup kin(String value) {
            kin = value;
            return this;
        }

        private Setup prey() {
            prey = true;
            return this;
        }

        private Setup window(int ticks) {
            window = ticks;
            return this;
        }

        private Setup tweak(Consumer<Mob> value) {
            tweak = value;
            return this;
        }

        /** Блок упритул до тіла, а не за крок від нього. */
        private Setup nearBlock() {
            nearBlock = true;
            return this;
        }

        private Setup drive(double value, int after) {
            drive = value;
            driveAfter = after;
            return this;
        }

        private Setup reset(int ticks, Consumer<Mob> value) {
            settle = ticks;
            reset = value;
            return this;
        }

        private Setup variant(Predicate<Mob> value) {
            variant = value;
            return this;
        }
    }

    private static Map<String, Setup> setups() {
        Map<String, Setup> map = new HashMap<>();
        String mod = "alexsmobs:";
        map.put(mod + "anteater", new Setup().kin(mod + "leafcutter_ant"));
        map.put(mod + "bald_eagle", new Setup().flying(4.0D).drive(0.3D, 0));
        map.put(mod + "soul_vulture", new Setup().flying(4.0D).drive(0.3D, 0)
                .reset(SETTLE, mob -> CompatReflection.setField(mob, "tackleCooldown", 0)));
        map.put(mod + "bison", new Setup().gap(9.0D).window(160).drive(0.3D, 45));
        map.put(mod + "elephant", new Setup().gap(9.0D).window(130).drive(0.3D, 25)
                .reset(SETTLE, mob -> CompatReflection.setField(mob, "chargeCooldown", 0))
                .tweak(mob -> CompatReflection.call(mob, "setTusked", true)));
        map.put(mod + "bunfungus", new Setup().gap(7.0D));
        map.put(mod + "snow_leopard", new Setup().gap(6.0D));
        map.put(mod + "tiger", new Setup().gap(6.0D));
        map.put(mod + "blue_jay", new Setup().hold("minecraft:wheat_seeds"));
        map.put(mod + "maned_wolf", new Setup().hold("minecraft:apple"));
        map.put(mod + "tasmanian_devil", new Setup().hold("minecraft:rotten_flesh"));
        map.put(mod + "platypus", new Setup().hold("minecraft:redstone").water(2, 0.0D).floor(Blocks.CLAY).window(130));
        map.put(mod + "mimicube", new Setup().hold("minecraft:trident"));
        map.put(mod + "bone_serpent", new Setup().water(6, 4.5D).gap(7.0D));
        map.put(mod + "orca", new Setup().water(6, 4.5D).gap(6.0D));
        map.put(mod + "cachalot_whale", new Setup().water(12, 2.0D).gap(10.0D).window(110));
        map.put(mod + "giant_squid", new Setup().water(8, 2.0D).gap(2.0D));
        map.put(mod + "catfish", new Setup().water(4, 0.5D).gap(1.0D).target("minecraft:cod")
                .tweak(mob -> CompatReflection.call(mob, "setCatfishSize", 2)));
        map.put(mod + "crocodile", new Setup().water(4, 0.5D).prey());
        map.put(mod + "sea_bear", new Setup().water(4, 0.5D));
        map.put(mod + "shoebill", new Setup().water(1, 0.0D).window(70)
                .reset(SETTLE, mob -> CompatReflection.setField(mob, "fishingCooldown", 0)));
        map.put(mod + "hummingbird", new Setup().block(Blocks.POPPY).window(40));
        map.put(mod + "mungus", new Setup().block(Blocks.BROWN_MUSHROOM).window(230).tweak(mob -> {
            CompatReflection.call(mob, "setMushroomState", Blocks.BROWN_MUSHROOM.defaultBlockState());
            CompatReflection.call(mob, "setMushroomCount", 3);
        }));
        map.put(mod + "sunbird", new Setup().kin("minecraft:zombie"));

        mod = "born_in_chaos_v1:";
        for (String wounded : List.of("bonescaller", "bonescaller_not_despawn", "supreme_bonescaller",
                "supreme_bonescaller_not_despawn", "supreme_bonescaller_stage_2", "spirit_guide", "zombie_clown",
                "zombie_clown_not_despawn", "sir_pumpkinhead_without_horse", "missioner", "missionary_raider",
                "dire_hound_leader", "mother_spider", "krampus", "lifestealer_true_form")) {
            map.put(mod + wounded, new Setup().health(0.55F));
        }
        map.put(mod + "lord_pumpkinhead_withouta_horse", new Setup().health(0.7F));
        map.put(mod + "skeleton_demoman", new Setup().health(0.4F));
        // Викрадач життя від рани перетворився б.
        map.put(mod + "lifestealer", new Setup().health(1.0F));
        map.put(mod + "baby_spider", new Setup().gap(2.5D));

        mod = "grimoireofgaia:";
        // Мод обирає бій за предметом у руці тіла, хоч би звідки той узявся.
        for (String shooter : List.of("centaur", "hunter", "kobold", "siren", "dwarf", "goblin_feral", "minotaurus")) {
            map.put(mod + shooter, new Setup().hold("minecraft:bow"));
        }
        map.put(mod + "goblin", new Setup().hold(mod + "projectile_bomb"));
        map.put(mod + "orc", new Setup().hold(mod + "magic_staff"));
        map.put(mod + "wizard_harpy", new Setup().variant(mob -> hasGoal(mob, RangedAttackGoal.class)
                && BuiltInRegistries.ITEM.getKey(mob.getOffhandItem().getItem()).getPath().startsWith("weapon_book")));
        for (String leaper : List.of("gryphon", "harpy", "toad", "werecat")) {
            map.put(mod + leaper, new Setup().gap(2.3D));
        }
        map.put(mod + "ender_dragon_girl", new Setup().gap(19.0D));
        map.put(mod + "ender_eye", new Setup().gap(19.0D));

        mod = "hmag:";
        for (String leaper : List.of("kasha", "slime_girl", "snow_canine", "harpy", "jiangshi")) {
            map.put(mod + leaper, new Setup().gap(2.5D));
        }
        map.put(mod + "drowned_girl", new Setup().hold("minecraft:trident"));
        map.put(mod + "ogre", new Setup().floor(Blocks.DIRT).block(Blocks.DIRT).nearBlock());
        map.put(mod + "monolith", new Setup().attackGap(4.0D).window(90));
        map.put(mod + "ender_executor", new Setup().window(100));

        mod = "iceandfire:";
        map.put(mod + "deathworm", new Setup().floor(Blocks.SAND));
        map.put(mod + "troll", new Setup().gap(2.0D));
        map.put(mod + "amphithere", new Setup().gap(2.0D));
        map.put(mod + "stymphalian_bird", new Setup().flying(2.0D).attackGap(0.3D));
        map.put(mod + "hydra", new Setup().gap(7.0D).window(100));
        map.put(mod + "cockatrice", new Setup().window(90));
        map.put(mod + "sea_serpent", new Setup().water(10, 9.0D).window(110));

        mod = "mowziesmobs:";
        map.put(mod + "umvuthi", new Setup().health(0.55F).window(130));
        map.put(mod + "frostmaw", new Setup().window(120).reset(SETTLE,
                mob -> CompatReflection.setField(mob, "iceBreathCooldown", 0)));
        map.put(mod + "foliaath", new Setup().reset(40, mob -> CompatReflection.call(mob, "setActivateTarget", 30)));
        map.put(mod + "umvuthana_crane", new Setup().target(mod + "umvuthi").window(110));
        map.put(mod + "naga", new Setup().flying(5.0D));
        map.put(mod + "bluff", new Setup().flying(3.0D));
        return map;
    }

    private static boolean hasGoal(Mob mob, Class<?> type) {
        return mob.goalSelector.getAvailableGoals().stream().anyMatch(wrapped -> type.isInstance(wrapped.getGoal()));
    }

    private enum Press {
        ATTACK_FREE("attack, no target", PossessionActionPacket.Action.ATTACK, AbilityKey.ATTACK, false, 20),
        ABILITY_FREE("ability, no target", PossessionActionPacket.Action.INTERACT, AbilityKey.ABILITY, false, 80),
        ATTACK_TARGET("attack, target", PossessionActionPacket.Action.ATTACK, AbilityKey.ATTACK, true, 30),
        ABILITY_TARGET("ability, target away", PossessionActionPacket.Action.INTERACT, AbilityKey.ABILITY,
                true, 80),
        ABILITY_NEAR("ability, target close", PossessionActionPacket.Action.INTERACT, AbilityKey.ABILITY, true, 80),
        /** Без натискання: опівдні під відкритим небом тіло не має зникати, кам'яніти чи засинати. */
        NOON("noon", null, null, false, 60),
        /** Без натискання: поранене тіло лишається тілом або стає новою подобою разом із гравцем. */
        WOUNDED("wounded", null, null, true, 20);

        final String title;
        final PossessionActionPacket.Action action;
        final AbilityKey key;
        final boolean target;
        final int window;

        Press(String title, PossessionActionPacket.Action action, AbilityKey key, boolean target, int window) {
            this.title = title;
            this.action = action;
            this.key = key;
            this.target = target;
            this.window = window;
        }
    }

    private static final class Run {
        private final GameTestHelper helper;
        private final ServerLevel level;
        private final Path file;
        private final BlockPos center;
        private final List<EntityType<?>> queue = new ArrayList<>();
        private final List<String> notes = new ArrayList<>();
        private final List<String> rows = new ArrayList<>();
        private final Map<String, List<String>> problems = new TreeMap<>();
        private final Map<String, int[]> visible = new TreeMap<>();
        private final ErrorCollector errors = new ErrorCollector();
        private final Consumer<ServerTickEvent.Post> listener = event -> tick();
        private Trial trial;
        private Setup setup = PLAIN;
        private int next;
        private int warmup = 40;

        private Run(GameTestHelper helper, Path file, String filter) {
            this.helper = helper;
            this.level = helper.getLevel();
            this.file = file;
            this.center = helper.absolutePos(BlockPos.ZERO).above(30);
            Pattern pattern = Pattern.compile(filter);
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                if (!MODS.contains(id.getNamespace()) || !pattern.matcher(id.toString()).find()) {
                    continue;
                }
                if (type.is(ModTags.POSSESSABLES) && !ModTags.isPossessionBlocked(type)) {
                    queue.add(type);
                } else if (net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)) {
                    problem(type.is(ModTags.POSSESSION_BLACKLIST) ? "blocked on purpose" : "living but not listed",
                            id.toString());
                }
            }
            for (ResourceLocation id : listedIds()) {
                if (MODS.contains(id.getNamespace()) && pattern.matcher(id.toString()).find()
                        && !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                    problem(ModList.get().isLoaded(id.getNamespace()) ? "listed id does not exist"
                            : "mod not installed", id.toString());
                }
            }
            for (String mod : MODS) {
                notes.add(mod + ": " + ModList.get().getModContainerById(mod)
                        .map(container -> container.getModInfo().getVersion().toString()).orElse("not installed"));
            }
        }

        private void start() {
            ((Logger) LogManager.getRootLogger()).addAppender(errors);
            errors.start();
            level.setDayTime(18000L);
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    level.setChunkForced((center.getX() >> 4) + x, (center.getZ() >> 4) + z, true);
                }
            }
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, listener);
        }

        private void tick() {
            if (warmup-- > 0) {
                return;
            }
            if (trial == null) {
                if (next >= queue.size()) {
                    finish();
                    return;
                }
                EntityType<?> type = queue.get(next++);
                setup = SETUPS.getOrDefault(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), PLAIN);
                resetArena();
                level.setDayTime(18000L);
                errors.messages.clear();
                // Якщо моб обвалить сервер, у звіті лишиться, на кому саме.
                write("CRASHED or stopped while testing " + BuiltInRegistries.ENTITY_TYPE.getKey(type));
                trial = new Trial(type);
            }
            boolean running;
            try {
                running = trial.tick();
            } catch (RuntimeException | LinkageError exception) {
                RequiemUnofficial.LOGGER.error("Compat trial of {} failed", trial.id, exception);
                running = false;
            }
            if (!running) {
                trial.close();
                rows.add(trial.row());
                trial = null;
            }
        }

        private void finish() {
            NeoForge.EVENT_BUS.unregister(listener);
            ((Logger) LogManager.getRootLogger()).removeAppender(errors);
            errors.stop();
            write(null);
            RequiemUnofficial.LOGGER.info("Compat report for {} mobs: {}", rows.size(), file);
            problems.forEach((kind, mobs) -> RequiemUnofficial.LOGGER.info("  {}: {}", kind, mobs.size()));
            helper.succeed();
        }

        private void resetArena() {
            clearEntities(null);
            restoreBlocks();
        }

        private void clearEntities(Mob body) {
            for (Entity entity : level.getEntities((Entity) null, new AABB(center).inflate(80.0D),
                    entity -> !(entity instanceof ServerPlayer) && entity != body)) {
                // Сегменти довгого тіла лишаються.
                if (body == null || trial == null
                        || !PossessionManager.isPossessorHostCollisionPair(trial.player, entity)) {
                    entity.discard();
                }
            }
        }

        private void restoreBlocks() {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -2, -RADIUS),
                    center.offset(RADIUS, HEIGHT, RADIUS))) {
                Block wanted = wanted(pos);
                if (!level.getBlockState(pos).is(wanted)) {
                    level.setBlock(pos, wanted.defaultBlockState(), 2);
                }
            }
        }

        private Block wanted(BlockPos pos) {
            int y = pos.getY() - center.getY();
            if (y < 0) {
                return y == -1 ? setup.floor : Blocks.STONE;
            }
            if (y >= setup.water) {
                return Blocks.AIR;
            }
            boolean wall = Math.abs(pos.getX() - center.getX()) == RADIUS
                    || Math.abs(pos.getZ() - center.getZ()) == RADIUS;
            return wall ? Blocks.STONE : Blocks.WATER;
        }

        private int changedBlocks() {
            int changed = 0;
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -2, -RADIUS),
                    center.offset(RADIUS, HEIGHT, RADIUS))) {
                if (!level.getBlockState(pos).is(wanted(pos))) {
                    changed++;
                }
            }
            return changed;
        }

        private void problem(String kind, String mob) {
            List<String> mobs = problems.computeIfAbsent(kind, unused -> new ArrayList<>());
            if (!mobs.contains(mob)) {
                mobs.add(mob);
            }
        }

        private void write(String status) {
            StringBuilder text = new StringBuilder("# Possession abilities on real mods\n\n");
            notes.forEach(note -> text.append("- ").append(note).append('\n'));
            visible.forEach((mod, count) -> text.append("- ").append(mod).append(": ").append(count[1])
                    .append(" mobs, ").append(count[2]).append(" with an ability of the mod, fired for ").append(count[3])
                    .append(", visibly worked for ").append(count[0]).append('\n'));
            text.append("- mobs tested: ").append(rows.size()).append(" of ").append(queue.size()).append('\n');
            if (status != null) {
                text.append("\n**").append(status).append("**\n");
            }
            text.append("\n## Problems\n\n");
            problems.forEach((kind, mobs) -> text.append("- **").append(kind).append("** (").append(mobs.size())
                    .append("): ").append(String.join(", ", mobs)).append('\n'));
            text.append("\n## Mobs\n\nEach cell: source of the ability, then what changed. `-` means nothing changed; ")
                    .append("`used` means only the cooldown started (possibly just an animation).\n\n")
                    .append("| Mob | Size |");
            for (Press press : Press.values()) {
                text.append(' ').append(press.title).append(" |");
            }
            text.append(" Errors |\n| --- | --- |" + " --- |".repeat(Press.values().length + 1) + "\n");
            rows.forEach(row -> text.append(row).append('\n'));
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, text);
            } catch (IOException exception) {
                RequiemUnofficial.LOGGER.error("Cannot write {}", file, exception);
            }
        }

        /** Одне тіло: чотири натискання з паузою на спостереження після кожного. */
        private final class Trial {
            private final EntityType<?> type;
            private final String id;
            private final String[] cells = new String[Press.values().length];
            private final Vec3 origin = Vec3.atBottomCenterOf(center).add(0.0D, setup.lift, 0.0D);
            private String size = "?";
            private ServerPlayer player;
            private Mob host;
            private Mob target;
            /** Ефекти, які тіло накладає на себе саме, без жодної здібності. */
            private final Set<MobEffect> passive = new HashSet<>();
            /** Усі ефекти тіла за час спостереження: короткі встигають скінчитися. */
            private final Set<MobEffect> hostSeen = new HashSet<>();
            private Mob kin;
            /** Стан тіла до натискання для здібностей, що змінюють лише його. */
            private Object state;
            /** Інший стан, помічений за час спостереження: до кінця вікна він устигає скинутися. */
            private Object changedState;
            private boolean abilityWorked;
            /** Мод прийняв хоча б одне натискання: його умови виконано і механіку запущено. */
            private boolean abilityFired;
            private int rest;
            private int press = -1;
            private int ticks;
            private Snapshot before;

            private Trial(EntityType<?> type) {
                this.type = type;
                this.id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            }

            private boolean tick() {
                if (press < 0) {
                    if (ticks == 0 && !possess()) {
                        return false;
                    }
                    if (!keepAlive()) {
                        problem("body lost", id + " (before the first press: " + lossReason() + ")");
                        return false;
                    }
                    passive.addAll(Snapshot.effects(host));
                    return ++ticks < 40 || begin(0);
                }
                Press current = Press.values()[press];
                if (!keepAlive()) {
                    LivingEntity form = RequiemApi.getPossessedHost(player);
                    if (form != null && form.isAlive()) {
                        // Тіло саме стало іншим мобом, і гравець перейшов разом із ним.
                        cells[press] = lossReason();
                        problem("became another mob", id + " (" + current.title + ": " + lossReason() + ")");
                    } else {
                        cells[press] = "body lost: " + lossReason();
                        problem("body lost", id + " (" + current.title + ": " + lossReason() + ")");
                    }
                    return false;
                }
                if (ticks < 0) {
                    if (++ticks == 0) {
                        act(current);
                    }
                    return true;
                }
                hostSeen.addAll(Snapshot.effects(host));
                if (changedState == null && !Objects.equals(state, state())) {
                    changedState = state();
                }
                if (setup.drive > 0.0D && ticks >= setup.driveAfter && current.key == AbilityKey.ABILITY && target != null && target.isAlive()) {
                    drive();
                }
                int window = current.key == null ? current.window : Math.max(current.window, setup.window);
                if (++ticks < window) {
                    return true;
                }
                if (ticks == window) {
                    evaluate(current);
                }
                // Довга анімація боса ще триває: наступне натискання під час неї нічого не робить.
                if (host.getPersistentData().getLong("RequiemMowzieBusyUntil") > level.getGameTime() && rest++ < 200) {
                    return true;
                }
                return press + 1 < Press.values().length && begin(press + 1);
            }

            private boolean possess() {
                for (int attempt = 0; attempt < 100 && (host == null || !setup.variant.test(host)); attempt++) {
                    if (!(type.create(level) instanceof Mob mob)) {
                        problem("cannot be created as a mob", id);
                        return false;
                    }
                    host = mob;
                    host.moveTo(origin.x, origin.y, origin.z, 0.0F, 0.0F);
                    EventHooks.finalizeMobSpawn(host, level, level.getCurrentDifficultyAt(center),
                            MobSpawnType.COMMAND, null);
                }
                if (host instanceof AgeableMob ageable) {
                    ageable.setAge(0);
                }
                setup.tweak.accept(host);
                level.addFreshEntity(host);
                // Вершник чи скакун, із яким моб з'явився, заважає вселенню.
                host.stopRiding();
                List.copyOf(host.getPassengers()).forEach(Entity::discard);
                // Природно з'являються й дитинчата; здібності перевіряємо на дорослому драконі (4-та стадія).
                if (id.startsWith("iceandfire:") && id.endsWith("_dragon")) {
                    CompatReflection.call(host, "growDragon", 100);
                }
                EntitySoulManager.removeSoul(host);

                CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                        new GameProfile(UUID.randomUUID(), "compat"), false);
                player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
                Connection connection = new Connection(PacketFlow.SERVERBOUND);
                new EmbeddedChannel(connection);
                NetworkRegistry.configureMockConnection(connection);
                level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
                player.setGameMode(GameType.SURVIVAL);
                player.absMoveTo(origin.x, origin.y, origin.z, 0.0F, 0.0F);
                RequiemApi.setSoulState(player, PlayerSoulState.REMNANT);
                RequiemApi.setSoulState(player, PlayerSoulState.VAGRANT);
                level.getEntitiesOfClass(PlayerShellEntity.class, new AABB(center).inflate(16.0D))
                        .forEach(Entity::discard);
                if (!RequiemApi.tryPossess(player, host)) {
                    problem("cannot be possessed", id);
                    return false;
                }
                return true;
            }

            private String lossReason() {
                LivingEntity current = RequiemApi.getPossessedHost(player);
                return current != null ? "now in " + BuiltInRegistries.ENTITY_TYPE.getKey(current.getType())
                        : host.isRemoved() ? "host removed, " + host.getRemovalReason()
                        : host.isAlive() ? "released" : "host died of " + (host.getLastDamageSource() == null ? "nothing" : host.getLastDamageSource().getMsgId());
            }

            /** false, якщо гравець уже не в тілі. */
            private boolean keepAlive() {
                if (setup.flying) {
                    player.getPersistentData().putBoolean("RequiemFlightOn", true);
                }
                player.doTick();
                if (host.isRemoved() || RequiemApi.getPossessedHost(player) != host) {
                    return false;
                }
                if (host.isAlive() && press != Press.WOUNDED.ordinal()) {
                    host.setHealth(Math.max(host.getHealth(), healthFloor()));
                }
                if (target != null && target.isAlive()) {
                    aim(target.getBoundingBox().getCenter());
                    faceHost();
                } else if (target == null && setup.block != null && press >= 0) {
                    aimAtBlock();
                }
                return true;
            }

            /** Під здібністю тіло трохи поранене, щоб лікування було видно, або настільки, як вимагає мод. */
            private float healthFloor() {
                boolean hurt = press >= 0 && Press.values()[press].key == AbilityKey.ABILITY;
                return host.getMaxHealth() * (hurt ? setup.health : 1.0F);
            }

            /** Рослина займає лише частину свого блока. */
            private void aimAtBlock() {
                BlockPos pos = lookedAt();
                VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
                aim(shape.isEmpty() ? Vec3.atCenterOf(pos) : shape.bounds().getCenter().add(Vec3.atLowerCornerOf(pos)));
            }

            private BlockPos lookedAt() {
                return center.offset(0, 0, (int) Math.ceil(host.getBbWidth() * 0.5D + (setup.nearBlock ? 0.0D : 1.5D)));
            }

            private boolean begin(int index) {
                press = index;
                ticks = -setup.settle;
                rest = 0;
                Press current = Press.values()[index];
                clearEntities(host);
                restoreBlocks();
                kin = null;
                host.removeAllEffects();
                setup.reset.accept(host);
                host.clearFire();
                level.setDayTime(current == Press.NOON ? 6000L : 18000L);
                level.setWeatherParameters(6000, 0, false, false);
                player.absMoveTo(origin.x, origin.y, origin.z, 0.0F, 0.0F);
                player.setDeltaMovement(Vec3.ZERO);
                PossessionManager.syncBeta16HostToPlayer(player, host);
                if (target != null) {
                    target.discard();
                    target = null;
                }
                if (current.target) {
                    target = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(
                            current == Press.ATTACK_TARGET || current == Press.WOUNDED ? "minecraft:vindicator"
                                    : setup.target)).create(level);
                    target.setNoAi(true);
                    target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0D);
                    target.setHealth(1000.0F);
                    double gap = current == Press.ABILITY_TARGET ? setup.gap
                            : current == Press.ATTACK_TARGET ? setup.attackGap : 1.0D;
                    // Літун дивиться на здобич згори, водяний моб зустрічає її на своїй глибині.
                    double y = setup.flying && current != Press.ATTACK_TARGET ? center.getY() : origin.y;
                    target.moveTo(origin.x, y, origin.z + host.getBbWidth() * 0.5D + gap, 180.0F, 0.0F);
                    level.addFreshEntity(target);
                    aim(target.getBoundingBox().getCenter());
                } else if (setup.block != null) {
                    BlockPos block = lookedAt();
                    level.setBlock(block, setup.block.defaultBlockState(), 2);
                    if (setup.nearBlock) {
                        // Стіна: мод вирішує про кожен блок окремо й навмання.
                        BlockPos.betweenClosed(block.offset(-1, 0, 0), block.offset(1, 2, 0))
                                .forEach(pos -> level.setBlock(pos, setup.block.defaultBlockState(), 2));
                    }
                    aimAtBlock();
                }
                if (current.key == AbilityKey.ABILITY) {
                    give(InteractionHand.MAIN_HAND, setup.mainHand);
                    give(InteractionHand.OFF_HAND, setup.offHand);
                }
                host.getPersistentData().remove("RequiemNextHostAttack");
                host.getPersistentData().remove("RequiemNextHostInteract");
                if (current.key == AbilityKey.ABILITY && setup.kin != null
                        && BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(setup.kin)).create(level)
                        instanceof Mob relative) {
                    kin = relative;
                    kin.setNoAi(true);
                    kin.moveTo(origin.x + host.getBbWidth() * 0.5D + 0.8D, origin.y, origin.z, 0.0F, 0.0F);
                    level.addFreshEntity(kin);
                }
                host.setHealth(healthFloor());
                return true;
            }

            private void give(InteractionHand hand, String item) {
                if (item != null) {
                    player.setItemInHand(hand, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(item)), 8));
                }
            }

            /** Саме натискання, коли тіло вже звикло до арени. */
            private void act(Press current) {
                if (setup.prey && current.key == AbilityKey.ABILITY && target != null) {
                    target.startRiding(host, true);
                }
                host.setHealth(healthFloor());
                before = new Snapshot(player, target);
                state = state();
                changedState = null;
                hostSeen.clear();
                if (current.action != null) {
                    PossessionManager.handleAction(player, current.action);
                } else if (current == Press.WOUNDED) {
                    host.invulnerableTime = 0;
                    host.setHealth(Math.max(1.5F, Math.min(10.0F, host.getMaxHealth() * 0.05F)));
                    host.hurt(level.damageSources().mobAttack(target), 0.5F);
                }
            }

            private Object state() {
                String name = STATES.get(id);
                return name == null ? null : name.startsWith("#") ? CompatReflection.field(host, name.substring(1))
                        : CompatReflection.get(host, name);
            }

            private void drive() {
                Vec3 way = target.position().subtract(player.position());
                double left = way.horizontalDistance() - (host.getBbWidth() + target.getBbWidth()) * 0.5D;
                if (left > 0.1D || setup.flying && Math.abs(way.y) > 0.2D) {
                    player.setPos(player.position().add(way.normalize().scale(Math.min(setup.drive, way.length()))));
                }
            }

            /** Ціль без ШІ сама не дивиться на нападника й не знає, що стоїть на землі. */
            private void faceHost() {
                target.lookAt(EntityAnchorArgument.Anchor.EYES, host.getEyePosition());
                target.setYBodyRot(target.getYRot());
                target.setOnGround(setup.water == 0);
            }

            private void aim(Vec3 point) {
                Vec3 offset = point.subtract(host.getEyePosition());
                player.setYRot((float) (Math.toDegrees(Math.atan2(offset.z, offset.x)) - 90.0D));
                player.setYHeadRot(player.getYRot());
                player.setXRot((float) -Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance())));
            }

            private void evaluate(Press current) {
                if (host.isSleeping()) {
                    problem("asleep while possessed", id + " (" + current.title + ")");
                }
                if (current.key == null) {
                    cells[press] = "kept";
                    return;
                }
                List<String> changes = before.changes(player, target);
                hostSeen.removeAll(passive);
                hostSeen.forEach(effect -> changes.add("host " + BuiltInRegistries.MOB_EFFECT.getKey(effect)));
                if (current.key == AbilityKey.ABILITY) {
                    if (host.getHealth() > healthFloor() + 0.4F) {
                        changes.add(String.format(Locale.ROOT, "host healed %.1f", host.getHealth() - healthFloor()));
                    }
                    if (kin != null && (!kin.isAlive() || kin.getHealth() < kin.getMaxHealth()
                            || kin.getRemainingFireTicks() > 0)) {
                        changes.add("kin hurt");
                    }
                    if (changedState != null) {
                        changes.add(STATES.get(id) + " " + state + " -> " + changedState);
                    }
                    if (level.getLevelData().isRaining()) {
                        changes.add("rain");
                    }
                    abilityWorked |= !changes.isEmpty();
                }
                boolean used = host.getPersistentData().contains(current.key == AbilityKey.ATTACK
                        ? "RequiemNextHostAttack" : "RequiemNextHostInteract");
                abilityFired |= used && current.key == AbilityKey.ABILITY;
                // Власні аури боса не мають діяти на гравця, що ним керує.
                for (MobEffectInstance effect : player.getActiveEffects()) {
                    if (!effect.getEffect().value().isBeneficial()
                            && !effect.getEffect().getRegisteredName().startsWith(RequiemUnofficial.MODID)
                            && !effect.is(net.minecraft.world.effect.MobEffects.SLOW_FALLING)) {
                        problem("harmful effect on the possessor", id + " " + effect.getEffect().getRegisteredName());
                    }
                }
                String source = PossessionAbilityManager.describeSource(type, current.key);
                cells[press] = source + ": " + (!changes.isEmpty() ? String.join(", ", changes) : used ? "used" : "-");
                if (current == Press.ATTACK_TARGET && changes.isEmpty()) {
                    problem("attack " + (used ? "started but changed nothing" : "did nothing with a target"), id);
                }
                if (current == Press.ABILITY_NEAR && hasOwnAbility() && !abilityWorked) {
                    problem(abilityFired ? "ability fired, nothing visible" : "ability never fired", id);
                }
            }

            private boolean hasOwnAbility() {
                return !PossessionAbilityManager.describeSource(type, AbilityKey.ABILITY).equals("built-in");
            }

            private void close() {
                int[] count = visible.computeIfAbsent(id.substring(0, id.indexOf(':')), unused -> new int[4]);
                count[1]++;
                if (hasOwnAbility()) {
                    count[0] += abilityWorked ? 1 : 0;
                    count[2]++;
                    count[3] += abilityFired ? 1 : 0;
                }
                level.setDayTime(18000L);
                if (host != null) {
                    size = String.format(Locale.ROOT, "%.1fx%.1f", host.getBbWidth(), host.getBbHeight());
                }
                if (!errors.messages.isEmpty()) {
                    problem("errors in the log", id);
                }
                if (player != null) {
                    RequiemApi.release(player);
                    level.getServer().getPlayerList().remove(player);
                }
                if (host != null) {
                    host.discard();
                }
            }

            private String row() {
                StringBuilder row = new StringBuilder("| ").append(id).append(" | ").append(size).append(" |");
                for (String cell : cells) {
                    row.append(' ').append(cell == null ? "not reached" : cell).append(" |");
                }
                return row.append(' ').append(errors.messages.isEmpty() ? "" : String.join("; ",
                        errors.messages.stream().distinct().limit(3).toList()).replace("|", "/")).append(" |")
                        .toString();
            }
        }

        private final class Snapshot {
            private final Set<Integer> entities = new HashSet<>();
            private final Vec3 hostAt;
            private final float targetHealth;
            private final Vec3 targetAt;
            private final int blocks = changedBlocks();

            private Snapshot(ServerPlayer player, Mob target) {
                nearby().forEach(entity -> entities.add(entity.getId()));
                hostAt = player.position();
                targetHealth = target == null ? 0.0F : target.getHealth();
                targetAt = target == null ? Vec3.ZERO : target.position();
            }

            private List<String> changes(ServerPlayer player, Mob target) {
                List<String> changes = new ArrayList<>();
                if (target != null) {
                    if (!target.isAlive()) {
                        changes.add("target gone");
                    } else if (target.getHealth() < targetHealth) {
                        changes.add(String.format(Locale.ROOT, "target -%.1f hp", targetHealth - target.getHealth()));
                    }
                    for (MobEffectInstance effect : target.getActiveEffects()) {
                        changes.add("target " + effect.getEffect().getRegisteredName());
                    }
                    if (target.getRemainingFireTicks() > 0) {
                        changes.add("target burning");
                    }
                    if (target.getTicksFrozen() > 0) {
                        changes.add("target freezing");
                    }
                    if (target.getDeltaMovement().lengthSqr() > 0.01D || target.position().distanceTo(targetAt) > 0.3D) {
                        changes.add("target pushed");
                    }
                }
                Map<String, Integer> spawned = new TreeMap<>();
                for (Entity entity : nearby()) {
                    if (!entities.contains(entity.getId())) {
                        spawned.merge(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), 1, Integer::sum);
                    }
                }
                spawned.forEach((name, count) -> changes.add("spawned " + count + " " + name));
                if (player.position().distanceTo(hostAt) > 0.5D || player.getDeltaMovement().horizontalDistance() > 0.2D) {
                    Vec3 moved = player.position().subtract(hostAt);
                    Vec3 speed = player.getDeltaMovement();
                    changes.add(String.format(Locale.ROOT, "host moved %.1f %.1f %.1f (speed %.2f %.2f %.2f)",
                            moved.x, moved.y, moved.z, speed.x, speed.y, speed.z));
                }
                int changedBlocks = changedBlocks() - blocks;
                if (changedBlocks != 0) {
                    changes.add(changedBlocks + " blocks");
                }
                return changes;
            }

            private List<Entity> nearby() {
                return level.getEntities((Entity) null, new AABB(center).inflate(48.0D), Entity::isAlive);
            }

            /** Пасивні ефекти тіла (подих, вогнестійкість) накладаються самі й здібністю не є. */
            private static Set<MobEffect> effects(LivingEntity entity) {
                Set<MobEffect> effects = new HashSet<>();
                for (MobEffectInstance effect : entity.getActiveEffects()) {
                    if (!effect.isAmbient()) {
                        effects.add(effect.getEffect().value());
                    }
                }
                return effects;
            }
        }
    }

    /** Усі ідентифікатори з нашого тега: ванільний тег мовчки викидає необов'язкові відсутні. */
    private static Set<ResourceLocation> listedIds() {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        readTag("/data/requiem/tags/entity_type/possession/possessables.json", ids);
        readTag("/data/requiemunofficial/tags/entity_type/possession/possessable_bosses.json", ids);
        return ids;
    }

    private static void readTag(String path, Set<ResourceLocation> ids) {
        try (InputStream stream = CompatModsGameTests.class.getResourceAsStream(path)) {
            if (stream == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (JsonElement value : root.getAsJsonArray("values")) {
                String id = value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString();
                if (!id.startsWith("#")) {
                    ids.add(ResourceLocation.parse(id));
                }
            }
        } catch (IOException exception) {
            RequiemUnofficial.LOGGER.error("Cannot read {}", path, exception);
        }
    }

    private static final class ErrorCollector extends AbstractAppender {
        private final ConcurrentLinkedQueue<String> messages = new ConcurrentLinkedQueue<>();

        private ErrorCollector() {
            super("requiem-compat", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            if (event.getLevel().isMoreSpecificThan(Level.ERROR)) {
                Throwable thrown = event.getThrown();
                messages.add((event.getMessage().getFormattedMessage()
                        + (thrown == null ? "" : " (" + thrown + ")")).replace('\n', ' '));
            }
        }
    }
}
