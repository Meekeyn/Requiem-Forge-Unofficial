package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraftforge.event.TickEvent;
import java.util.ArrayList;
import java.util.List;

import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityContext;

/** Здібності, що тривають довше за одне натискання: подих, промінь, затримка, хмара. Лише серверний потік. */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class AbilityTasks {

    private static final List<Task> TASKS = new ArrayList<>();

    private AbilityTasks() {
    }

    /** Один крок; false завершує завдання достроково. */
    @FunctionalInterface
    public interface Step {
        boolean run(int elapsedTicks);
    }

    /**
     * Виконує крок одразу і далі кожні interval тіків, доки не мине duration.
     * Зупиняється, щойно гравець залишить тіло або тіло загине.
     */
    public static void whilePossessed(AbilityContext ctx, int duration, int interval, Step step) {
        whilePossessed(ctx, duration, interval, step, null);
    }

    /** onEnd викликається рівно один раз за будь-якого завершення: тут прибирають анімацію чи прапорці тіла. */
    public static void whilePossessed(AbilityContext ctx, int duration, int interval, Step step,
                                      @Nullable Runnable onEnd) {
        start(new Task(ctx, 0, duration, interval, false, step, onEnd));
    }

    /** Одноразова дія через delay тіків, якщо гравець досі в тілі. */
    public static void later(AbilityContext ctx, int delay, Runnable action) {
        TASKS.add(new Task(ctx, Math.max(1, delay), 1, 1, false, elapsed -> {
            action.run();
            return false;
        }, null));
    }

    /** Те, що вже існує у світі окремо від тіла (хмара): триває й після виходу гравця з нього. */
    public static void detached(AbilityContext ctx, int duration, int interval, Step step) {
        start(new Task(ctx, 0, duration, interval, true, step, null));
    }

    private static void start(Task task) {
        if (task.tick()) {
            TASKS.add(task);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (TASKS.isEmpty()) {
            return;
        }
        // Кроки можуть додавати нові завдання, тому обходимо копію.
        List<Task> finished = new ArrayList<>();
        for (Task task : List.copyOf(TASKS)) {
            if (!task.tick()) {
                finished.add(task);
            }
        }
        TASKS.removeAll(finished);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TASKS.clear();
    }

    private static final class Task {
        private final AbilityContext ctx;
        private final int duration;
        private final int interval;
        private final boolean detached;
        private final Step step;
        @Nullable
        private final Runnable onEnd;
        private int delay;
        private int elapsed;

        private Task(AbilityContext ctx, int delay, int duration, int interval, boolean detached, Step step,
                     @Nullable Runnable onEnd) {
            this.ctx = ctx;
            this.delay = delay;
            this.duration = Math.max(1, duration);
            this.interval = Math.max(1, interval);
            this.detached = detached;
            this.step = step;
            this.onEnd = onEnd;
        }

        /** true, якщо завдання має жити далі. */
        private boolean tick() {
            boolean alive = false;
            try {
                alive = advance();
            } catch (RuntimeException | LinkageError exception) {
                RequiemUnofficial.LOGGER.error("Possession ability task of {} failed", ctx.host().getType(), exception);
            }
            if (!alive && onEnd != null) {
                try {
                    onEnd.run();
                } catch (RuntimeException | LinkageError exception) {
                    RequiemUnofficial.LOGGER.error("Cannot finish ability of {}", ctx.host().getType(), exception);
                }
            }
            return alive;
        }

        private boolean advance() {
            boolean valid = detached
                    ? !ctx.player().hasDisconnected() && ctx.host().level() == ctx.player().level()
                    : AbilityEffects.stillPossessed(ctx);
            if (!valid) {
                return false;
            }
            if (delay > 0 && --delay > 0) {
                return true;
            }
            if (elapsed % interval == 0 && !step.run(elapsed)) {
                return false;
            }
            return ++elapsed < duration;
        }
    }
}
