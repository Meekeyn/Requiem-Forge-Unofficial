package ua.meekeyn.requiemunofficial.common.compat;

import ua.meekeyn.requiemunofficial.common.config.RequiemConfig;

/** Умови активації здібностей модових тіл, які можна вимкнути налаштуванням ignoreAbilityConditions. */
public final class CompatRules {

    private CompatRules() {
    }

    public static boolean free() {
        return RequiemConfig.IGNORE_ABILITY_CONDITIONS.get();
    }

    /** true, якщо умова заважає здібності; з вимкненими умовами не заважає ніколи. */
    public static boolean blocks(boolean condition) {
        return condition && !free();
    }
}
