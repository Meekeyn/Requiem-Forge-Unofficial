package ua.meekeyn.requiemunofficial.common.loot;

import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulState;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Условие {@code requiem:soul_state} — различает состояния души игрока в предикатах датапаков.
 * JSON: {@code {"condition": "requiem:soul_state", "entity": "this", "state": "free_soul"}}
 * или {@code "states": ["mortal", "remnant"]} (достаточно совпадения с любым).
 *
 * <p>Состояния: {@code mortal} (смертный), {@code remnant} (реликт в собственном теле), {@code corporeal}
 * (любой игрок в теле: mortal или remnant), {@code ethereal} (душа вне тела: свободная или в чужом теле),
 * {@code free_soul} (свободная душа-бродяга), {@code possessing} (душа управляет чужим телом).</p>
 */
public class SoulStateLootCondition implements LootItemCondition {
    private final LootContext.EntityTarget entity;
    private final Set<Check> checks;

    public SoulStateLootCondition(LootContext.EntityTarget entity, Set<Check> checks) {
        this.entity = entity;
        this.checks = checks;
    }

    @Override
    public LootItemConditionType getType() {
        return RequiemLootConditions.SOUL_STATE.get();
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return ImmutableSet.of(this.entity.getParam());
    }

    @Override
    public boolean test(LootContext context) {
        if (!(context.getParamOrNull(this.entity.getParam()) instanceof Player player)) {
            return false;
        }
        for (Check check : this.checks) {
            if (check.matches(player)) {
                return true;
            }
        }
        return false;
    }

    public enum Check {
        MORTAL(player -> SoulManager.getState(player) == SoulState.MORTAL),
        REMNANT(player -> SoulManager.getState(player) == SoulState.REMNANT),
        CORPOREAL(player -> SoulManager.getState(player) != SoulState.VAGRANT),
        ETHEREAL(player -> SoulManager.getState(player) == SoulState.VAGRANT),
        FREE_SOUL(player -> SoulManager.getState(player) == SoulState.VAGRANT
                && SoulManager.getPossessedEntityId(player) == null),
        POSSESSING(player -> SoulManager.getPossessedEntityId(player) != null);

        private final java.util.function.Predicate<Player> test;

        Check(java.util.function.Predicate<Player> test) {
            this.test = test;
        }

        public boolean matches(Player player) {
            return this.test.test(player);
        }

        public static Check byName(String name) {
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new com.google.gson.JsonSyntaxException("Unknown soul state '" + name
                        + "', expected one of mortal, remnant, corporeal, ethereal, free_soul, possessing");
            }
        }
    }

    public static class Serializer implements net.minecraft.world.level.storage.loot.Serializer<SoulStateLootCondition> {
        @Override
        public void serialize(JsonObject json, SoulStateLootCondition condition, JsonSerializationContext ctx) {
            json.add("entity", ctx.serialize(condition.entity));
            JsonArray states = new JsonArray();
            for (Check check : condition.checks) {
                states.add(check.name().toLowerCase(Locale.ROOT));
            }
            json.add("states", states);
        }

        @Override
        public SoulStateLootCondition deserialize(JsonObject json, JsonDeserializationContext ctx) {
            Set<Check> checks = EnumSet.noneOf(Check.class);
            if (json.has("state")) {
                checks.add(Check.byName(GsonHelper.getAsString(json, "state")));
            }
            if (json.has("states")) {
                for (JsonElement element : GsonHelper.getAsJsonArray(json, "states")) {
                    checks.add(Check.byName(GsonHelper.convertToString(element, "state")));
                }
            }
            if (checks.isEmpty()) {
                throw new com.google.gson.JsonSyntaxException("requiem:soul_state needs \"state\" or \"states\"");
            }
            LootContext.EntityTarget target = json.has("entity")
                    ? GsonHelper.getAsObject(json, "entity", ctx, LootContext.EntityTarget.class)
                    : LootContext.EntityTarget.THIS;
            return new SoulStateLootCondition(target, checks);
        }
    }
}
