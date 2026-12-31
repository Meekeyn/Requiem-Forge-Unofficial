package ua.meekeyn.requiemunofficial.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.MobilityProfile;
import ua.meekeyn.requiemunofficial.api.PlayerSoulState;
import ua.meekeyn.requiemunofficial.api.PossessionAbilities;
import ua.meekeyn.requiemunofficial.api.PossessionMobility;
import ua.meekeyn.requiemunofficial.api.RequiemApi;
import ua.meekeyn.requiemunofficial.api.event.PossessedActionEvent;
import ua.meekeyn.requiemunofficial.api.event.PossessionAttemptEvent;
import ua.meekeyn.requiemunofficial.api.event.PossessionEndedEvent;
import ua.meekeyn.requiemunofficial.api.event.PossessionStartedEvent;
import ua.meekeyn.requiemunofficial.api.event.SoulStateChangedEvent;
import ua.meekeyn.requiemunofficial.common.hook.ApiEvents;
import ua.meekeyn.requiemunofficial.common.init.ModItems;
import ua.meekeyn.requiemunofficial.common.network.PossessionActionPacket;
import ua.meekeyn.requiemunofficial.common.possession.EntityMobilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.ritual.DeathResurrectionManager;
import ua.meekeyn.requiemunofficial.common.soul.EntitySoulManager;

/** Публічний API і здібності з датапаків. Кожен тест має власний batch: записи здібностей глобальні. */
@GameTestHolder(RequiemUnofficial.MODID)
@PrefixGameTestTemplate(false)
public final class RequiemApiGameTests {

