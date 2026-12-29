package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;

import java.util.UUID;

/**
 * Зілля вселеної відьми (ванільної та з Grimoire of Gaia). Відьма готує їх гравцеві в порожню руку (або замість
 * порожньої пляшки), а п'є лише гравець. Зілля лежить у тій комірці, доки його не вип'ють; перекладене чи викинуте
 * зникає, тож накопичити їх не можна, і порожньої пляшки після нього немає. Наступне — після паузи.
 */
@EventBusSubscriber(modid = RequiemUnofficial.MODID)
public final class WitchPotions {
    private static final String MARK = "RequiemWitchPotion";
    private static final String SLOT = "RequiemWitchSlot";
    private static final String PAUSE = "RequiemWitchPause";
    private static final String HELD = "RequiemWitchHeld";
    private static final int PAUSE_TICKS = 100;
    private static final String VANILLA = "minecraft:witch";
    private static final String GAIA = "grimoireofgaia:witch";

    private WitchPotions() {
    }

    @SubscribeEvent
    public static void onWitchTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) {
            return;
        }
        String type = typeOf(mob);
        boolean gaia = GAIA.equals(type);
        if (!gaia && !VANILLA.equals(type)) {
            return;
        }
        UUID possessor = PossessionManager.getPossessorId(mob);
        CompoundTag data = mob.getPersistentData();
        if (possessor == null) {
            if (gaia && data.contains(HELD)) {
                // Після виходу з тіла відьма мода знову готує й п'є зілля сама.
                data.remove(HELD);
                CompatReflection.call(mob, "setUsingItem", false);
                CompatReflection.call(mob, "setRidingBroom", BuiltInRegistries.ITEM
                        .getKey(mob.getOffhandItem().getItem()).toString().equals("grimoireofgaia:broom"));
            }
            data.remove(SLOT);
            return;
        }
        if (gaia) {
            // Відьма мода нічого не готує, доки «п'є»; так її власна варка вимкнена на весь час вселення.
            data.putBoolean(HELD, true);
            CompatReflection.call(mob, "setUsingItem", true);
            CompatReflection.setField(mob, "usingTime", 1_000_000);
            showBroom(mob);
        }
        Player player = mob.level().getPlayerByUUID(possessor);
        if (player != null) {
            serve(mob, player, data);
        }
    }

    /** Сам мод малює мітлу лише коли вона в лівій руці; у тілі гравця годиться будь-яка. */
    private static void showBroom(Mob mob) {
        boolean broom = EntityMobilityManager.holdsBroom(mob);
        if (!Boolean.valueOf(broom).equals(CompatReflection.get(mob, "isRidingBroom"))) {
            CompatReflection.call(mob, "setRidingBroom", broom);
        }
    }

    private static void serve(Mob mob, Player player, CompoundTag data) {
        long now = mob.level().getGameTime();
        if (data.contains(SLOT)) {
            if (!isWitchPotion(player.getInventory().getItem(data.getInt(SLOT)))) {
                remove(player);
                data.remove(SLOT);
                data.putLong(PAUSE, now + PAUSE_TICKS);
            }
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (now < data.getLong(PAUSE) || !held.isEmpty() && !held.is(Items.GLASS_BOTTLE)) {
            return;
        }
        Potion potion = choose(mob, player);
        if (potion == null) {
            return;
        }
        ItemStack stack = PotionUtils.setPotion(new ItemStack(Items.POTION), potion);
        stack.getOrCreateTag().putBoolean(MARK, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        data.putInt(SLOT, player.getInventory().selected);
        player.getPersistentData().putBoolean(MARK, true);
    }

    /** Ті самі умови й шанси за тік, що у ванільної відьми; здоров'я — тіла, решта — гравця в ньому. */
    @Nullable
    private static Potion choose(Mob mob, Player player) {
        RandomSource random = mob.getRandom();
        if (random.nextFloat() < 0.15F && player.isEyeInFluid(FluidTags.WATER)
                && !player.hasEffect(MobEffects.WATER_BREATHING)) {
            return Potions.WATER_BREATHING;
        }
        if (random.nextFloat() < 0.15F && !player.hasEffect(MobEffects.FIRE_RESISTANCE) && (player.isOnFire()
                || player.getLastDamageSource() != null && player.getLastDamageSource().is(DamageTypeTags.IS_FIRE))) {
            return Potions.FIRE_RESISTANCE;
        }
        if (random.nextFloat() < 0.05F && mob.getHealth() < mob.getMaxHealth()) {
            return Potions.HEALING;
        }
        LivingEntity target = player.getLastHurtMob();
        if (random.nextFloat() < 0.5F && target != null && target.isAlive()
                && player.tickCount - player.getLastHurtMobTimestamp() < 100
                && !player.hasEffect(MobEffects.MOVEMENT_SPEED) && target.distanceToSqr(player) > 121.0D) {
            return Potions.SWIFTNESS;
        }
        return null;
    }

    private static String typeOf(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    private static boolean isWitchPotion(ItemStack stack) {
        return stack.is(Items.POTION) && stack.hasTag() && stack.getTag().contains(MARK);
    }

    /** Прибирає зілля відьми звідусіль, куди його можна перекласти: інвентар, курсор, відкритий контейнер. */
    private static void remove(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isWitchPotion(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        if (isWitchPotion(player.containerMenu.getCarried())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        for (Slot slot : player.containerMenu.slots) {
            if (isWitchPotion(slot.getItem())) {
                slot.set(ItemStack.EMPTY);
            }
        }
        player.containerMenu.broadcastChanges();
    }

    @SubscribeEvent
    public static void onPotionDrunk(LivingEntityUseItemEvent.Finish event) {
        if (isWitchPotion(event.getItem())) {
            event.setResultStack(ItemStack.EMPTY);
        }
    }

    @SubscribeEvent
    public static void onPotionDropped(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ItemEntity item && isWitchPotion(item.getItem())) {
            event.setCanceled(true);
        }
    }

    /** Після виходу з відьми її зілля не лишаються в гравця. */
    @SubscribeEvent
    public static void onOwnerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player) || !player.getPersistentData().getBoolean(MARK)) {
            return;
        }
        UUID hostId = SoulManager.getPossessedEntityId(player);
        Entity host = hostId == null ? null : player.serverLevel().getEntity(hostId);
        String type = host == null ? "" : typeOf(host);
        if (!type.equals(VANILLA) && !type.equals(GAIA)) {
            remove(player);
            player.getPersistentData().remove(MARK);
        }
    }
}
