package ua.meekeyn.requiemunofficial.common.compat;

import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import ua.meekeyn.requiemunofficial.common.config.EntityTypeMatcher;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig.CuriosHostMode;
import ua.meekeyn.requiemunofficial.common.entity.PlayerShellEntity;
import ua.meekeyn.requiemunofficial.common.util.ModTags;

/**
 * Фасад интеграции с Curios API (и модами поверх него — The Aether и т.п.).
 * Здесь нет ссылок на классы Curios: всё, что их использует, живёт в {@link CuriosBridge} и
 * загружается только когда Curios установлен.
 *
 * <p>Модель: аксессуары принадлежат телу, как основной инвентарь. Душа, покидающая тело, оставляет их в нём
 * (оболочка игрока или хранилище моба); входя в тело, забирает его аксессуары. Тела, которые не могут их носить
 * (режим HUMANOID_ONLY), прячут аксессуары души у себя до выхода.</p>
 */
public final class CuriosCompat {

    public static final String MOD_ID = "curios";

    private CuriosCompat() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /** Аксессуары вообще следуют за телами (Curios установлен и режим не LEGACY). */
    public static boolean isActive() {
        return isLoaded() && RequiemConfig.CURIOS_HOST_MODE.get() != CuriosHostMode.LEGACY;
    }

    /** Может ли это тело носить аксессуары. */
    public static boolean canCarry(LivingEntity body) {
        return switch (RequiemConfig.CURIOS_HOST_MODE.get()) {
            case LEGACY -> false;
            case ALL_MOBS -> true;
            case HUMANOID_ONLY -> body instanceof PlayerShellEntity || canCarry(body.getType());
        };
    }

    public static boolean canCarry(EntityType<?> type) {
        return switch (RequiemConfig.CURIOS_HOST_MODE.get()) {
            case LEGACY -> false;
            case ALL_MOBS -> true;
            case HUMANOID_ONLY -> type.is(ModTags.ACCESSORY_CARRIERS)
                    || EntityTypeMatcher.matches(type, RequiemConfig.EXTRA_ACCESSORY_CARRIERS.get());
        };
    }

    /** Снимает все аксессуары (обычные и косметические) с игрока и возвращает их как NBT-список. */
    public static ListTag take(ServerPlayer player) {
        return isLoaded() ? CuriosBridge.take(player) : new ListTag();
    }

    /** Копия аксессуаров игрока без изменения его инвентаря. */
    public static ListTag copyOf(ServerPlayer player) {
        if (!isLoaded()) {
            return new ListTag();
        }
        ListTag taken = CuriosBridge.take(player);
        CuriosBridge.give(player, taken.copy());
        return taken;
    }

    /** Возвращает аксессуары из списка игроку; что не влезло — идёт в инвентарь или падает у его ног. */
    public static void give(ServerPlayer player, ListTag entries) {
        if (isLoaded() && entries != null && !entries.isEmpty()) {
            CuriosBridge.give(player, entries);
        }
    }

    /**
     * Применяет правила смерти (ICurio#getDropRule, правила слота, DropRulesEvent, проклятие утраты, CurioDropsEvent)
     * к списку аксессуаров и выбрасывает то, что должно выпасть. Возвращает то, что обязано остаться
     * (ALWAYS_KEEP, либо DEFAULT при {@code keep}).
     *
     * @param wearer       тело, которое «носило» аксессуары
     * @param handlerOwner игрок, чей инвентарь Curios служит носителем событий (может быть null)
     */
    public static ListTag dropByRules(ServerLevel level, Vec3 pos, LivingEntity wearer, ServerPlayer handlerOwner,
                                      ListTag entries, DamageSource source, boolean keep) {
        if (!isLoaded() || entries == null || entries.isEmpty()) {
            return new ListTag();
        }
        return CuriosBridge.dropByRules(level, pos, wearer, handlerOwner, entries, source, keep);
    }
}
