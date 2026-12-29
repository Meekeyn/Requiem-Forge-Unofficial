package ua.meekeyn.requiemunofficial.common.compat;

import java.util.function.Consumer;

import net.minecraftforge.fml.ModList;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.common.compat.alexsmobs.AlexsMobsAbilities;
import ua.meekeyn.requiemunofficial.common.compat.borninchaos.BornInChaosAbilities;
import ua.meekeyn.requiemunofficial.common.compat.grimoireofgaia.GrimoireOfGaiaAbilities;
import ua.meekeyn.requiemunofficial.common.compat.hmag.HmagAbilities;
import ua.meekeyn.requiemunofficial.common.compat.iceandfire.IceAndFireAbilities;
import ua.meekeyn.requiemunofficial.common.compat.mowziesmobs.MowziesMobsAbilities;

/** Єдине місце, де вмикається Java-сумісність із модами; кожен мод має свій клас і реєструється, лише якщо є. */
public final class CompatAbilities {

    private CompatAbilities() {
    }

    public static void registerAll() {
        register("born_in_chaos_v1", BornInChaosAbilities::register);
        register("mowziesmobs", MowziesMobsAbilities::register);
        register("iceandfire", IceAndFireAbilities::register);
        register("grimoireofgaia", GrimoireOfGaiaAbilities::register);
        register("hmag", HmagAbilities::register);
        register("alexsmobs", AlexsMobsAbilities::register);
    }

    private static void register(String modId, Consumer<CompatRegistrar> registration) {
        if (!ModList.get().isLoaded(modId)) {
            return;
        }
        try {
            registration.accept(new CompatRegistrar(modId));
        } catch (RuntimeException | LinkageError exception) {
            RequiemUnofficial.LOGGER.error("Cannot set up possession abilities for {}", modId, exception);
        }
    }
}
