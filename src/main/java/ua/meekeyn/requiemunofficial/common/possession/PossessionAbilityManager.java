package ua.meekeyn.requiemunofficial.common.possession;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Team;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityContext;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.PossessionAbility;
import ua.meekeyn.requiemunofficial.common.advancement.ModCriteria;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.soul.VagrantRules;

/**
 * Здібності одержимих тіл із датапаків (data/&lt;ns&gt;/requiem/possession_abilities/*.json) та з Java API.
 * Пріоритет: датапак, потім Java-реєстрація, потім вбудована поведінка PossessionManager.
 */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class PossessionAbilityManager implements ResourceManagerReloadListener {

    private static final FileToIdConverter FILES = FileToIdConverter.json("requiem/possession_abilities");
    private static final int MAX_COOLDOWN = 72000;
    private static final double MAX_REACH = 64.0D;

    /** Відсортовано за спаданням пріоритету паку. */
    private static volatile List<Definition> definitions = List.of();
    private static final Map<JavaKey, KeyAbility> JAVA_ABILITIES = new ConcurrentHashMap<>();

    private PossessionAbilityManager() {
    }

    @SubscribeEvent
    public static void registerReloadListener(AddReloadListenerEvent event) {
        event.addListener(new PossessionAbilityManager());
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        List<String> packOrder = resourceManager.listPacks().map(PackResources::packId).toList();
        List<LoadedFile> loaded = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Resource> entry : FILES.listMatchingResources(resourceManager).entrySet()) {
            Resource resource = entry.getValue();
            try (Reader reader = resource.openAsReader()) {
                Definition definition = parse(entry.getKey().toString(), JsonParser.parseReader(reader));
                loaded.add(new LoadedFile(packOrder.indexOf(resource.sourcePackId()), entry.getKey(), definition));
            } catch (Exception exception) {
                RequiemUnofficial.LOGGER.error("Failed to load possession abilities {} from pack {}",
                        entry.getKey(), resource.sourcePackId(), exception);
            }
        }
        loaded.sort(Comparator.comparingInt(LoadedFile::packIndex).reversed().thenComparing(LoadedFile::file));
        definitions = loaded.stream().map(LoadedFile::definition).toList();
        RequiemUnofficial.LOGGER.info("Loaded {} possession ability files", definitions.size());
    }

    public static Definition parse(String source, JsonElement json) {
        JsonObject root = GsonHelper.convertToJsonObject(json, "possession abilities");
        Set<ResourceLocation> ids = new HashSet<>();
        List<TagKey<EntityType<?>>> tags = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(root, "entities")) {
            String value = GsonHelper.convertToString(element, "entity");
            boolean tag = value.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(tag ? value.substring(1) : value);
            if (id == null) {
                throw new JsonParseException("Invalid entity id '" + value + "'");
            }
            if (tag) {
                tags.add(TagKey.create(Registries.ENTITY_TYPE, id));
            } else {
                ids.add(id);
            }
        }
        // Файл лише для відсутнього мода: його невідомі ефекти/снаряди очікувані, про них не попереджаємо.
        boolean relevant = !tags.isEmpty() || ids.stream().anyMatch(BuiltInRegistries.ENTITY_TYPE::containsKey);
        Map<AbilityKey, KeyAbility> abilities = new EnumMap<>(AbilityKey.class);
        parseKey(source, root, "attack", AbilityKey.ATTACK, 20, 4.5D, relevant, abilities);
        parseKey(source, root, "ability", AbilityKey.ABILITY, 40, 16.0D, relevant, abilities);
        return new Definition(Set.copyOf(ids), List.copyOf(tags), abilities);
    }

    private static void parseKey(String source, JsonObject root, String name, AbilityKey key, int defaultCooldown,
                                 double defaultReach, boolean relevant, Map<AbilityKey, KeyAbility> output) {
        if (!root.has(name)) {
            return;
        }
        JsonObject object = GsonHelper.getAsJsonObject(root, name);
        int cooldown = GsonHelper.getAsInt(object, "cooldown", defaultCooldown);
        double reach = GsonHelper.getAsDouble(object, "reach", defaultReach);
        PossessionAbilityActions ability = PossessionAbilityActions.parse(
                source + " (" + name + ")", GsonHelper.getAsJsonArray(object, "actions"), relevant);
        // null: усі дії посилаються на відсутні моди, тож лишається поведінка нижчого пріоритету.
        if (ability != null) {
            try {
                output.put(key, new KeyAbility(cooldown, reach, ability));
            } catch (IllegalArgumentException exception) {
                throw new JsonParseException(name + ": " + exception.getMessage());
            }
        }
    }

    public static void registerJava(ResourceLocation entityType, AbilityKey key, int cooldown, double reach,
                                    PossessionAbility ability) {
        JAVA_ABILITIES.put(new JavaKey(Objects.requireNonNull(entityType), Objects.requireNonNull(key)),
                new KeyAbility(cooldown, reach, Objects.requireNonNull(ability)));
    }

    /** Здібність із датапаку або Java; null означає вбудовану поведінку. */
    @Nullable
    public static KeyAbility find(EntityType<?> type, AbilityKey key) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        KeyAbility byTag = null;
        for (Definition definition : definitions) {
            KeyAbility ability = definition.abilities().get(key);
            if (ability == null) {
                continue;
            }
            if (definition.ids().contains(id)) {
                return ability;
            }
            if (byTag == null && definition.tags().stream().anyMatch(type::is)) {
                byTag = ability;
            }
        }
        return byTag != null ? byTag : JAVA_ABILITIES.get(new JavaKey(id, key));
    }

    /**
     * Виконує зареєстровану здібність. Кулдаун уже перевірено викликачем.
     *
     * @return false, якщо для тіла немає запису і має спрацювати вбудована поведінка
     */
    static boolean tryUse(ServerPlayer player, LivingEntity host, AbilityKey key, String cooldownTag) {
        KeyAbility ability = find(host.getType(), key);
        if (ability == null) {
            return false;
        }

        LivingEntity target = PossessionManager.findAttackTarget(player, host, ability.reach(),
                entity -> canAffect(player, host, entity) && host.hasLineOfSight(entity));
        boolean used;
        try {
            used = ability.handler().use(new AbilityContext(player, host, target, key, ability.reach()));
        } catch (RuntimeException | LinkageError exception) {
            RequiemUnofficial.LOGGER.error("Possession ability {} of {} failed",
                    key, BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()), exception);
            used = true;
        }
        if (!used) {
            return true;
        }

        host.getPersistentData().putLong(cooldownTag, host.level().getGameTime() + ability.cooldown());
        if (key == AbilityKey.ATTACK) {
            host.swing(InteractionHand.MAIN_HAND, true);
            if (target != null && !(ability.handler() instanceof PossessionAbilityActions)) {
                markHit(player, host, target);
            }
        }
        return true;
    }

    static void markHit(ServerPlayer player, LivingEntity host, LivingEntity target) {
        PossessionManager.markProvokedByPossessedHost(host, target);
        ModCriteria.POSSESSED_HIT_ENTITY.trigger(player, host, target);
    }

    public static boolean canAffect(ServerPlayer player, LivingEntity host, LivingEntity entity) {
        if (entity == host || entity == player || !entity.isAlive() || entity.isSpectator()
                || entity.isPassengerOfSameVehicle(player) || entity.isPassengerOfSameVehicle(host)) {
            return false;
        }
        Team team = player.getTeam();
        if (team != null && !team.isAllowFriendlyFire() && team.isAlliedTo(entity.getTeam())) {
            return false;
        }
        if (entity instanceof Player victim) {
            // Одержимий гравець лише супроводжує своє тіло; ціллю є саме тіло.
            return !victim.getAbilities().invulnerable
                    && SoulManager.getPossessedEntityId(victim) == null
                    && !VagrantRules.isRestricted(victim)
                    && player.canHarmPlayer(victim);
        }
        UUID possessorId = PossessionManager.getPossessorId(entity);
        ServerPlayer possessor = possessorId != null && entity.level() instanceof ServerLevel level
                ? PossessionManager.getActivePossessor(level, possessorId)
                : null;
        return possessor == null
                || !entity.getUUID().equals(SoulManager.getPossessedEntityId(possessor))
                || !possessor.isCreative() && player.canHarmPlayer(possessor);
    }

    /** Підміняє записи датапаків (перший має найвищий пріоритет) і повертає попередні. */
    public static List<Definition> replaceDefinitionsForTest(List<Definition> replacement) {
        List<Definition> previous = definitions;
        definitions = List.copyOf(replacement);
        return previous;
    }

    public record Definition(Set<ResourceLocation> ids, List<TagKey<EntityType<?>>> tags,
                             Map<AbilityKey, KeyAbility> abilities) {
    }

    public record KeyAbility(int cooldown, double reach, PossessionAbility handler) {
        public KeyAbility {
            if (cooldown < 1 || cooldown > MAX_COOLDOWN) {
                throw new IllegalArgumentException("cooldown must be between 1 and " + MAX_COOLDOWN + ": " + cooldown);
            }
            if (!(reach > 0.0D && reach <= MAX_REACH)) {
                throw new IllegalArgumentException("reach must be greater than 0 and at most " + MAX_REACH + ": " + reach);
            }
        }
    }

    private record JavaKey(ResourceLocation entityType, AbilityKey key) {
    }

    private record LoadedFile(int packIndex, ResourceLocation file, Definition definition) {
    }
}
