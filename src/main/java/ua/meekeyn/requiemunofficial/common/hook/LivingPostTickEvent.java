package ua.meekeyn.requiemunofficial.common.hook;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;

/** Кінець тіку істоти; у Forge 1.20.1 є лише подія на початку тіку (надсилає LevelTickMixin). */
public class LivingPostTickEvent extends LivingEvent {
    public LivingPostTickEvent() {
        this(null);
    }

    public LivingPostTickEvent(LivingEntity entity) {
        super(entity);
    }
}
