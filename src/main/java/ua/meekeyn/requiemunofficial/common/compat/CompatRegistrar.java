package ua.meekeyn.requiemunofficial.common.compat;

import java.util.function.BiPredicate;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.MobilityProfile;
import ua.meekeyn.requiemunofficial.api.PossessionAbility;
import ua.meekeyn.requiemunofficial.api.PossessionMobility;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;

/**
 * Реєстрація здібностей одного мода; шляхи сутностей без простору імен.
 *
 * <p>Запис тут замінює JSON цього мода з data/requiemunofficial/requiem/possession_abilities для тієї ж клавіші,
 * але поступається стороннім датапакам і публічному API. Відсутня в моді сутність не є помилкою.
 */
public final class CompatRegistrar {

    private final String modId;

    CompatRegistrar(String modId) {
        this.modId = modId;
    }

    public ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(modId, path);
    }

    /** Клавіша атаки; use повертає false, якщо нічого не сталося (кулдаун не починається). */
    public CompatRegistrar attack(String entity, int cooldown, double reach, PossessionAbility ability) {
        PossessionAbilityManager.registerCompat(id(entity), AbilityKey.ATTACK, cooldown, reach, ability);
        return this;
    }

    /** Клавіша здібності. */
    public CompatRegistrar ability(String entity, int cooldown, double reach, PossessionAbility ability) {
        PossessionAbilityManager.registerCompat(id(entity), AbilityKey.ABILITY, cooldown, reach, ability);
        return this;
    }

    /** Профіль руху; діє, лише якщо сутності немає в entity_mobility.json. */
    public CompatRegistrar mobility(String entity, MobilityProfile profile) {
        PossessionMobility.registerProfile(id(entity), profile);
        return this;
    }

    /** (тіло, інша сутність) → true, якщо друга є частиною того самого тіла. */
    public CompatRegistrar sameBody(BiPredicate<LivingEntity, LivingEntity> predicate) {
        PossessionAbilityManager.registerSameBody(predicate);
        return this;
    }
}
