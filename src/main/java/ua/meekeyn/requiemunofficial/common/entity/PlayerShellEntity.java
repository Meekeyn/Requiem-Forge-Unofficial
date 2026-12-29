package ua.meekeyn.requiemunofficial.common.entity;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import ua.meekeyn.requiemunofficial.common.compat.CuriosCompat;
import ua.meekeyn.requiemunofficial.common.compat.OriginsCompat;
import ua.meekeyn.requiemunofficial.common.config.RequiemConfig;
import ua.meekeyn.requiemunofficial.common.init.ModGameRules;
import ua.meekeyn.requiemunofficial.common.soul.SoulLifecycleManager;

import java.util.Optional;
import java.util.UUID;

public class PlayerShellEntity extends PathfinderMob {

    private static final EntityDataAccessor<Optional<UUID>> OWNER_ID =
            SynchedEntityData.defineId(PlayerShellEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    // Профіль для скіна на клієнті: ім'я та значення властивості "textures" (base64) з GameProfile.
    private static final EntityDataAccessor<String> PROFILE_NAME =
            SynchedEntityData.defineId(PlayerShellEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> PROFILE_TEXTURES =
            SynchedEntityData.defineId(PlayerShellEntity.class, EntityDataSerializers.STRING);
    // Маска шарів скіна власника (PlayerModelPart): вимкнені в меню шари не малюються на оболонці.
    private static final EntityDataAccessor<Byte> SKIN_PARTS =
            SynchedEntityData.defineId(PlayerShellEntity.class, EntityDataSerializers.BYTE);
    private static final String SKIN_PARTS_TAG = "SkinParts";
    private static final String PROFILE_TEXTURES_PROPERTY = "textures";
    private static final String POSSESSED_DATA = "RequiemPossessed";
    private static final String BODY_INVENTORY = "RequiemBodyInventory";
    private static final String BODY_INVENTORY_CAPTURED = "RequiemBodyInventoryCaptured";
    private static final String BODY_SELECTED_SLOT = "RequiemBodySelectedSlot";
    private static final String BODY_CURIOS = "RequiemBodyCurios";
    private static final String BODY_ORIGINS = "RequiemBodyOrigins";
    private static final String DISPLAY_ID = "DisplayId";
    private static final String DISPLAY_NAME = "DisplayName";
    private static final String PROFILE_NAME_TAG = "ProfileName";
    private static final String PROFILE_TEXTURES_TAG = "ProfileTextures";

    private UUID ownerId;
    // Профіль для відображення (скін/ім'я); власник лишається в ownerId, як у beta.16 setDisplayProfile.
    private UUID displayId;
    private String displayName;
    private ListTag bodyInventory = new ListTag();
    private boolean bodyInventoryCaptured;
    private int bodySelectedSlot;
    /** Аксессуары Curios, оставленные душой в теле (см. CuriosCompat). */
    private ListTag bodyCurios = new ListTag();
    /** Origin-ы тела (см. OriginsCompat): душа получает их обратно, вернувшись в тело. */
    private ListTag bodyOrigins = new ListTag();

    public PlayerShellEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.FOLLOW_RANGE, 16.0D);
    }

    public UUID getOwnerId() {
        // На клієнті OWNER_ID несе UUID профілю для скіна; на сервері власник — лише поле ownerId.
        if (this.level().isClientSide) {
            return this.entityData.get(OWNER_ID).orElse(null);
        }
        return ownerId;
    }

    public void setOwner(UUID ownerId, Component ownerName) {
        this.ownerId = ownerId;
        this.displayId = null;
        this.displayName = null;
        this.entityData.set(OWNER_ID, Optional.ofNullable(ownerId));
        this.setCustomName(ownerName.copy());
        this.setCustomNameVisible(true);
        this.setNoAi(true);
        this.setPersistenceRequired();
    }

    public void setDisplayProfile(GameProfile profile) {
        setDisplayProfile(profile.getId(), profile.getName());
        String textures = getTexturesProperty(profile);
        if (textures != null) {
            this.entityData.set(PROFILE_TEXTURES, textures);
        }
    }

    public void setDisplayProfile(UUID id, String name) {
        // Змінюємо лише відображуваний профіль; власник (belongsTo/Owner NBT) не чіпаємо.
        this.displayId = id;
        this.displayName = name;
        syncDisplayId();
        // Текстури попереднього профілю більше не відповідають новому id.
        this.entityData.set(PROFILE_NAME, name == null ? "" : name);
        this.entityData.set(PROFILE_TEXTURES, "");
        if (name != null) {
            this.setCustomName(Component.literal(name));
            this.setCustomNameVisible(true);
        }
    }

