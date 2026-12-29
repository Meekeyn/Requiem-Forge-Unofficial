package ua.meekeyn.requiemunofficial.common.hook;

import net.minecraftforge.event.TickEvent;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Function;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.api.AbilityKey;
import ua.meekeyn.requiemunofficial.api.PlayerSoulState;
import ua.meekeyn.requiemunofficial.api.event.PossessedActionEvent;
import ua.meekeyn.requiemunofficial.api.event.PossessionAttemptEvent;
import ua.meekeyn.requiemunofficial.api.event.PossessionEndedEvent;
import ua.meekeyn.requiemunofficial.api.event.PossessionStartedEvent;
import ua.meekeyn.requiemunofficial.api.event.SoulStateChangedEvent;
import ua.meekeyn.requiemunofficial.common.soul.SoulState;

/**
 * Публікація подій публічного API; решта коду не створює їх напряму.
 *
 * <p>Скасовувані події публікуються одразу. Сповіщення про вже зроблені зміни чекають кінця тіку: вони виникають
 * посеред довших операцій (зцілення, смерть тіла, респавн), і слухач, що змінює стан, зламав би їх.
 */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class ApiEvents {

    private static final Queue<Notification> NOTIFICATIONS = new ArrayDeque<>();

    private ApiEvents() {
    }

    public static PossessionAttemptEvent possessionAttempt(ServerPlayer player,
                                                           LivingEntity target,
                                                           PossessionAttemptEvent.Phase phase) {
        PossessionAttemptEvent event = new PossessionAttemptEvent(player, target, phase);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static boolean isActionCancelled(ServerPlayer player, LivingEntity host, AbilityKey key) {
        return MinecraftForge.EVENT_BUS.post(new PossessedActionEvent(player, host, key));
    }

    public static void possessionStarted(ServerPlayer player, LivingEntity host, boolean transfer) {
        enqueue(player, current -> new PossessionStartedEvent(current, host, transfer));
    }

    public static void possessionEnded(ServerPlayer player, @Nullable LivingEntity host, boolean transfer) {
        enqueue(player, current -> new PossessionEndedEvent(current, host, transfer));
    }

    public static void soulStateChanged(ServerPlayer player, SoulState oldState, SoulState newState) {
        if (oldState != newState) {
            enqueue(player, current -> new SoulStateChangedEvent(
                    current,
                    PlayerSoulState.valueOf(oldState.name()),
                    PlayerSoulState.valueOf(newState.name())
            ));
        }
    }

    private static void enqueue(ServerPlayer player, Function<ServerPlayer, Event> factory) {
        NOTIFICATIONS.add(new Notification(player, factory));
    }

    /** Публікує накопичене; події, спричинені слухачами, чекають наступного разу, тож циклу не буде. */
    public static void flush() {
        for (int remaining = NOTIFICATIONS.size(); remaining > 0; remaining--) {
            Notification notification = NOTIFICATIONS.poll();
            if (notification == null) {
                return;
            }
            // Після респавну сутність гравця вже інша.
            ServerPlayer player = notification.player();
            ServerPlayer current = player.server.getPlayerList().getPlayer(player.getUUID());
            MinecraftForge.EVENT_BUS.post(notification.factory().apply(current == null ? player : current));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        flush();
    }

    /** До збереження даних гравця, щоб доповнення встигли записати свої. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        flush();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerStopping(ServerStoppingEvent event) {
        flush();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        NOTIFICATIONS.clear();
    }

    private record Notification(ServerPlayer player, Function<ServerPlayer, Event> factory) {
    }
}
