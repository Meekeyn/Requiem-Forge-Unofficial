package ua.meekeyn.requiemunofficial.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;

import java.util.UUID;

/**
 * Рисует аксессуары Curios игрока на теле, которым он управляет: сама душа скрыта, поэтому без этого слоя
 * другие игроки и вид от третьего лица (F5) аксессуаров не видят. Подключается только при установленном Curios.
 */
public class PossessorCuriosLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private static boolean failed;

    private final net.minecraft.client.renderer.entity.RenderLayerParent<T, M> parent;

    public PossessorCuriosLayer(net.minecraft.client.renderer.entity.RenderLayerParent<T, M> parent) {
        super(parent);
        this.parent = parent;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void install(EntityRenderersEvent.AddLayers event) {
        if (!ModList.get().isLoaded("curios")) {
            return;
        }
        for (var type : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues()) {
            Object renderer = event.getRenderer((net.minecraft.world.entity.EntityType) type);
            if (renderer instanceof LivingEntityRenderer living && !(renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer)) {
                living.addLayer(new PossessorCuriosLayer(living));
            }
        }
    }

    private static Player findPossessor(LivingEntity host) {
        if (Minecraft.getInstance().level == null) {
            return null;
        }
        UUID hostId = host.getUUID();
        for (AbstractClientPlayer player : Minecraft.getInstance().level.players()) {
            if (hostId.equals(SoulManager.getPossessedEntityId(player))) {
                return player;
            }
        }
        return null;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, T host, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (failed || host.isInvisible()) {
            return;
        }
        Player possessor = findPossessor(host);
        if (possessor == null) {
            return;
        }
        try {
            poseStack.pushPose();
            CuriosApi.getCuriosInventory(possessor).ifPresent(handler -> handler.getCurios().forEach((id, stacks) -> {
                IDynamicStackHandler normal = stacks.getStacks();
                IDynamicStackHandler cosmeticStacks = stacks.getCosmeticStacks();
                NonNullList<Boolean> renders = stacks.getRenders();
                for (int i = 0; i < normal.getSlots(); i++) {
                    ItemStack stack = cosmeticStacks.getStackInSlot(i);
                    boolean cosmetic = true;
                    boolean renderable = renders.size() > i && renders.get(i);
                    if (stack.isEmpty() && renderable) {
                        stack = normal.getStackInSlot(i);
                        cosmetic = false;
                    }
                    if (stack.isEmpty()) {
                        continue;
                    }
                    SlotContext context = new SlotContext(id, host, i, cosmetic, renderable);
                    ItemStack finalStack = stack;
                    CuriosRendererRegistry.getRenderer(stack.getItem()).ifPresent(renderer -> renderer.render(
                            finalStack, context, poseStack, parent, buffer, light, limbSwing, limbSwingAmount,
                            partialTick, ageInTicks, netHeadYaw, headPitch));
                }
            }));
            poseStack.popPose();
        } catch (RuntimeException | LinkageError exception) {
            // Модели некоторых мобов не подходят рендерерам аксессуаров: отключаем слой, а не роняем кадр.
            failed = true;
            RequiemUnofficial.LOGGER.warn("Accessory rendering on possessed bodies disabled", exception);
        }
    }
}