    private void syncDisplayId() {
        this.entityData.set(OWNER_ID, Optional.ofNullable(displayId != null ? displayId : ownerId));
    }

    /** Ім'я профілю для скіна (клієнт); порожній рядок, якщо невідоме. */
    public String getProfileName() {
        return this.entityData.get(PROFILE_NAME);
    }

    /** Значення властивості "textures" профілю (base64); порожній рядок, якщо невідоме. */
    public String getProfileTextures() {
        return this.entityData.get(PROFILE_TEXTURES);
    }

    /** Чи керує зараз оболонкою чиясь душа (вселення); лише сервер. */
    public boolean isControlledBySoul() {
        return getPersistentData().getBoolean(POSSESSED_DATA);
    }

    private static String getTexturesProperty(GameProfile profile) {
        for (Property property : profile.getProperties().get(PROFILE_TEXTURES_PROPERTY)) {
            if (property.getValue() != null && !property.getValue().isEmpty()) {
                return property.getValue();
            }
        }
        return null;
    }

    public void captureBody(ServerPlayer player) {
        captureBody(player, true);
    }

    /**
     * @param detach {@code true} - душа покидает тело (аксессуары и Origin остаются в оболочке, у игрока их нет);
     *               {@code false} - оболочка-копия (команда /requiem shell create): игрок ничего не теряет.
     */
    public void captureBody(ServerPlayer player, boolean detach) {
        setOwner(player.getUUID(), player.getDisplayName());
        GameProfile profile = player.getGameProfile();
        this.entityData.set(PROFILE_NAME, profile.getName() == null ? "" : profile.getName());
        String textures = getTexturesProperty(profile);
        this.entityData.set(PROFILE_TEXTURES, textures == null ? "" : textures);
        int skinParts = 0;
        for (net.minecraft.world.entity.player.PlayerModelPart part
                : net.minecraft.world.entity.player.PlayerModelPart.values()) {
            if (player.isModelPartShown(part)) {
                skinParts |= part.getMask();
            }
        }
        this.entityData.set(SKIN_PARTS, (byte) skinParts);
        // Оболонка без AI ніколи не рухається, тож BodyRotationControl не повертає тіло: задаємо поворот явно.
        float yaw = player.getYRot();
        setYRot(yaw);
        setXRot(player.getXRot());
        this.yRotO = yaw;
        this.yBodyRot = yaw;
        this.yBodyRotO = yaw;
        this.yHeadRot = yaw;
        this.yHeadRotO = yaw;
        setHealth(Math.max(1.0F, getMaxHealth() * player.getHealth() / player.getMaxHealth()));
        bodyInventory = player.getInventory().save(new ListTag());
        bodyInventoryCaptured = true;
        bodySelectedSlot = player.getInventory().selected;
        if (CuriosCompat.isActive()) {
            bodyCurios = detach ? CuriosCompat.take(player) : CuriosCompat.copyOf(player);
        }
        if (OriginsCompat.isActive() && RequiemConfig.ORIGINS_SHELLS_KEEP_ORIGIN.get()) {
            bodyOrigins = detach ? OriginsCompat.leaveBody(player) : OriginsCompat.currentOrigins(player);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                setItemSlot(slot, stack.copy());
            }
            setDropChance(slot, 0.0F);
        }
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (!SoulLifecycleManager.isSoulboundEffect(effect.getEffect())) {
                addEffect(new MobEffectInstance(effect));
            }
        }
    }

    public void restoreBody(ServerPlayer player) {
        float healthRatio = getHealth() / getMaxHealth();
        player.setHealth(Math.max(1.0F, player.getMaxHealth() * healthRatio));
        if (hasLiveConnection(player)) {
            player.teleportTo(getX(), getY(), getZ());
        } else {
            player.moveTo(getX(), getY(), getZ(), getYRot(), getXRot());
        }
        player.setYRot(getYRot());
        player.setXRot(getXRot());
        player.setDeltaMovement(getDeltaMovement());
        player.stopUsingItem();
        restoreCapturedInventory(player);
        if (!bodyCurios.isEmpty()) {
            CuriosCompat.give(player, bodyCurios);
            bodyCurios = new ListTag();
        }
        restoreOrigins(player);
        bodyInventory.clear();
        bodyInventoryCaptured = false;
        player.getInventory().selected = bodySelectedSlot;
        restoreBodyEffects(player);
        if (hasLiveConnection(player)) {
            player.inventoryMenu.broadcastChanges();
        }
    }

    /** Віддає гравцеві речі тіла: у свої слоти, якщо вільні, інакше в інвентар або на землю поруч. */
    public void returnInventoryTo(ServerPlayer player) {
        restoreCapturedInventory(player);
        bodyInventory.clear();
        bodyInventoryCaptured = false;
        if (hasLiveConnection(player)) {
            player.inventoryMenu.broadcastChanges();
        }
    }

    public void transferCapturedStacksToSoul(ServerPlayer player, boolean transferAll) {
        ListTag remaining = new ListTag();
        for (Tag rawEntry : bodyInventory) {
            CompoundTag entry = (CompoundTag) rawEntry;
            int slot = Byte.toUnsignedInt(entry.getByte("Slot"));
            ItemStack stack = ItemStack.of(entry);
            if (!stack.isEmpty() && (transferAll || SoulLifecycleManager.isSoulboundStack(stack, slot))) {
                placeSavedStack(player, slot, stack);
                clearEquipmentMirror(slot);
            } else {
                remaining.add(entry.copy());
            }
        }
        bodyInventory = remaining;
        if (!bodyCurios.isEmpty()) {
            ListTag staying = new ListTag();
            ListTag returning = new ListTag();
            for (Tag rawEntry : bodyCurios) {
                CompoundTag entry = (CompoundTag) rawEntry;
                ItemStack stack = ItemStack.of(entry.getCompound("Stack"));
                (transferAll || SoulLifecycleManager.isSoulboundStack(stack, -1) ? returning : staying).add(entry);
            }
            bodyCurios = staying;
            CuriosCompat.give(player, returning);
        }
    }

    /** Возвращает душе Origin тела; для оболочек без реального тела (команды, лечение) берёт стартовый выбор. */
    private void restoreOrigins(ServerPlayer player) {
        if (!OriginsCompat.isActive()) {
            return;
        }
        ListTag origins = bodyOrigins;
        if (origins.isEmpty() && RequiemConfig.ORIGINS_GENERATED_SHELLS_USE_INITIAL.get()) {
            origins = OriginsCompat.initialOrigins(player);
        }
        OriginsCompat.enterBody(player, origins);
        bodyOrigins = new ListTag();
    }

    /** Для оболочек, созданных без реального тела игрока: Origin = стартовый выбор владельца. */
    public void assignInitialOrigins(ServerPlayer owner) {
        if (OriginsCompat.isActive() && RequiemConfig.ORIGINS_GENERATED_SHELLS_USE_INITIAL.get()
                && bodyOrigins.isEmpty()) {
            bodyOrigins = OriginsCompat.initialOrigins(owner);
        }
    }

    public boolean hasCapturedStackMatching(net.minecraft.world.item.Item item) {
        for (Tag rawEntry : bodyInventory) {
            ItemStack stack = ItemStack.of((CompoundTag) rawEntry);
            if (stack.is(item)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasCapturedStackAt(int slot, net.minecraft.world.item.Item item) {
        for (Tag rawEntry : bodyInventory) {
            CompoundTag entry = (CompoundTag) rawEntry;
            if (Byte.toUnsignedInt(entry.getByte("Slot")) == slot
                    && ItemStack.of(entry).is(item)) {
                return true;
            }
        }
        return false;
    }

    public boolean belongsTo(UUID playerId) {
        return playerId != null && playerId.equals(getOwnerId());
    }

    public boolean hasCapturedBodyInventory() {
        return bodyInventoryCaptured;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(OWNER_ID, Optional.empty());
        this.entityData.define(PROFILE_NAME, "");
        this.entityData.define(PROFILE_TEXTURES, "");
        this.entityData.define(SKIN_PARTS, (byte) 0x7F);
    }

    /** Маска шарів скіна власника (біти {@link net.minecraft.world.entity.player.PlayerModelPart#getMask()}). */
    public int getSkinPartsMask() {
        return this.entityData.get(SKIN_PARTS) & 0x7F;
    }

    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        // NoAi-оболонка дивиться туди ж, куди дивився гравець; працює і на клієнті
        // (yRot приходить у пакеті спавну, прапорець NoAi синхронізується).
        if (isNoAi()) {
            float yaw = getYRot();
            this.yBodyRot = yaw;
            this.yBodyRotO = yaw;
            this.yHeadRot = yaw;
            this.yHeadRotO = yaw;
            return animStep;
        }
        return super.tickHeadTurn(yRot, animStep);
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // Покинуте тіло не задихається у блоках і не тоне.
        return source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypeTags.IS_DROWNING)
                || super.isInvulnerableTo(source);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        dropCapturedBodyInventory();
        dropBodyCurios(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerId != null) {
            tag.putUUID("Owner", ownerId);
        }
        if (displayId != null) {
            tag.putUUID(DISPLAY_ID, displayId);
        }
        if (displayName != null) {
            tag.putString(DISPLAY_NAME, displayName);
        }
        if (!getProfileName().isEmpty()) {
            tag.putString(PROFILE_NAME_TAG, getProfileName());
        }
        if (!getProfileTextures().isEmpty()) {
            tag.putString(PROFILE_TEXTURES_TAG, getProfileTextures());
        }
        tag.put(BODY_INVENTORY, bodyInventory.copy());
        tag.putBoolean(BODY_INVENTORY_CAPTURED, bodyInventoryCaptured);
        tag.putInt(BODY_SELECTED_SLOT, bodySelectedSlot);
        if (!bodyCurios.isEmpty()) {
            tag.put(BODY_CURIOS, bodyCurios.copy());
        }
        if (!bodyOrigins.isEmpty()) {
            tag.put(BODY_ORIGINS, bodyOrigins.copy());
        }
        tag.putByte(SKIN_PARTS_TAG, this.entityData.get(SKIN_PARTS));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        displayId = tag.hasUUID(DISPLAY_ID) ? tag.getUUID(DISPLAY_ID) : null;
        displayName = tag.contains(DISPLAY_NAME, Tag.TAG_STRING) ? tag.getString(DISPLAY_NAME) : null;
        syncDisplayId();
        this.entityData.set(PROFILE_NAME, tag.getString(PROFILE_NAME_TAG));
        this.entityData.set(PROFILE_TEXTURES, tag.getString(PROFILE_TEXTURES_TAG));
        bodyInventory = tag.getList(BODY_INVENTORY, net.minecraft.nbt.Tag.TAG_COMPOUND);
        bodyInventoryCaptured = tag.contains(BODY_INVENTORY_CAPTURED)
                ? tag.getBoolean(BODY_INVENTORY_CAPTURED)
                : !bodyInventory.isEmpty();
        bodySelectedSlot = tag.getInt(BODY_SELECTED_SLOT);
        bodyCurios = tag.getList(BODY_CURIOS, Tag.TAG_COMPOUND);
        bodyOrigins = tag.getList(BODY_ORIGINS, Tag.TAG_COMPOUND);
        this.entityData.set(SKIN_PARTS, tag.contains(SKIN_PARTS_TAG) ? tag.getByte(SKIN_PARTS_TAG) : (byte) 0x7F);
    }

    private void restoreBodyEffects(ServerPlayer player) {
        for (MobEffect effect : player.getActiveEffectsMap().keySet().toArray(MobEffect[]::new)) {
            if (!SoulLifecycleManager.isSoulboundEffect(effect)) {
                removeEffect(player, effect);
            }
        }
        for (MobEffectInstance effect : getActiveEffects()) {
            addEffect(player, effect);
        }
    }

    private static void removeEffect(ServerPlayer player, MobEffect effect) {
        if (hasLiveConnection(player)) {
            player.removeEffect(effect);
        } else {
            player.getActiveEffectsMap().remove(effect);
        }
    }

    private static void addEffect(ServerPlayer player, MobEffectInstance effect) {
        MobEffectInstance copy = new MobEffectInstance(effect);
        if (hasLiveConnection(player)) {
            player.addEffect(copy);
        } else {
            player.getActiveEffectsMap().put(copy.getEffect(), copy);
        }
    }

    private static void placeSavedStack(ServerPlayer player, int slot, ItemStack stack) {
        if (slot >= 0 && slot < player.getInventory().items.size()) {
            player.getInventory().items.set(slot, stack);
            return;
        }
        if (slot >= 100 && slot < 100 + player.getInventory().armor.size()) {
            player.getInventory().armor.set(slot - 100, stack);
            return;
        }
        if (slot >= 150 && slot < 150 + player.getInventory().offhand.size()) {
            player.getInventory().offhand.set(slot - 150, stack);
            return;
        }
        if (!player.getInventory().add(stack)) {
            dropRemainder(player, stack);
        }
    }

    /**
     * Викидає залишок біля гравця напряму, повз ItemTossEvent: поки гравець ще VAGRANT,
     * VagrantEvents скасовує викидання, і player.drop просто знищив би предмет.
     */
    private static void dropRemainder(ServerPlayer player, ItemStack remainder) {
        if (remainder.isEmpty()) {
            return;
        }
        net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(
                player.level(), player.getX(), player.getEyeY() - 0.3D, player.getZ(), remainder);
        item.setPickUpDelay(40);
        player.level().addFreshEntity(item);
    }

    private void restoreCapturedInventory(ServerPlayer player) {
        for (Tag rawEntry : bodyInventory) {
            CompoundTag entry = (CompoundTag) rawEntry;
            int slot = Byte.toUnsignedInt(entry.getByte("Slot"));
            ItemStack stack = ItemStack.of(entry);
            if (!stack.isEmpty()) {
                restoreSavedStack(player, slot, stack);
            }
        }
    }

    private static void restoreSavedStack(ServerPlayer player, int slot, ItemStack stack) {
        ItemStack existing = getStackAtSavedSlot(player, slot);
        if (existing != null && existing.isEmpty()) {
            placeSavedStack(player, slot, stack);
            return;
        }
        // Одна копія: add() зменшує її на покладену кількість, тож викидаємо лише справжній залишок.
        ItemStack remainder = stack.copy();
        if (!player.getInventory().add(remainder)) {
            dropRemainder(player, remainder);
        }
    }

    private static ItemStack getStackAtSavedSlot(ServerPlayer player, int slot) {
        if (slot >= 0 && slot < player.getInventory().items.size()) {
            return player.getInventory().items.get(slot);
        }
        if (slot >= 100 && slot < 100 + player.getInventory().armor.size()) {
            return player.getInventory().armor.get(slot - 100);
        }
        if (slot >= 150 && slot < 150 + player.getInventory().offhand.size()) {
            return player.getInventory().offhand.get(slot - 150);
        }
        return null;
    }

    private void clearEquipmentMirror(int inventorySlot) {
        EquipmentSlot slot = switch (inventorySlot) {
            case 36, 100 -> EquipmentSlot.FEET;
            case 37, 101 -> EquipmentSlot.LEGS;
            case 38, 102 -> EquipmentSlot.CHEST;
            case 39, 103 -> EquipmentSlot.HEAD;
            case 40, 150 -> EquipmentSlot.OFFHAND;
            default -> null;
        };
        if (inventorySlot == bodySelectedSlot) {
            slot = EquipmentSlot.MAINHAND;
        }
        if (slot != null) {
            setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    /** Аксессуары погибшей оболочки: правила дропа Curios/других модов соблюдаются, оставшееся уходит владельцу. */
    private void dropBodyCurios(DamageSource source) {
        if (bodyCurios.isEmpty() || !(level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        ListTag worn = bodyCurios;
        bodyCurios = new ListTag();
        ServerPlayer owner = ownerId != null && serverLevel.getServer() != null
                ? serverLevel.getServer().getPlayerList().getPlayer(ownerId)
                : null;
        boolean keep = !ModGameRules.shouldTransferPossessionInventory(serverLevel.getGameRules(), false);
        ListTag kept = CuriosCompat.dropByRules(serverLevel, position(), this, owner, worn, source, keep);
        if (owner != null) {
            CuriosCompat.give(owner, kept);
        } else {
            // Владельца нет онлайн, держать предметы негде: они выпадают (правило ALWAYS_KEEP не к кому применить).
            CuriosCompat.dropByRules(serverLevel, position(), this, null, kept, source, false);
        }
    }

    private void dropCapturedBodyInventory() {
        if (!bodyInventoryCaptured || bodyInventory.isEmpty()) {
            return;
        }
        for (Tag rawEntry : bodyInventory) {
            ItemStack stack = ItemStack.of((CompoundTag) rawEntry);
            if (!stack.isEmpty()) {
                spawnAtLocation(stack.copy());
            }
        }
        bodyInventory.clear();
        bodyInventoryCaptured = false;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    private static boolean hasLiveConnection(ServerPlayer player) {
        return player.connection != null && player.connection.connection != null;
    }
}
