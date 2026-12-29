package ua.meekeyn.requiemunofficial.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.meekeyn.requiemunofficial.common.hook.LivingPostTickEvent;

import java.util.function.Consumer;

@Mixin(Level.class)
public abstract class LevelTickMixin {

    @Inject(method = "guardEntityTick", at = @At("TAIL"))
    private <T extends Entity> void requiemunofficial$afterEntityTick(Consumer<T> ticker, T entity, CallbackInfo ci) {
        if (entity instanceof LivingEntity living) {
            MinecraftForge.EVENT_BUS.post(new LivingPostTickEvent(living));
        }
    }
}
