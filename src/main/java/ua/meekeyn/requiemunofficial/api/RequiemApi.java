package ua.meekeyn.requiemunofficial.api;

import java.util.List;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.common.possession.PlayerBodyMovement;
import ua.meekeyn.requiemunofficial.common.possession.PossessionAbilityManager;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulLifecycleManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;
import ua.meekeyn.requiemunofficial.common.soul.SoulState;

/**
 * Entry point for addons: soul state queries and possession control.
 *
 * <p>Only the classes in {@code ua.meekeyn.requiemunofficial.api} and its subpackages are public API; everything else
 * may change without notice. See also {@link PossessionAbilities}, {@link PossessionMobility} and the events in
 * {@code api.event}, which are posted on {@code MinecraftForge.EVENT_BUS}.
 *
 * <p>Methods taking a {@link Player} also work on the client, but only for the local player: the soul state of other
 * players is not synced. Methods that change something must be called on the server thread and throw
 * {@link IllegalStateException} otherwise.
 */
public final class RequiemApi {

    private RequiemApi() {
    }

    public static PlayerSoulState getSoulState(Player player) {
        return toApi(SoulManager.getState(player));
    }

    /** Whether the player's soul survives death: {@link PlayerSoulState#REMNANT} or {@link PlayerSoulState#VAGRANT}. */
    public static boolean isRemnant(Player player) {
        return SoulManager.getState(player) != SoulState.MORTAL;
    }

    /** Whether the player is outside their own body, either as a free ghost or possessing a mob. */
    public static boolean isVagrant(Player player) {
        return SoulManager.getState(player) == SoulState.VAGRANT;
    }

    /** Whether the player is a free, incorporeal ghost: vagrant and not possessing anything. */
    public static boolean isGhost(Player player) {
        return isVagrant(player) && !isPossessing(player);
    }

    /** Whether the player is possessing a mob. Stays {@code true} while the host is still loading after a login. */
    public static boolean isPossessing(Player player) {
        return PossessionManager.isPossessing(player);
    }

    /** The mob possessed by the player, or {@code null} if there is none or it is not loaded. */
    @Nullable
    public static LivingEntity getPossessedHost(ServerPlayer player) {
        return PossessionManager.findPossessedHost(player);
    }

    /** The player possessing this mob, or {@code null}. Server side only: always {@code null} on the client. */
    @Nullable
    public static ServerPlayer getPossessor(LivingEntity host) {
        if (!(host.level() instanceof ServerLevel level)) {
            return null;
        }
        UUID possessorId = PossessionManager.getPossessorId(host);
        ServerPlayer possessor = possessorId == null ? null : PossessionManager.getActivePossessor(level, possessorId);
        return possessor != null && host.getUUID().equals(SoulManager.getPossessedEntityId(possessor))
                ? possessor
                : null;
    }

    /** All free ghosts (see {@link #isGhost}) in a level, including those in creative or spectator mode. */
    public static List<ServerPlayer> getGhosts(ServerLevel level) {
        return level.players().stream().filter(RequiemApi::isGhost).toList();
    }

    /** All free ghosts (see {@link #isGhost}) on the server, including those in creative or spectator mode. */
    public static List<ServerPlayer> getGhosts(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(RequiemApi::isGhost).toList();
    }

    /**
     * Whether the entity is the body the player possesses. Works on both sides; on the client only for the local
     * player. To get the body itself use {@link #getPossessedHost(ServerPlayer)} on the server and
     * {@link ua.meekeyn.requiemunofficial.api.client.RequiemClientApi#getPossessedHost()} on the client.
     */
    public static boolean isHostOf(Player player, LivingEntity entity) {
        return entity.getUUID().equals(SoulManager.getPossessedEntityId(player));
    }

    /**
     * Whether the player is flying in a possessed body that can fly. Works on the server and for the local player on
     * the client. A body that always flies (forced flight) does not set this; creative flight does not either.
     */
    public static boolean isFlying(Player player) {
        return PlayerBodyMovement.isFlying(player);
    }

