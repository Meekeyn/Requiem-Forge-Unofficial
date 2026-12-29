package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;

import java.util.function.Predicate;

/** Вибух здібності не зачіпає тіло, гравця в ньому та захищених: у 1.20.1 це фільтрується подією. */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class ExplosionFilter {
    private static Predicate<Entity> spare;

    private ExplosionFilter() {
    }

    static void run(Predicate<Entity> allowed, Runnable explosion) {
        Predicate<Entity> previous = spare;
        spare = allowed.negate();
        try {
            explosion.run();
        } finally {
            spare = previous;
        }
    }

    @SubscribeEvent
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (spare != null && !event.getLevel().isClientSide) {
            event.getAffectedEntities().removeIf(spare);
        }
    }
}
