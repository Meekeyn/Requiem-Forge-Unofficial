package ua.meekeyn.requiemunofficial.common.soul;

import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import ua.meekeyn.requiemunofficial.common.hook.ApiEvents;
import ua.meekeyn.requiemunofficial.common.network.ModNetwork;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

import java.util.UUID;
import net.minecraft.core.BlockPos;

public final class SoulManager {

    private SoulManager() {
    }

    public static PlayerSoulData get(Player player) {
        PlayerSoulData data = new PlayerSoulData();

        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            // Копіює дані з capability у тимчасовий контейнер для читання
            data.setSoulPower(soul.getSoulPower());
            data.setIchorLevel(soul.getIchorLevel());
            data.setState(soul.getState());
        });

        return data;
    }

    public static int getSoulPower(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .map(IPlayerSoul::getSoulPower)
                .orElse(0);
    }

    public static int getIchorLevel(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .map(IPlayerSoul::getIchorLevel)
                .orElse(0);
    }

    public static void addSoul(Player player, int amount) {
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            // Додає силу душі безпосередньо в capability
            soul.addSoulPower(amount);
        });
        sync(player);
    }

    public static void addIchor(Player player, int amount) {
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            // Додає іхор безпосередньо в capability
            soul.addIchorLevel(amount);
        });
        sync(player);
    }

    public static void setSoul(Player player, int amount) {
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            // Встановлює точне значення сили душі
            soul.setSoulPower(amount);
        });
        sync(player);
    }

    public static void setIchor(Player player, int amount) {
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            // Встановлює точне значення іхору
            soul.setIchorLevel(amount);
        });
        sync(player);
    }

    public static SoulState getState(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .map(IPlayerSoul::getState)
                .orElse(SoulState.MORTAL);
    }

    public static void setState(Player player, SoulState state) {
        SoulState previous = getState(player);
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> soul.setState(state));
        sync(player);
        if (player instanceof ServerPlayer serverPlayer) {
            VagrantEvents.refreshAfterSoulStateChange(serverPlayer);
            ApiEvents.soulStateChanged(serverPlayer, previous, getState(player));
        }
    }

    /**
     * Soul form = the player's soul is outside their own body: VAGRANT (free soul or
     * possessing a mob) or a legacy REMNANT that still carries a possessed entity id.
     * A REMNANT in their own body and MORTAL players are physical and stay visible.
     */
    public static boolean isSoulForm(Player player) {
        SoulState state = getState(player);
        return state == SoulState.VAGRANT
                || state == SoulState.REMNANT && getPossessedEntityId(player) != null;
    }

    public static UUID getPossessedEntityId(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .resolve()
                .map(IPlayerSoul::getPossessedEntityId)
                .orElse(null);
    }

    public static void setPossessedEntity(Player player, UUID entityId) {
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            soul.setPossessedEntityId(entityId);
        });
        sync(player);
    }

    public static void clearPossession(Player player) {
        UUID hostId = getPossessedEntityId(player);
        clearPossessionSilently(player);
        if (hostId != null && player instanceof ServerPlayer serverPlayer) {
            ApiEvents.possessionEnded(serverPlayer, PossessionManager.findPossessedHost(serverPlayer, hostId), false);
        }
    }

    /** Без події API про кінець вселення: її надсилає викликач. */
    public static void clearPossessionSilently(Player player) {
        SoulState previous = getState(player);
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(soul -> {
            boolean wasLegacyRemnantPossession = soul.getPossessedEntityId() != null
                    && soul.getState() == SoulState.REMNANT;
            soul.clearPossessedEntityId();
            if (wasLegacyRemnantPossession) {
                soul.setState(SoulState.VAGRANT);
            }
        });
        sync(player);
        if (player instanceof ServerPlayer serverPlayer) {
            ApiEvents.soulStateChanged(serverPlayer, previous, getState(player));
        }
    }

    public static UUID getPlayerShellId(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .resolve()
                .map(IPlayerSoul::getPlayerShellId)
                .orElse(null);
    }

    public static void setPlayerShell(Player player, UUID shellId) {
        player.getCapability(ModCapabilities.PLAYER_SOUL)
                .ifPresent(soul -> soul.setPlayerShellId(shellId));
        sync(player);
    }

    public static void clearPlayerShell(Player player) {
        player.getCapability(ModCapabilities.PLAYER_SOUL)
                .ifPresent(IPlayerSoul::clearPlayerShellId);
        sync(player);
    }

    public static void setResurrectionPoint(Player player, String dimension, BlockPos pos) {
        player.getCapability(ModCapabilities.PLAYER_SOUL)
                .ifPresent(soul -> soul.setResurrectionPoint(dimension, pos));
        sync(player);
    }

    public static String getResurrectionDimension(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .resolve()
                .map(IPlayerSoul::getResurrectionDimension)
                .orElse("");
    }

    public static BlockPos getResurrectionPos(Player player) {
        return player.getCapability(ModCapabilities.PLAYER_SOUL)
                .resolve()
                .map(IPlayerSoul::getResurrectionPos)
                .orElse(null);
    }

    public static void clearResurrectionPoint(Player player) {
        player.getCapability(ModCapabilities.PLAYER_SOUL).ifPresent(IPlayerSoul::clearResurrectionPoint);
        sync(player);
    }

    public static void sync(Player player) {
        if (player instanceof ServerPlayer serverPlayer
                && serverPlayer.connection != null
                && serverPlayer.connection.connection != null) {
            ModNetwork.sendSoulData(serverPlayer);
        }
    }
}
