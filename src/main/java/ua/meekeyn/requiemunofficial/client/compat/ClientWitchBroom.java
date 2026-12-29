package ua.meekeyn.requiemunofficial.client.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.RenderLivingEvent;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.common.compat.CompatReflection;
import ua.meekeyn.requiemunofficial.common.soul.SoulManager;

/**
 * Відьма Grimoire of Gaia в тілі гравця: на клієнті в руках тіла лишаються старі речі (зілля самої відьми),
 * тому перед малюванням вони беруться просто з рук гравця, а мітла показується, в якій би руці не була.
 */
@EventBusSubscriber(modid = RequiemUnofficial.MODID, value = Dist.CLIENT)
public final class ClientWitchBroom {
    private ClientWitchBroom() {
    }

    @SubscribeEvent
    public static void beforeRender(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity body = event.getEntity();
        if (!BuiltInRegistries.ENTITY_TYPE.getKey(body.getType()).toString().equals("grimoireofgaia:witch")) {
            return;
        }
        for (Player player : body.level().players()) {
            if (body.getUUID().equals(SoulManager.getPossessedEntityId(player))) {
                boolean broom = false;
                for (InteractionHand hand : InteractionHand.values()) {
                    ItemStack held = player.getItemInHand(hand);
                    if (!ItemStack.matches(held, body.getItemInHand(hand))) {
                        body.setItemInHand(hand, held.copy());
                    }
                    broom |= BuiltInRegistries.ITEM.getKey(held.getItem()).toString().equals("grimoireofgaia:broom");
                }
                CompatReflection.call(body, "setRidingBroom", broom);
                return;
            }
        }
    }
}
