package ua.meekeyn.requiemunofficial.common.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioDropsEvent;
import top.theillusivec4.curios.api.event.DropRulesEvent;
import top.theillusivec4.curios.api.type.capability.ICurio.DropRule;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig;
import ua.meekeyn.requiemunofficial.common.util.ItemNbt;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Всё, что напрямую использует классы Curios. Не трогать, если Curios не загружен. */
final class CuriosBridge {

    private static final String ID = "Id";
    private static final String SLOT = "Slot";
    private static final String COSMETIC = "Cosmetic";
    private static final String STACK = "Stack";

    private CuriosBridge() {
    }

    static ListTag take(ServerPlayer player) {
        ListTag result = new ListTag();
        Optional<ICuriosItemHandler> handler = CuriosApi.getCuriosInventory(player);
        if (handler.isEmpty()) {
            return result;
        }
        for (var entry : handler.get().getCurios().entrySet()) {
            ICurioStacksHandler stacksHandler = entry.getValue();
            takeFrom(result, entry.getKey(), stacksHandler.getStacks(), false);
            if (stacksHandler.hasCosmetic()) {
                takeFrom(result, entry.getKey(), stacksHandler.getCosmeticStacks(), true);
            }
        }
        return result;
    }

    private static void takeFrom(ListTag out, String identifier, IDynamicStackHandler stacks, boolean cosmetic) {
        for (int slot = 0; slot < stacks.getSlots(); slot++) {
            ItemStack stack = stacks.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString(ID, identifier);
            tag.putInt(SLOT, slot);
            tag.putBoolean(COSMETIC, cosmetic);
            tag.put(STACK, ItemNbt.write(stack));
            out.add(tag);
            // setStackInSlot срабатывает как обычное снятие предмета (onUnequip, синхронизация).
            stacks.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    static void give(ServerPlayer player, ListTag entries) {
        Optional<ICuriosItemHandler> handler = CuriosApi.getCuriosInventory(player);
        for (Tag raw : entries) {
            CompoundTag entry = (CompoundTag) raw;
            ItemStack stack = ItemNbt.read(entry.getCompound(STACK));
            if (stack.isEmpty()) {
                continue;
            }
            if (handler.isPresent() && placeBack(handler.get(), entry, stack)) {
                continue;
            }
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }

    private static boolean placeBack(ICuriosItemHandler handler, CompoundTag entry, ItemStack stack) {
        Optional<ICurioStacksHandler> stacksHandler = handler.getStacksHandler(entry.getString(ID));
        if (stacksHandler.isEmpty()) {
            return false;
        }
        boolean cosmetic = entry.getBoolean(COSMETIC);
        IDynamicStackHandler stacks = cosmetic && stacksHandler.get().hasCosmetic()
                ? stacksHandler.get().getCosmeticStacks()
                : stacksHandler.get().getStacks();
        int preferred = entry.getInt(SLOT);
        if (preferred < stacks.getSlots() && stacks.getStackInSlot(preferred).isEmpty()) {
            stacks.setStackInSlot(preferred, stack);
            return true;
        }
        for (int slot = 0; slot < stacks.getSlots(); slot++) {
            if (stacks.getStackInSlot(slot).isEmpty()) {
                stacks.setStackInSlot(slot, stack);
                return true;
            }
        }
        return false;
    }

    static ListTag dropByRules(ServerLevel level, Vec3 pos, LivingEntity wearer, ServerPlayer handlerOwner,
                               ListTag entries, DamageSource source, boolean keep) {
        boolean respect = RequiemConfig.CURIOS_RESPECT_DROP_RULES.get();
        ICuriosItemHandler handler = handlerOwner == null ? null
                : CuriosApi.getCuriosInventory(handlerOwner).orElse(null);
        DropRulesEvent rulesEvent = null;
        if (respect && handler != null) {
            rulesEvent = new DropRulesEvent(handlerOwner, handler, source, 0, true);
            NeoForge.EVENT_BUS.post(rulesEvent);
        }

        ListTag kept = new ListTag();
        List<ItemEntity> drops = new ArrayList<>();
        for (Tag raw : entries) {
            CompoundTag entry = (CompoundTag) raw;
            ItemStack stack = ItemNbt.read(entry.getCompound(STACK));
            if (stack.isEmpty()) {
                continue;
            }
            DropRule rule = respect ? resolveRule(entry, stack, wearer, handler, rulesEvent, source)
                    : DropRule.ALWAYS_DROP;
            if (respect && rule == DropRule.DEFAULT && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
                rule = DropRule.DESTROY;
            }
            if (rule == DropRule.DESTROY) {
                continue;
            }
            if (rule == DropRule.ALWAYS_DROP || (rule == DropRule.DEFAULT && !keep)) {
                ItemEntity item = new ItemEntity(level, pos.x, pos.y + 0.0625D, pos.z, stack);
                item.setPickUpDelay(40);
                drops.add(item);
            } else {
                kept.add(entry.copy());
            }
        }
        if (!drops.isEmpty()) {
            boolean cancelled = false;
            if (respect && handler != null) {
                // Слушатели CurioDropsEvent вправе изменить список или забрать выпавшее себе (cancel).
                CurioDropsEvent dropsEvent = new CurioDropsEvent(handlerOwner, handler, source, drops, 0, true);
                cancelled = NeoForge.EVENT_BUS.post(dropsEvent).isCanceled();
            }
            if (!cancelled) {
                drops.forEach(level::addFreshEntity);
            }
        }
        return kept;
    }

    private static DropRule resolveRule(CompoundTag entry, ItemStack stack, LivingEntity wearer,
                                        ICuriosItemHandler handler, DropRulesEvent rulesEvent, DamageSource source) {
        String identifier = entry.getString(ID);
        SlotContext context = new SlotContext(identifier, wearer, entry.getInt(SLOT), entry.getBoolean(COSMETIC), true);
        DropRule rule = CuriosApi.getCurio(stack)
                .map(curio -> curio.getDropRule(context, source, 0, true))
                .orElse(DropRule.DEFAULT);
        if (rulesEvent != null) {
            for (var override : rulesEvent.getOverrides()) {
                if (override.getA().test(stack)) {
                    rule = override.getB();
                    break;
                }
            }
        }
        if (rule == DropRule.DEFAULT && handler != null) {
            rule = handler.getStacksHandler(identifier).map(ICurioStacksHandler::getDropRule).orElse(DropRule.DEFAULT);
        }
        return rule;
    }
}
