package ua.meekeyn.requiemunofficial.client.compat;

import net.minecraftforge.event.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.client.ClientPossessionRenderHelper;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Ice and Fire рухає частини дракона лише на сервері, тому хітбокси власного тіла відстають від моделі.
 * Тут вони ставляться за тими самими формулами одразу на клієнті. Лише для тіла, в якому сидить
 * локальний гравець; мережу й серверну логіку це не змінює.
 */
@EventBusSubscriber(modid = RequiemUnofficial.MODID, value = Dist.CLIENT)
public final class ClientDragonParts {

    private static final String PART_CLASS = "com.iafenvoy.iceandfire.entity.EntityDragonPart";
    /** Порядок створення частин у DragonBaseEntity: у ньому ж сервер видає їм зростаючі id. */
    private static final String[] PART_FIELDS = {
            "headPart", "neckPart", "rightWingUpperPart", "rightWingLowerPart", "leftWingUpperPart",
            "leftWingLowerPart", "tail1Part", "tail2Part", "tail3Part", "tail4Part"};

    private static final List<Entity> PARTS = new ArrayList<>();
    private static LivingEntity dragon;

    private ClientDragonParts() {
    }

    /** LOWEST: тіло вже перенесене на позицію гравця (ClientVagrantState). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        collect();
        place();
    }

    /** Пакет позиції з сервера міг прийти між тіками — повертаємо частини перед кадром. */
    @SubscribeEvent
    public static void onRenderFrame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            place();
        }
    }

    private static void collect() {
        PARTS.clear();
        dragon = null;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        LivingEntity host = ClientPossessionRenderHelper.getPossessedHost(player);
        if (host == null || !isIceAndFireDragon(host) || !PossessionManager.usesBeta16PlayerBody(host)) {
            return;
        }
        UUID hostId = host.getUUID();
        // Найдальша частина найстаршого дракона лишається в межах цього запасу.
        List<Entity> found = minecraft.level.getEntities(host, host.getBoundingBox().inflate(32.0D),
                part -> part.getClass().getName().equals(PART_CLASS)
                        && hostId.equals(CompatReflection.get(part, "getParentId")));
        if (found.size() != PART_FIELDS.length) {
            return;
        }
        dragon = host;
        PARTS.addAll(found);
        PARTS.sort(Comparator.comparingInt(Entity::getId));
    }

    private static void place() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (dragon == null || player == null || dragon.isRemoved() || PARTS.size() != PART_FIELDS.length) {
            return;
        }
        for (int index = 0; index < PART_FIELDS.length; index++) {
            // Клієнтський дракон тримає власні заготовки частин із радіусом і кутом під свій розмір.
            Object template = CompatReflection.field(dragon, PART_FIELDS[index]);
            if (template == null
                    || !(CompatReflection.field(template, "radius") instanceof Float radius)
                    || !(CompatReflection.field(template, "angleYaw") instanceof Float angle)
                    || !(CompatReflection.field(template, "offsetY") instanceof Float offsetY)) {
                return;
            }
            Entity part = PARTS.get(index);
            float yaw = player.getYRot() * Mth.DEG_TO_RAD + angle;
            float oldYaw = player.yRotO * Mth.DEG_TO_RAD + angle;
            part.setPos(player.getX() + radius * Mth.cos(yaw), player.getY() + offsetY,
                    player.getZ() + radius * Mth.sin(yaw));
            part.xo = part.xOld = player.xo + radius * Mth.cos(oldYaw);
            part.yo = part.yOld = player.yo + offsetY;
            part.zo = part.zOld = player.zo + radius * Mth.sin(oldYaw);
        }
    }

    private static boolean isIceAndFireDragon(LivingEntity entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id.getNamespace().equals("iceandfire") && id.getPath().endsWith("_dragon");
    }
}
