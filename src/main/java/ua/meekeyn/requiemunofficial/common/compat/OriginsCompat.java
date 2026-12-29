package ua.meekeyn.requiemunofficial.common.compat;

import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig.OriginsMode;

/**
 * Интеграция с Origins (Forge-порт Origins/Apoli и любые аддоны, работающие через слои Origins).
 *
 * <p>Как в оригинальном Requiem: Origin принадлежит телу. Когда душа выходит из своего тела (оболочка игрока),
 * Origin и все его способности остаются в оболочке, а игрок становится «бродягой» (origin
 * {@code requiemunofficial:vagrant}, без способностей). Вернувшись в тело, душа получает Origin обратно.
 * Слой {@code requiemunofficial:soul_type} никогда не трогается — он описывает саму душу.</p>
 */
public final class OriginsCompat {

    public static final String MOD_ID = "origins";

    private OriginsCompat() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /** Origin следует за телом (Origins установлен и режим BODY). */
    public static boolean isActive() {
        return isLoaded() && RequiemConfig.ORIGINS_MODE.get() == OriginsMode.BODY;
    }

    /**
     * Душа покидает своё тело: возвращает снимок Origin-ов (для оболочки) и заменяет их у игрока на бродягу.
     * Пустой список — если делать нечего.
     */
    public static ListTag leaveBody(ServerPlayer player) {
        if (!isActive()) {
            return new ListTag();
        }
        OriginsBridge.recordInitialIfMissing(player);
        return OriginsBridge.swapToVagrant(player);
    }

    /** Текущие Origin-ы игрока без изменений (для оболочки-копии). */
    public static ListTag currentOrigins(ServerPlayer player) {
        return isLoaded() ? OriginsBridge.current(player) : new ListTag();
    }

    /** Душа возвращается в тело: выдаёт Origin-ы из снимка. */
    public static void enterBody(ServerPlayer player, ListTag snapshot) {
        if (isLoaded() && snapshot != null && !snapshot.isEmpty()) {
            OriginsBridge.restore(player, snapshot);
        }
    }

    /** Снимок Origin-ов, выбранных игроком в начале (для оболочек без реального тела: команды, лечение). */
    public static ListTag initialOrigins(ServerPlayer player) {
        return isLoaded() ? OriginsBridge.initial(player) : new ListTag();
    }

    /** Запоминает стартовый выбор игрока (вызывается при входе и перед первым выходом из тела). */
    public static void recordInitial(ServerPlayer player) {
        if (isLoaded()) {
            OriginsBridge.recordInitialIfMissing(player);
        }
    }
}