    @GameTest(template = "empty", batch = "api_ability_json")
    public static void abilityJsonParsing(GameTestHelper helper) {
        var definition = parse("""
                {"entities": ["minecraft:zombie", "missingmod:beast", "#missingmod:beasts"],
                 "attack": {"cooldown": 20, "reach": 3.5, "actions": [
                   {"type": "melee"}, {"type": "damage", "amount": 4},
                   {"type": "effect", "effect": "minecraft:poison", "duration": 60, "amplifier": 1},
                   {"type": "effect", "effect": "missingmod:rot"},
                   {"type": "knockback", "horizontal": 1.0, "vertical": 0.4}, {"type": "pull", "strength": 0.8},
                   {"type": "ignite", "seconds": 3}, {"type": "freeze", "ticks": 80},
                   {"type": "teleport_behind"}, {"type": "ranged_attack"}]},
                 "ability": {"cooldown": 40, "reach": 16, "actions": [
                   {"type": "self_effect", "effect": "minecraft:speed", "duration": 60, "amplifier": 0},
                   {"type": "leap", "horizontal": 1.2, "vertical": 0.5}, {"type": "teleport", "distance": 12},
                   {"type": "projectile", "entity": "minecraft:arrow", "speed": 1.6, "inaccuracy": 1.0},
                   {"type": "gust", "radius": 6, "strength": 1.1, "damage": 2},
                   {"type": "sound", "sound": "minecraft:entity.blaze.shoot"}]}}""");
        helper.assertTrue(definition.ids().size() == 2 && definition.tags().size() == 1, "Ids and tags must be kept");
        var attack = definition.abilities().get(AbilityKey.ATTACK);
        helper.assertTrue(attack.cooldown() == 20 && attack.reach() == 3.5D, "Attack numbers must be read");
        helper.assertTrue(definition.abilities().containsKey(AbilityKey.ABILITY), "Ability must be read");

        // Лише відсутні об'єкти: запису немає, тож лишається поведінка нижчого пріоритету.
        helper.assertTrue(parse("""
                {"entities": ["missingmod:beast"], "attack": {"actions": [
                 {"type": "projectile", "entity": "missingmod:spit"}]}}""").abilities().isEmpty(),
                "Actions of missing mods must not claim the key");

        for (String bad : new String[] {
                "[]",
                "{}",
                "{\"entities\": [\"Bad Id\"]}",
                "{\"entities\": [\"a:b\"], \"attack\": {}}",
                "{\"entities\": [\"a:b\"], \"attack\": {\"actions\": [{\"type\": \"nope\"}]}}",
                "{\"entities\": [\"a:b\"], \"attack\": {\"actions\": [{\"type\": \"damage\"}]}}",
                "{\"entities\": [\"a:b\"], \"attack\": {\"cooldown\": -1, \"actions\": [{\"type\": \"melee\"}]}}",
                "{\"entities\": [\"a:b\"], \"attack\": {\"reach\": 1000, \"actions\": [{\"type\": \"melee\"}]}}"
        }) {
            try {
                parse(bad);
            } catch (JsonParseException expected) {
                continue;
            }
            helper.fail("Must be rejected: " + bad);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "api_ability_priority")
    public static void abilityPriorityCooldownAndCancel(GameTestHelper helper) {
        EntityType<?> type = EntityType.ILLUSIONER;
        helper.assertTrue(PossessionAbilityManager.find(EntityType.BLAZE, AbilityKey.ATTACK) == null,
                "Mobs without an entry must keep the built-in behaviour");
        Fixture f = possess(helper, EntityType.ILLUSIONER);
        Mob target = target(helper, f);

        AtomicInteger javaUses = new AtomicInteger();
        List<Entity> javaTargets = new ArrayList<>();
        PossessionAbilities.register(BuiltInRegistries.ENTITY_TYPE.getKey(type), AbilityKey.ATTACK, 10, 5.0D, ctx -> {
            javaUses.incrementAndGet();
            javaTargets.add(ctx.target());
            return ctx.host() == f.host && ctx.player() == f.player;
        });
        press(f, PossessionActionPacket.Action.ATTACK);
        press(f, PossessionActionPacket.Action.ATTACK);
        helper.assertTrue(javaUses.get() == 1, "Cooldown must block the second Java use: " + javaUses.get());
        helper.assertTrue(javaTargets.get(0) == target, "Java ability must receive the aimed target");

        var previous = PossessionAbilityManager.replaceDefinitionsForTest(List.of(
                parse("{\"entities\": [\"#minecraft:illager\"], \"attack\": {\"actions\": []}}"),
                parse("{\"entities\": [\"minecraft:illusioner\"], \"attack\": {\"cooldown\": 30, \"actions\": ["
                        + "{\"type\": \"damage\", \"amount\": 5},"
                        + "{\"type\": \"effect\", \"effect\": \"minecraft:weakness\"},"
                        + "{\"type\": \"ignite\", \"seconds\": 2}]}}")));
        Consumer<PossessedActionEvent> cancel = event -> event.setCanceled(event.getHost() == f.host);
        try {
            resetCooldown(f);
            float health = target.getHealth();
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, PossessedActionEvent.class, cancel);
            press(f, PossessionActionPacket.Action.ATTACK);
            MinecraftForge.EVENT_BUS.unregister(cancel);
            helper.assertTrue(target.getHealth() == health, "A cancelled action must do nothing");

            f.player.setYRot(180.0F);
            press(f, PossessionActionPacket.Action.ATTACK);
            f.player.setYRot(0.0F);
            press(f, PossessionActionPacket.Action.ATTACK);
            helper.assertTrue(javaUses.get() == 1, "The datapack must win over Java, and an exact id over a tag");
            helper.assertTrue(target.getHealth() < health, "A miss must not start the cooldown; the hit must land");
            helper.assertTrue(target.hasEffect(MobEffects.WEAKNESS) && target.getRemainingFireTicks() > 0,
                    "All target actions must run");
            float after = target.getHealth();
            target.invulnerableTime = 0;
            press(f, PossessionActionPacket.Action.ATTACK);
            helper.assertTrue(target.getHealth() == after, "The datapack cooldown must apply");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(cancel);
            PossessionAbilityManager.replaceDefinitionsForTest(previous);
        }
        close(f);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "api_ability_actions")
    public static void selfActionsAndProjectiles(GameTestHelper helper) {
        Fixture f = possess(helper, EntityType.HUSK);
        var previous = PossessionAbilityManager.replaceDefinitionsForTest(List.of());
        try {
            for (String id : new String[] {"arrow", "spectral_arrow", "trident", "small_fireball", "fireball",
                    "wither_skull", "dragon_fireball", "snowball", "llama_spit", "shulker_bullet",
                    "firework_rocket", "potion", "fishing_bobber"}) {
                use(f, "{\"type\": \"projectile\", \"entity\": \"minecraft:" + id + "\", \"speed\": 0.5}");
                List<Projectile> shot = helper.getLevel().getEntitiesOfClass(Projectile.class,
                        f.host.getBoundingBox().inflate(4.0D), entity -> entity.getOwner() == f.host);
                helper.assertTrue(shot.size() == 1, id + " must be spawned with the host as its owner: " + shot);
                Projectile projectile = shot.get(0);
                helper.assertTrue(projectile.getDeltaMovement().z > 0.0D, id + " must fly where the player looks");
                projectile.tick();
                projectile.tick();
                helper.assertTrue(f.host.getHealth() == f.host.getMaxHealth(), id + " must not hit its own host");
                projectile.discard();
            }
            // Не снаряд: помилка в журналі, але не виняток.
            use(f, "{\"type\": \"projectile\", \"entity\": \"minecraft:pig\"}");

            f.player.setDeltaMovement(Vec3.ZERO);
            use(f, "{\"type\": \"leap\", \"horizontal\": 1.0, \"vertical\": 0.5}");
            helper.assertTrue(f.player.getDeltaMovement().z > 0.9D && f.player.getDeltaMovement().y > 0.4D,
                    "A leap must move the player who drives the body: " + f.player.getDeltaMovement());
            f.player.setDeltaMovement(Vec3.ZERO);

            Vec3 before = f.host.position();
            use(f, "{\"type\": \"teleport\", \"distance\": 3}");
            helper.assertTrue(f.host.position().z > before.z + 1.5D && f.player.distanceToSqr(f.host) < 1.0E-6D,
                    "Teleport must move body and player together: " + before + " -> " + f.host.position());
            f.player.absMoveTo(before.x, before.y, before.z, 0.0F, 0.0F);
            PossessionManager.syncBeta16HostToPlayer(f.player, f.host);

            Mob target = target(helper, f);
            use(f, "{\"type\": \"teleport_behind\"}, {\"type\": \"pull\"}, {\"type\": \"gust\", \"damage\": 1},"
                    + "{\"type\": \"melee\"}, {\"type\": \"ranged_attack\"}, {\"type\": \"freeze\"},"
                    + "{\"type\": \"self_effect\", \"effect\": \"minecraft:strength\"}");
            helper.assertTrue(f.host.hasEffect(MobEffects.DAMAGE_BOOST), "Self effect must reach the host");
            helper.assertTrue(target.getTicksFrozen() > 0 && target.getHealth() < target.getMaxHealth(),
                    "Target actions must run after an earlier action");
        } finally {
            PossessionAbilityManager.replaceDefinitionsForTest(previous);
        }
        close(f);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "api_ability_areas")
    public static void areaActionsSummonsAndTiming(GameTestHelper helper) {
        for (String bad : new String[] {
                "{\"type\": \"breath\", \"element\": \"lava\"}", "{\"type\": \"slam\", \"at\": \"moon\"}",
                "{\"type\": \"beam\", \"range\": 1000}", "{\"type\": \"melee\", \"delay\": -1}",
                "{\"type\": \"cloud\", \"particle\": \"minecraft:dust\"}"}) {
            try {
                parse("{\"entities\": [\"a:b\"], \"attack\": {\"actions\": [" + bad + "]}}");
            } catch (JsonParseException expected) {
                continue;
            }
            helper.fail("Must be rejected: " + bad);
        }
        helper.assertTrue(parse("{\"entities\": [\"a:b\"], \"attack\": {\"cooldown\": 5, \"actions\": ["
                        + "{\"type\": \"breath\", \"duration_ticks\": 30, \"delay\": 10}]}}")
                        .abilities().get(AbilityKey.ATTACK).cooldown() == 40,
                "The cooldown must not be shorter than the breath");

        Fixture f = possess(helper, EntityType.HUSK);
        Mob target = target(helper, f);
        float hostHealth = f.host.getHealth();
        var previous = PossessionAbilityManager.replaceDefinitionsForTest(List.of());
        BlockPos web = helper.absolutePos(new BlockPos(2, 2, 3));
        try {
            for (String action : new String[] {
                    "{\"type\": \"breath\", \"element\": \"frost\", \"range\": 6, \"damage\": 3}",
                    "{\"type\": \"beam\", \"element\": \"lightning\", \"range\": 10, \"damage\": 3}",
                    "{\"type\": \"explosion\", \"power\": 1.5}",
                    "{\"type\": \"slam\", \"radius\": 4, \"damage\": 3}",
                    "{\"type\": \"cloud\", \"at\": \"target\", \"element\": \"generic\", \"damage\": 3,"
                            + " \"duration_ticks\": 1}"}) {
                target.setHealth(target.getMaxHealth());
                target.invulnerableTime = 0;
                target.setPos(Vec3.atBottomCenterOf(web));
                use(f, action);
                helper.assertTrue(target.getHealth() < target.getMaxHealth(), "Must hurt the target: " + action);
                helper.assertTrue(f.host.getHealth() == hostHealth, "Must not hurt the host: " + action);
            }
            helper.assertTrue(target.getTicksFrozen() > 0, "Frost must freeze");
            helper.assertBlockPresent(Blocks.STONE, new BlockPos(2, 1, 1));

            use(f, "{\"type\": \"summon\", \"entity\": \"minecraft:zombie\", \"count\": 2, \"lifetime\": 20}");
            List<net.minecraft.world.entity.monster.Zombie> summons = helper.getLevel().getEntitiesOfClass(
                    net.minecraft.world.entity.monster.Zombie.class, f.host.getBoundingBox().inflate(6.0D),
                    ua.meekeyn.requiemunofficial.common.possession.PossessionSummons::isSummon);
            helper.assertTrue(summons.size() == 2, "Two zombies must be summoned: " + summons);
            Mob summon = summons.get(0);
            summon.setTarget(f.host);
            helper.assertTrue(summon.getTarget() != f.host, "A summon must not target the host");
            f.host.invulnerableTime = 0;
            summon.doHurtTarget(f.host);
            helper.assertTrue(f.host.getHealth() == hostHealth, "A summon must not hurt the host");
            f.host.setTarget(target);
            helper.assertTrue(f.host.getTarget() == null, "A possessed body must not choose its own target");

            target.setPos(Vec3.atBottomCenterOf(web).add(0.0D, 0.0D, 0.0D));
            use(f, "{\"type\": \"place_block\", \"block\": \"minecraft:cobweb\", \"lifetime\": 10}");
            helper.assertBlockPresent(Blocks.COBWEB, new BlockPos(2, 2, 3));

            target.setHealth(target.getMaxHealth());
            target.invulnerableTime = 0;
            use(f, "{\"type\": \"damage\", \"amount\": 2, \"delay\": 5}");
            helper.assertTrue(target.getHealth() == target.getMaxHealth(), "A delayed action must wait");
            helper.runAfterDelay(30, () -> {
                try {
                    helper.assertTrue(target.getHealth() < target.getMaxHealth(), "A delayed action must run");
                    helper.assertTrue(summons.stream().allMatch(Entity::isRemoved), "Summons must expire");
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(2, 2, 3));
                } finally {
                    close(f);
                }
                helper.succeed();
            });
        } finally {
            PossessionAbilityManager.replaceDefinitionsForTest(previous);
        }
    }

    @GameTest(template = "empty", batch = "api_events")
    public static void possessionAndSoulEvents(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        Mob host = mob(helper, EntityType.HUSK, new BlockPos(2, 2, 2));
        EntitySoulManager.removeSoul(host);
        List<String> log = new ArrayList<>();
        boolean[] captured = {true};
        List<Consumer<? extends Event>> listeners = new ArrayList<>();
        listen(listeners, SoulStateChangedEvent.class, event -> {
            if (event.getPlayer().getUUID().equals(player.getUUID())) {
                log.add(event.getOldState() + ">" + event.getNewState());
            }
        });
        listen(listeners, PossessionAttemptEvent.class, event -> {
            if (event.getPlayer() == player) {
                log.add("attempt");
                event.setCanceled(captured[0]);
            }
        });
        listen(listeners, PossessionStartedEvent.class, event -> {
            if (event.getPlayer() == player) {
                log.add("started");
            }
        });
        listen(listeners, PossessionEndedEvent.class, event -> {
            if (event.getPlayer() == player) {
                log.add("ended:" + (event.getHost() == host));
            }
        });
        try {
            helper.assertTrue(RequiemApi.setSoulState(player, PlayerSoulState.REMNANT), "Mortal must become remnant");
            helper.assertTrue(RequiemApi.setSoulState(player, PlayerSoulState.VAGRANT), "Remnant must leave the body");
            helper.assertTrue(RequiemApi.isGhost(player) && RequiemApi.isRemnant(player), "Player must be a ghost");
            helper.assertTrue(!RequiemApi.tryPossess(player, host) && RequiemApi.isGhost(player),
                    "A cancelled attempt must not possess");
            captured[0] = false;
            helper.assertTrue(RequiemApi.tryPossess(player, host), "Possession must succeed");
            helper.assertTrue(RequiemApi.getPossessedHost(player) == host && RequiemApi.getPossessor(host) == player
                    && RequiemApi.isPossessing(player) && !RequiemApi.isGhost(player), "Queries must agree");
            helper.assertTrue(RequiemApi.release(player) && !RequiemApi.release(player), "Release must work once");
            helper.assertTrue(RequiemApi.setSoulState(player, PlayerSoulState.MORTAL), "Ghost must become mortal");
            helper.assertTrue(log.equals(List.of("attempt", "attempt")), "Notifications must be deferred: " + log);
            log.clear();
            ApiEvents.flush();
            helper.assertTrue(log.equals(List.of("MORTAL>REMNANT", "REMNANT>VAGRANT", "started", "ended:true",
                    "VAGRANT>MORTAL")), "Unexpected events: " + log);

            // Смерть remnant: подія лише після респавну, один раз і з новим гравцем.
            RequiemApi.setSoulState(player, PlayerSoulState.REMNANT);
            ApiEvents.flush();
            log.clear();
            ServerPlayer respawned = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                    player.getGameProfile());
            ForgeEventFactory.onPlayerClone(respawned, player, true);
            helper.assertTrue(log.isEmpty(), "Nothing may be posted before the respawn: " + log);
            ForgeEventFactory.firePlayerRespawnEvent(respawned, false);
            ApiEvents.flush();
            helper.assertTrue(log.equals(List.of("REMNANT>VAGRANT")), "Unexpected respawn events: " + log);
        } finally {
            listeners.forEach(MinecraftForge.EVENT_BUS::unregister);
        }
        host.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "api_cancelled_death")
    public static void cancelledDeathResurrectionLeavesDeadRemnant(GameTestHelper helper) {
        floor(helper);
        // Закрита темна клітинка: правило zombie вимагає низького освітлення.
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 0), new BlockPos(3, 4, 2))) {
            helper.setBlock(pos, pos.getX() == 2 && pos.getZ() == 1 && pos.getY() < 4 ? Blocks.AIR : Blocks.STONE);
        }
        ServerPlayer player = player(helper);
        RequiemApi.setSoulState(player, PlayerSoulState.REMNANT);
        Mob killer = mob(helper, EntityType.ZOMBIE, new BlockPos(2, 2, 1));
        helper.runAfterDelay(5, () -> {
            int[] attempts = {0};
            Consumer<PossessionAttemptEvent> cancel = event -> {
                if (event.getPlayer() == player) {
                    attempts[0]++;
                    event.setCanceled(true);
                }
            };
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, PossessionAttemptEvent.class, cancel);
            boolean deathPrevented;
            try {
                player.setHealth(0.0F);
                deathPrevented = ForgeHooks.onLivingDeath(player, player.damageSources().mobAttack(killer));
            } finally {
                MinecraftForge.EVENT_BUS.unregister(cancel);
            }
            helper.assertTrue(attempts[0] == 1, "The death rule must ask exactly once: " + attempts[0]);
            helper.assertTrue(!deathPrevented && player.getHealth() == 0.0F, "The player must die normally");
            helper.assertTrue(RequiemApi.getSoulState(player) == PlayerSoulState.REMNANT
                    && !RequiemApi.isPossessing(player), "A refusal must not change the soul state");
            killer.discard();
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(Mob.class,
                    player.getBoundingBox().inflate(1.5D), Entity::isAlive).isEmpty(), "No body may be left behind");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "api_cancelled_totem")
    public static void cancelledTotemKeepsHostAndTotem(GameTestHelper helper) {
        Fixture f = possess(helper, EntityType.ZOMBIE);
        f.host.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TOTEM_OF_SKELETONIZATION.get()));
        int[] attempts = {0};
        boolean[] refuse = {true};
        Consumer<PossessionAttemptEvent> listener = event -> {
            if (event.getPlayer() == f.player) {
                attempts[0]++;
                event.setCanceled(refuse[0]);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, PossessionAttemptEvent.class, listener);
        try {
            helper.assertTrue(!DeathResurrectionManager.tryHandlePossessedHostDeath(
                    f.player, f.host, f.player.damageSources().generic()), "A refused totem must not save the host");
            helper.assertTrue(attempts[0] == 1 && RequiemApi.getPossessedHost(f.player) == f.host
                            && f.host.getMainHandItem().is(ModItems.TOTEM_OF_SKELETONIZATION.get()),
                    "A refusal must keep the possession, the host and the totem");
            refuse[0] = false;
            helper.assertTrue(DeathResurrectionManager.tryHandlePossessedHostDeath(
                    f.player, f.host, f.player.damageSources().generic()), "An allowed totem must work");
            helper.assertTrue(attempts[0] == 2, "An allowed totem must ask exactly once");
            helper.assertTrue(f.host.isRemoved() && f.host.getMainHandItem().isEmpty()
                    && RequiemApi.getPossessedHost(f.player) != null, "The body must be replaced and the totem used");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        RequiemApi.getPossessedHost(f.player).discard();
        close(f);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "api_mortal_items")
    public static void mortalKeepsItemsAndEndedListenerMayPossess(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        player.getInventory().items.set(12, new ItemStack(Items.DIAMOND, 5));
        player.getInventory().armor.set(3, new ItemStack(Items.IRON_HELMET));
        RequiemApi.setSoulState(player, PlayerSoulState.VAGRANT);
        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "The items must stay with the body");

        Mob first = mob(helper, EntityType.HUSK, new BlockPos(2, 2, 3));
        Mob second = mob(helper, EntityType.HUSK, new BlockPos(3, 2, 3));
        EntitySoulManager.removeSoul(first);
        EntitySoulManager.removeSoul(second);
        Consumer<PossessionEndedEvent> chain = event -> {
            if (event.getPlayer() == player && event.getHost() == first) {
                RequiemApi.tryPossess(player, second);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, PossessionEndedEvent.class, chain);
        try {
            helper.assertTrue(RequiemApi.tryPossess(player, first), "Possession must succeed");
            // Обидва шляхи відпускають тіло посеред довшої операції.
            PossessionManager.restorePlayerBodyFromHost(player, first);
            helper.assertTrue(first.isRemoved() && RequiemApi.isGhost(player), "The operation must finish undisturbed");
            ApiEvents.flush();
            helper.assertTrue(RequiemApi.getPossessedHost(player) == second && RequiemApi.getPossessor(second) == player,
                    "A listener must be able to start a new possession");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(chain);
        }

        helper.assertTrue(RequiemApi.setSoulState(player, PlayerSoulState.MORTAL), "Vagrant must become mortal");
        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 5
                        && player.getInventory().armor.get(3).is(Items.IRON_HELMET),
                "The items of the removed body must return to the player");
        player.setHealth(0.0F);
        helper.assertTrue(!RequiemApi.tryPossess(player, second), "A dead player must not possess");
        second.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "api_addon_helpers")
    public static void addonHelpers(GameTestHelper helper) {
        Fixture f = possess(helper, EntityType.VINDICATOR);
        Mob target = target(helper, f);
        helper.assertTrue(RequiemApi.isHostOf(f.player, f.host) && !RequiemApi.isHostOf(f.player, target),
                "Only the host is the host");
        helper.assertTrue(!RequiemApi.isFlying(f.player), "A vindicator does not fly");
        f.host.setTarget(target);
        helper.assertTrue(f.host.getTarget() == null, "A plain target must be rejected on a possessed body");
        helper.assertTrue(RequiemApi.holdTarget(f.host, target, 20) && f.host.getTarget() == target,
                "A held target must stay");
        helper.assertTrue(!RequiemApi.holdTarget(target, f.host, 20), "A mob that is not possessed holds nothing");
        helper.assertTrue(!RequiemApi.holdTarget(f.host, f.player, 20), "The possessor is never a target");

        AtomicInteger steps = new AtomicInteger();
        AtomicInteger ends = new AtomicInteger();
        AtomicInteger delayed = new AtomicInteger();
        PossessionAbilities.register(BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.VINDICATOR), AbilityKey.ATTACK,
                10, 5.0D, ctx -> {
                    ctx.repeat(5, 1, elapsed -> steps.incrementAndGet() > 0, ends::incrementAndGet);
                    ctx.later(3, delayed::incrementAndGet);
                    return true;
                });
        press(f, PossessionActionPacket.Action.ATTACK);
        helper.assertTrue(steps.get() == 1 && delayed.get() == 0, "The first step runs at once, the delayed one later");
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(steps.get() == 5 && ends.get() == 1 && delayed.get() == 1,
                    "Steps " + steps.get() + ", ends " + ends.get() + ", delayed " + delayed.get());
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "api_mobility")
    public static void mobilityProfiles(GameTestHelper helper) {
        PossessionMobility.registerProfile(BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.ILLUSIONER),
                MobilityProfile.builder().climbsWalls(true).inertia(0.5D).flight(MobilityProfile.Mode.AUTO).build());
        Mob illusioner = EntityType.ILLUSIONER.create(helper.getLevel());
        var profile = EntityMobilityManager.get(illusioner);
        helper.assertTrue(profile.climbsWalls() && profile.inertia() == 0.5D && !profile.canFly(),
                "The registered profile must be used with detected flight: " + profile);
        var parsed = EntityMobilityManager.parse(JsonParser.parseString(
                "{\"a:b\": {\"flightMode\": \"UNSPECIFIED\"}, \"a:c\": {}}").getAsJsonObject());
        helper.assertTrue(parsed.get(ResourceLocation.parse("a:b")).flightMode()
                == EntityMobilityManager.MobilityMode.UNSPECIFIED, "UNSPECIFIED must be read");
        helper.assertTrue(parsed.get(ResourceLocation.parse("a:c")).flightMode()
                == EntityMobilityManager.MobilityMode.DISABLED, "A missing mode must stay DISABLED");
        helper.succeed();
    }

    private static PossessionAbilityManager.Definition parse(String json) {
        return PossessionAbilityManager.parse("test", JsonParser.parseString(json));
    }

    private static void use(Fixture f, String actions) {
        PossessionAbilityManager.replaceDefinitionsForTest(List.of(parse(
                "{\"entities\": [\"minecraft:husk\"], \"ability\": {\"cooldown\": 1, \"actions\": [" + actions + "]}}")));
        resetCooldown(f);
        press(f, PossessionActionPacket.Action.INTERACT);
    }

    private static void press(Fixture f, PossessionActionPacket.Action action) {
        PossessionManager.handleAction(f.player, action);
    }

    private static void resetCooldown(Fixture f) {
        f.host.getPersistentData().remove("RequiemNextHostAttack");
        f.host.getPersistentData().remove("RequiemNextHostInteract");
    }

    private static <T extends Event> void listen(List<Consumer<? extends Event>> listeners, Class<T> type,
                                                 Consumer<T> listener) {
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, type, listener);
        listeners.add(listener);
    }

    private static Fixture possess(GameTestHelper helper, EntityType<? extends Mob> type) {
        floor(helper);
        Mob host = mob(helper, type, new BlockPos(2, 2, 1));
        EntitySoulManager.removeSoul(host);
        ServerPlayer player = player(helper);
        RequiemApi.setSoulState(player, PlayerSoulState.REMNANT);
        RequiemApi.setSoulState(player, PlayerSoulState.VAGRANT);
        helper.getLevel().getEntitiesOfClass(ua.meekeyn.requiemunofficial.common.entity.PlayerShellEntity.class,
                new AABB(player.blockPosition()).inflate(4.0D)).forEach(Entity::discard);
        helper.assertTrue(RequiemApi.tryPossess(player, host), "Possession must succeed");
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        PossessionManager.syncBeta16HostToPlayer(player, host);
        return new Fixture(player, host);
    }

    private static Mob target(GameTestHelper helper, Fixture f) {
        Mob target = mob(helper, EntityType.IRON_GOLEM, new BlockPos(2, 2, 3));
        target.setNoAi(true);
        return target;
    }

    private static Mob mob(GameTestHelper helper, EntityType<? extends Mob> type, BlockPos pos) {
        Mob mob = type.create(helper.getLevel());
        mob.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        helper.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "requiem-api"));
        player.moveTo(helper.absolutePos(new BlockPos(2, 2, 1)), 0.0F, 0.0F);
        return player;
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 7; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y < 7; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    private static void close(Fixture f) {
        RequiemApi.release(f.player);
        f.host.discard();
        for (Mob golem : f.host.level().getEntitiesOfClass(Mob.class, f.host.getBoundingBox().inflate(6.0D))) {
            golem.discard();
        }
    }

    private record Fixture(ServerPlayer player, Mob host) {
    }
}
