package ua.meekeyn.requiemunofficial.common.possession;

import net.minecraft.world.entity.Entity;

/** Висота кроку; у 1.21 це атрибут, у 1.20.1 — поле сутності. */
public final class StepHeight {

    private StepHeight() {
    }

    public static float get(Entity entity) {
        return entity.maxUpStep();
    }

    public static void set(Entity entity, float value) {
        entity.setMaxUpStep(value);
    }
}
