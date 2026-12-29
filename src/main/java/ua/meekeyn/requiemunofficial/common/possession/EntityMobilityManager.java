package ua.meekeyn.requiemunofficial.common.possession;

import net.neoforged.fml.common.EventBusSubscriber;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.common.util.ModIds;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.WaterAnimal;

@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class EntityMobilityManager implements ResourceManagerReloadListener {

    private static final ResourceLocation RESOURCE = ModIds.id("entity_mobility.json");
    private static final ResourceLocation LEGACY_RESOURCE = ResourceLocation.fromNamespaceAndPath("requiem", "entity_mobility.json");
    private static volatile Map<ResourceLocation, MobilityProfile> profiles = Map.of();
    private static volatile Map<ResourceLocation, MobilityProfile> clientProfiles = Map.of();
    private static final List<Function<LivingEntity, MobilityProfile>> resolvers = new CopyOnWriteArrayList<>();
    private static final Map<ResourceLocation, MobilityProfile> API_PROFILES = new java.util.concurrent.ConcurrentHashMap<>();

    private EntityMobilityManager() {
    }

    @SubscribeEvent
    public static void registerReloadListener(AddReloadListenerEvent event) {
        event.addListener(new EntityMobilityManager());
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        Map<ResourceLocation, MobilityProfile> loaded = new HashMap<>();
        // Як в оригіналі: читаємо всі паки (обидва простори імен) і зливаємо записи по сутностях,
        // пізніші (пріоритетніші) паки перекривають окремі записи.
        List<String> packOrder = resourceManager.listPacks().map(PackResources::packId).toList();
        List<Resource> stack = new ArrayList<>(resourceManager.getResourceStack(LEGACY_RESOURCE));
        stack.addAll(resourceManager.getResourceStack(RESOURCE));
        // Стабільне сортування: у межах одного паку requiemunofficial: застосовується після requiem:.
        stack.sort(Comparator.comparingInt(resource -> packOrder.indexOf(resource.sourcePackId())));
        for (Resource resource : stack) {
            try (BufferedReader reader = resource.openAsReader()) {
                loaded.putAll(parse(JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception exception) {
                RequiemUnofficial.LOGGER.error("Failed to load entity_mobility.json from pack {}", resource.sourcePackId(), exception);
            }
        }
        profiles = Map.copyOf(loaded);
        RequiemUnofficial.LOGGER.info("Loaded {} possession mobility profiles", profiles.size());
    }

    public static MobilityProfile get(net.minecraft.world.entity.EntityType<?> type) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        MobilityProfile configured = profiles.get(id);
        return configured != null ? configured : API_PROFILES.getOrDefault(id, MobilityProfile.DEFAULT);
    }

    /** Фіксований профіль із публічного API: слабший за datapack, сильніший за адаптери. */
    public static void registerApiProfile(ResourceLocation type, ua.meekeyn.requiemunofficial.api.MobilityProfile profile) {
        API_PROFILES.put(java.util.Objects.requireNonNull(type), fromApi(profile));
    }

    public static void registerApiResolver(
            Function<LivingEntity, ua.meekeyn.requiemunofficial.api.MobilityProfile> resolver) {
        java.util.Objects.requireNonNull(resolver);
        registerResolver(entity -> {
            ua.meekeyn.requiemunofficial.api.MobilityProfile profile = resolver.apply(entity);
            return profile == null ? null : fromApi(profile);
        });
    }

    private static MobilityProfile fromApi(ua.meekeyn.requiemunofficial.api.MobilityProfile profile) {
        return new MobilityProfile(fromApi(profile.flight()), fromApi(profile.swim()),
                profile.jumpyWalk() ? WalkMode.JUMPY : WalkMode.NORMAL,
                profile.gravity(), profile.inertia(), profile.landSpeedModifier(), profile.waterSpeedModifier(),
                profile.fallSpeedModifier(), profile.climbsWalls(), profile.phasesThroughWalls(), profile.flopsOnLand(),
                profile.flightSpeedModifier());
    }

    private static MobilityMode fromApi(ua.meekeyn.requiemunofficial.api.MobilityProfile.Mode mode) {
        return switch (mode) {
            case AUTO -> MobilityMode.UNSPECIFIED;
            case DISABLED -> MobilityMode.DISABLED;
            case ENABLED -> MobilityMode.ENABLED;
            case FORCED -> MobilityMode.FORCED;
            case FLOATING -> MobilityMode.FLOATING;
            case SINKING -> MobilityMode.SINKING;
        };
    }

    /** Адаптер повертає null, якщо не підтримує цей вид; datapack має найвищий пріоритет. */
    public static void registerResolver(Function<LivingEntity, MobilityProfile> resolver) {
        resolvers.add(java.util.Objects.requireNonNull(resolver));
    }

    public static MobilityProfile get(LivingEntity entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        // Відьма Grimoire of Gaia літає лише з мітлою в руці (байдуже, в якій), без неї ходить.
        if (id.toString().equals("grimoireofgaia:witch") && !hasBroom(entity)) {
            return detect(entity);
        }
        // На клієнті datapack відомий лише з синхронізації; він сильніший за API для будь-якого тіла.
        MobilityProfile configured = (entity.level().isClientSide() ? clientProfiles : profiles).get(id);
        if (configured == null) {
            configured = API_PROFILES.get(id);
        }
        if (configured != null) {
            return withDetectedModes(entity, configured);
        }
        for (Function<LivingEntity, MobilityProfile> resolver : resolvers) {
            MobilityProfile resolved = resolver.apply(entity);
            if (resolved != null) {
                return withDetectedModes(entity, resolved);
            }
        }
        return detect(entity);
    }

    /** Мітла в руках тіла або гравця в ньому: на клієнті речі гравця відомі одразу, речі тіла — із запізненням. */
    private static boolean hasBroom(LivingEntity body) {
        if (holdsBroom(body)) {
            return true;
        }
        for (net.minecraft.world.entity.player.Player player : body.level().players()) {
            if (body.getUUID().equals(ua.meekeyn.requiemunofficial.common.soul.SoulManager.getPossessedEntityId(player))) {
                return holdsBroom(player);
            }
        }
        return false;
    }

    static boolean holdsBroom(LivingEntity entity) {
        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
            if (BuiltInRegistries.ITEM.getKey(entity.getItemInHand(hand).getItem()).toString()
                    .equals("grimoireofgaia:broom")) {
                return true;
            }
        }
        return false;
    }

    /** UNSPECIFIED у профілі означає автовизначення лише цього режиму; решта полів лишається з профілю. */
    private static MobilityProfile withDetectedModes(LivingEntity entity, MobilityProfile profile) {
        if (profile.flightMode() != MobilityMode.UNSPECIFIED && profile.swimMode() != MobilityMode.UNSPECIFIED) {
            return profile;
        }
        MobilityProfile detected = detect(entity);
        return new MobilityProfile(
                profile.flightMode() == MobilityMode.UNSPECIFIED ? detected.flightMode() : profile.flightMode(),
                profile.swimMode() == MobilityMode.UNSPECIFIED ? detected.swimMode() : profile.swimMode(),
                profile.walkMode(), profile.gravity(), profile.inertia(), profile.landedSpeedModifier(),
                profile.waterSpeedModifier(), profile.fallSpeedModifier(), profile.climbsWalls(),
                profile.phasesThroughWalls(), profile.flopsOnLand(), profile.flightSpeedModifier());
    }

    private static MobilityProfile detect(LivingEntity entity) {
        boolean flyingNavigation = entity instanceof net.minecraft.world.entity.Mob mob
                && mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
        if (entity instanceof FlyingMob || entity instanceof FlyingAnimal || flyingNavigation) {
            return new MobilityProfile(entity instanceof FlyingMob ? MobilityMode.FORCED : MobilityMode.ENABLED,
                    MobilityMode.DISABLED, WalkMode.NORMAL, 0.08D, 0.35D,
                    0.0D, 0.0D, 0.0D, false, false, false);
        }
        if (entity instanceof WaterAnimal || entity instanceof net.minecraft.world.entity.Mob mob
                && mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation) {
            return new MobilityProfile(MobilityMode.DISABLED, MobilityMode.FORCED, WalkMode.NORMAL,
                    0.08D, 0.35D, 0.0D, 0.0D, 0.0D, false, false, false);
        }
        // Невідомі наземні види використовують стандартні параметри Player Body.
        return MobilityProfile.DEFAULT;
    }

    @SubscribeEvent
    public static void syncProfiles(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        var packet = new ua.meekeyn.requiemunofficial.common.network.MobilityProfilesPacket(
                new com.google.gson.Gson().toJson(profiles));
        if (event.getPlayer() != null) {
            ua.meekeyn.requiemunofficial.common.network.ModNetwork.sendToConnectedPlayer(event.getPlayer(), packet);
        } else {
            for (var player : event.getPlayerList().getPlayers()) {
                ua.meekeyn.requiemunofficial.common.network.ModNetwork.sendToConnectedPlayer(player, packet);
            }
        }
    }

    public static void applyClientProfiles(String json) {
        clientProfiles = Map.copyOf(parse(JsonParser.parseString(json).getAsJsonObject()));
    }

    public static Map<ResourceLocation, MobilityProfile> parse(JsonObject root) {
        Map<ResourceLocation, MobilityProfile> parsed = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            if (id == null || !entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject value = entry.getValue().getAsJsonObject();
            parsed.put(id, new MobilityProfile(
                    mode(value, "flightMode"),
                    mode(value, "swimMode"),
                    walkMode(value),
                    value.has("gravity") ? value.get("gravity").getAsDouble() : 0.08D,
                    value.has("inertia") ? value.get("inertia").getAsDouble() : 0.35D,
                    value.has("landedSpeedModifier") ? value.get("landedSpeedModifier").getAsDouble() : 0.0D,
                    value.has("waterSpeedModifier") ? value.get("waterSpeedModifier").getAsDouble() : 0.0D,
                    value.has("fallSpeedModifier") ? value.get("fallSpeedModifier").getAsDouble() : 0.0D,
                    value.has("climbsWalls") && value.get("climbsWalls").getAsBoolean(),
                    value.has("phasesThroughWalls") && value.get("phasesThroughWalls").getAsBoolean(),
                    value.has("flopsOnLand") && value.get("flopsOnLand").getAsBoolean(),
                    value.has("flightSpeedModifier") ? value.get("flightSpeedModifier").getAsDouble() : 0.0D
            ));
        }
        return parsed;
    }

    private static MobilityMode mode(JsonObject object, String key) {
        if (!object.has(key)) {
            return MobilityMode.DISABLED;
        }
        try {
            return MobilityMode.valueOf(object.get(key).getAsString());
        } catch (IllegalArgumentException exception) {
            return MobilityMode.DISABLED;
        }
    }

    private static WalkMode walkMode(JsonObject object) {
        if (!object.has("walkMode")) {
            return WalkMode.NORMAL;
        }
        try {
            return WalkMode.valueOf(object.get("walkMode").getAsString());
        } catch (IllegalArgumentException exception) {
            return WalkMode.NORMAL;
        }
    }

    public enum MobilityMode {
        DISABLED,
        ENABLED,
        FORCED,
        FLOATING,
        SINKING,
        /** Автовизначення за класом і навігацією сутності. */
        UNSPECIFIED
    }

    public enum WalkMode {
        NORMAL,
        JUMPY
    }

    public record MobilityProfile(
            MobilityMode flightMode,
            MobilityMode swimMode,
            WalkMode walkMode,
            double gravity,
            double inertia,
            double landedSpeedModifier,
            double waterSpeedModifier,
            double fallSpeedModifier,
            boolean climbsWalls,
            boolean phasesThroughWalls,
            boolean flopsOnLand,
            double flightSpeedModifier
    ) {
        public MobilityProfile(MobilityMode flightMode, MobilityMode swimMode, WalkMode walkMode, double gravity,
                               double inertia, double landedSpeedModifier, double waterSpeedModifier,
                               double fallSpeedModifier, boolean climbsWalls, boolean phasesThroughWalls,
                               boolean flopsOnLand) {
            this(flightMode, swimMode, walkMode, gravity, inertia, landedSpeedModifier, waterSpeedModifier,
                    fallSpeedModifier, climbsWalls, phasesThroughWalls, flopsOnLand, 0.0D);
        }

        public static final MobilityProfile DEFAULT =
                new MobilityProfile(
                        MobilityMode.DISABLED,
                        MobilityMode.DISABLED,
                        WalkMode.NORMAL,
                        0.08D,
                        0.35D,
                        0.0D,
                        0.0D,
                        0.0D,
                        false,
                        false,
                        false
                );

        public boolean canFly() {
            return flightMode == MobilityMode.ENABLED || flightMode == MobilityMode.FORCED;
        }

        public boolean forcesFlight() {
            return flightMode == MobilityMode.FORCED;
        }

        public boolean canSwim() {
            return swimMode == MobilityMode.ENABLED
                    || swimMode == MobilityMode.FORCED
                    || swimMode == MobilityMode.FLOATING;
        }
    }
}