    /**
     * Makes a possessed mob keep {@code target} as its AI target for {@code ticks}. The mod removes every other target
     * of a possessed body, so a plain {@code Mob#setTarget} does not work. Use it for attacks that the mob's own code
     * finishes later: a delayed melee hit, a gaze or a breath aimed at the target.
     *
     * @return {@code false} if the mob is not possessed or the possessor may not affect the target
     * @throws IllegalArgumentException if {@code ticks} is not between 1 and 72000
     */
    public static boolean holdTarget(LivingEntity host, LivingEntity target, int ticks) {
        if (ticks < 1 || ticks > 72000) {
            throw new IllegalArgumentException("ticks must be between 1 and 72000: " + ticks);
        }
        ServerPlayer possessor = getPossessor(host);
        if (possessor == null) {
            return false;
        }
        requireServerThread(possessor);
        if (target.level() != host.level() || !PossessionAbilityManager.canAffect(possessor, host, target)) {
            return false;
        }
        PossessionManager.holdTarget(host, target, ticks);
        return true;
    }

    /**
     * Tells the mod that a possessed body attacked a monster, so that the monster fights back. Call it when your
     * ability damages a mob through the mod's own code rather than as damage dealt by the body. Does nothing for
     * entities that are not monsters or if the mob is not possessed.
     */
    public static void provoke(LivingEntity host, LivingEntity target) {
        ServerPlayer possessor = getPossessor(host);
        if (possessor != null) {
            requireServerThread(possessor);
            PossessionManager.markProvokedByPossessedHost(host, target);
        }
    }

    /**
     * Makes a ghost possess a mob at once, under the same rules as in-game possession except for distance: the player
     * must be a living, non-spectator ghost and the target a soulless mob in the same level that can be possessed. Posts
     * {@link ua.meekeyn.requiemunofficial.api.event.PossessionAttemptEvent}. If the target is the player's own body,
     * the player returns to it instead. The player is told in chat why a possession failed.
     *
     * @return whether the player now has the body
     */
    public static boolean tryPossess(ServerPlayer player, LivingEntity target) {
        requireServerThread(player);
        if (!player.isAlive() || player.isSpectator() || player.hasDisconnected()
                || target.level() != player.level()) {
            return false;
        }
        return PossessionManager.tryPossess(player, target);
    }

    /**
     * Makes the player leave the mob they possess and become a free ghost next to it, ignoring the usual conditions
     * (such as the Emancipation effect).
     *
     * @return {@code false} if the player was not possessing anything
     */
    public static boolean release(ServerPlayer player) {
        requireServerThread(player);
        if (!PossessionManager.isPossessing(player)) {
            return false;
        }
        PossessionManager.release(player, PossessionManager.findPossessedHost(player));
        return true;
    }

    /**
     * Changes the soul state of a player the way the mod itself does:
     * <ul>
     * <li>{@code MORTAL}: ends any possession, removes the player's empty body and makes them an ordinary player where
     * they are. The items in that body go to the player, or to the ground if there is no room. A body that is not
     * loaded stays in the world with its items;</li>
     * <li>{@code REMNANT}: a mortal becomes a remnant in place. A vagrant returns to their own body, which must exist
     * and be loaded;</li>
     * <li>{@code VAGRANT}: the player leaves their body behind as a shell. A mortal becomes a remnant first, which is
     * a separate transition with its own event.</li>
     * </ul>
     *
     * @return whether the player is in the requested state afterwards
     */
    public static boolean setSoulState(ServerPlayer player, PlayerSoulState state) {
        requireServerThread(player);
        SoulState current = SoulManager.getState(player);
        if (toApi(current) == state) {
            return true;
        }
        switch (state) {
            case MORTAL -> SoulLifecycleManager.makeMortal(player, true);
            case REMNANT -> {
                if (current == SoulState.MORTAL) {
                    SoulLifecycleManager.makeRemnant(player);
                } else {
                    SoulLifecycleManager.returnToShell(player);
                }
            }
            case VAGRANT -> {
                if (current == SoulState.MORTAL) {
                    SoulLifecycleManager.makeRemnant(player);
                }
                SoulLifecycleManager.splitPlayer(player);
            }
        }
        return getSoulState(player) == state;
    }

    private static PlayerSoulState toApi(SoulState state) {
        return switch (state) {
            case MORTAL -> PlayerSoulState.MORTAL;
            case REMNANT -> PlayerSoulState.REMNANT;
            case VAGRANT -> PlayerSoulState.VAGRANT;
        };
    }

    private static void requireServerThread(ServerPlayer player) {
        if (!player.server.isSameThread()) {
            throw new IllegalStateException("Requiem API must be called on the server thread");
        }
    }
}
