package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraftforge.event.TickEvent;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.server.ServerStoppingEvent;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;

/** Блоки здібностей, що самі зникають. Не зберігаються: під час зупинки сервера прибираються всі. */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
final class TemporaryBlocks {

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private TemporaryBlocks() {
    }

    static void track(ServerLevel level, BlockPos pos, BlockState state, int lifetime) {
        ENTRIES.add(new Entry(level, pos, state, level.getGameTime() + lifetime));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // Вивантажені чанки чекають на повернення.
        ENTRIES.removeIf(entry -> entry.level().getGameTime() >= entry.expires()
                && entry.level().isLoaded(entry.pos()) && entry.remove());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ENTRIES.forEach(Entry::remove);
        ENTRIES.clear();
    }

    private record Entry(ServerLevel level, BlockPos pos, BlockState state, long expires) {
        boolean remove() {
            // Гравець міг уже зламати або замінити блок.
            if (level.getBlockState(pos).is(state.getBlock())) {
                level.removeBlock(pos, false);
            }
            return true;
        }
    }
}
