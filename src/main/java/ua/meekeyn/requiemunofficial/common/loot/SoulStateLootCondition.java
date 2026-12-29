package ua.meekeyn.requiemunofficial.common.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulState;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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
        return Set.of(this.entity.getParam());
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

        static final Codec<Check> CODEC = Codec.STRING.comapFlatMap(Check::byName,
                check -> check.name().toLowerCase(Locale.ROOT));

        private static DataResult<Check> byName(String name) {
            try {
                return DataResult.success(valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                return DataResult.error(() -> "Unknown soul state '" + name
                        + "', expected one of mortal, remnant, corporeal, ethereal, free_soul, possessing");
            }
        }
    }

    /** Приймає і "state", і "states"; щонайменше один із них обов'язковий. */
    public static final MapCodec<SoulStateLootCondition> CODEC = RecordCodecBuilder.<Raw>mapCodec(instance -> instance.group(
                    LootContext.EntityTarget.CODEC.optionalFieldOf("entity", LootContext.EntityTarget.THIS).forGetter(Raw::entity),
                    Check.CODEC.optionalFieldOf("state").forGetter(Raw::state),
                    Check.CODEC.listOf().optionalFieldOf("states", List.of()).forGetter(Raw::states)
            ).apply(instance, Raw::new))
            .flatXmap(SoulStateLootCondition::fromRaw, condition -> DataResult.success(
                    new Raw(condition.entity, Optional.empty(), List.copyOf(condition.checks))));

    private record Raw(LootContext.EntityTarget entity, Optional<Check> state, List<Check> states) {
    }

    private static DataResult<SoulStateLootCondition> fromRaw(Raw raw) {
        Set<Check> checks = EnumSet.noneOf(Check.class);
        raw.state().ifPresent(checks::add);
        checks.addAll(raw.states());
        return checks.isEmpty()
                ? DataResult.error(() -> "requiem:soul_state needs \"state\" or \"states\"")
                : DataResult.success(new SoulStateLootCondition(raw.entity(), checks));
    }
}
