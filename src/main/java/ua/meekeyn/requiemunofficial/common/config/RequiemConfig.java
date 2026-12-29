package ua.meekeyn.requiemunofficial.common.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class RequiemConfig {
    public static final ForgeConfigSpec SPEC;

    /** Что делают враждебные мобы, преследовавшие тело, когда душа его покидает. */
    public enum AggroOnRelease {
        /** Мобы продолжают атаковать брошенное тело (моб или оболочка игрока). */
        HOST,
        /** Мобы переключаются на игрока (раньше так и было; душа-бродяга для обычного таргетинга невидима). */
        PLAYER,
        /** Агро просто снимается. */
        NONE
    }

    /** Какие тела могут носить аксессуары Curios (и слоты других модов поверх Curios, например Aether). */
    public enum CuriosHostMode {
        /** Старое поведение: аксессуары всегда остаются на душе и не зависят от тела. */
        LEGACY,
        /** Аксессуары принадлежат телу; носят их только гуманоиды (#requiem:inventory/accessory_carriers). */
        HUMANOID_ONLY,
        /** Аксессуары принадлежат телу; носят их любые мобы. */
        ALL_MOBS
    }

    /** Кому принадлежат Origins (и их способности). */
    public enum OriginsMode {
        /** Старое поведение: Origins остаются у игрока в любом теле. */
        SOUL,
        /** Origin принадлежит телу: покинув его, душа становится «бродягой» без способностей, оболочка помнит Origin. */
        BODY
    }

    public static final ForgeConfigSpec.EnumValue<AggroOnRelease> AGGRO_ON_RELEASE;
    public static final ForgeConfigSpec.BooleanValue AGGRO_REMEMBER_PLAYER_HOSTILITY;
    public static final ForgeConfigSpec.EnumValue<CuriosHostMode> CURIOS_HOST_MODE;
    public static final ForgeConfigSpec.BooleanValue CURIOS_RESPECT_DROP_RULES;
    public static final ForgeConfigSpec.BooleanValue CURIOS_DROP_ON_HOST_DEATH;
    public static final ForgeConfigSpec.EnumValue<OriginsMode> ORIGINS_MODE;
    public static final ForgeConfigSpec.BooleanValue ORIGINS_SHELLS_KEEP_ORIGIN;
    public static final ForgeConfigSpec.BooleanValue ORIGINS_GENERATED_SHELLS_USE_INITIAL;
    public static final ForgeConfigSpec.BooleanValue POSSESS_ANY_MOB;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> EXTRA_POSSESSABLE_ENTITIES;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> EXTRA_UNPOSSESSABLE_ENTITIES;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> EXTRA_ACCESSORY_CARRIERS;

    public static final ForgeConfigSpec.DoubleValue SOUL_CAPTURE_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue RIFT_TELEPORT_ENERGY_COST;
    public static final ForgeConfigSpec.IntValue RUNE_EFFECT_BASE_DURATION_TICKS;
    public static final ForgeConfigSpec.IntValue RUNE_EFFECT_WIDTH_DURATION_BONUS_TICKS;
    public static final ForgeConfigSpec.IntValue RUNE_EFFECT_LEVEL_DURATION_BONUS_TICKS;
    public static final ForgeConfigSpec.BooleanValue ALLOW_UNCONDITIONAL_POSSESSION_EXIT;
    public static final ForgeConfigSpec.BooleanValue ALLOW_OWN_BODY_EXIT_WITHOUT_EMANCIPATION;
    public static final ForgeConfigSpec.BooleanValue IGNORE_ABILITY_CONDITIONS;
    public static final ForgeConfigSpec.BooleanValue OBELISK_REQUIRE_SOUL_BLOCKS;
    public static final ForgeConfigSpec.BooleanValue OBELISK_STORED_ENERGY_BONUS;
    public static final ForgeConfigSpec.BooleanValue RUNE_CRAFTING_RECIPES;
    public static final ForgeConfigSpec.BooleanValue ICHOR_VESSEL_USE_CONDITIONS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        // Усі налаштування тут — port-only (в оригиналі beta.16 їх немає), тому тримаємо їх
        // під єдиною секцією requiemunofficial.
        builder.push("requiemunofficial");

        builder.push("soul");
        SOUL_CAPTURE_MULTIPLIER = builder
                .comment("Multiplier for the chance to capture a soul. The base chance is NOT a setting: as in original",
                        "Requiem it depends on the soul itself (the target's resistance against your soul strength).",
                        "1.0 = original behaviour, 2.0 = twice as likely, 0.5 = half as likely, 0 = souls cannot be captured.",
                        "A soul that was already certain to be captured stays certain at any value of 1.0 or more.")
                .defineInRange("soulCaptureChanceMultiplier", 1.0D, 0.0D, 10.0D);
        builder.pop();

        builder.push("rift");
        RIFT_TELEPORT_ENERGY_COST = builder
                .comment("Stored soul energy consumed by one rift-to-rift teleport.",
                        "Set to 0 to match original beta.16 behavior (attrition only, no energy cost).")
                .defineInRange("riftTeleportEnergyCost", 0, 0, 1000);
        builder.pop();

        builder.push("runestones");
        RUNE_EFFECT_BASE_DURATION_TICKS = builder
                .comment("Base duration for obelisk runestone effects, in ticks.",
                        "Duration = base + widthBonus * (width - 1) + levelBonus * (level - 1).",
                        "Defaults 220 / 40 / 0 reproduce the original beta.16 formula (9 + width * 2) * 20.")
                .defineInRange("runeEffectBaseDurationTicks", 220, 20, 20 * 60 * 60);
        RUNE_EFFECT_WIDTH_DURATION_BONUS_TICKS = builder
                .comment("Extra duration per obelisk width above 1, in ticks.",
                        "Original beta.16: +40 ticks per width above 1.")
                .defineInRange("runeEffectWidthDurationBonusTicks", 40, 0, 20 * 60 * 60);
        RUNE_EFFECT_LEVEL_DURATION_BONUS_TICKS = builder
                .comment("Extra duration per rune level above 1, in ticks.",
                        "Original beta.16 does not have level bonus; set to 0 to match.")
                .defineInRange("runeEffectLevelDurationBonusTicks", 0, 0, 20 * 60 * 60);
        OBELISK_REQUIRE_SOUL_BLOCKS = builder
                .comment("Obelisks draw power from soul sand / soul soil (#minecraft:soul_speed_blocks) around them.",
                        "Set to false to let obelisks work at full power anywhere. Original beta.16: true.")
                .define("obeliskRequireSoulBlocks", true);
        OBELISK_STORED_ENERGY_BONUS = builder
                .comment("Port-only: stored soul energy adds up to +0.5 obelisk power. Original beta.16: false.")
                .define("obeliskStoredEnergyBonus", false);
        builder.pop();

        builder.push("extras");
        RUNE_CRAFTING_RECIPES = builder
                .comment("Port-only: shapeless crafting recipes for runic tachylite (runestone + ichor vessel)",
                        "and the rift rune. Original beta.16 only carves runes by using an ichor vessel on a runestone.",
                        "Requires /reload or world restart.")
                .define("runeCraftingRecipes", false);
        ICHOR_VESSEL_USE_CONDITIONS = builder
                .comment("Port-only: Reclamation ichor needs missing health, Attrition/Penance ichor cannot be drunk",
                        "while that effect is already active. Original beta.16: false (always drinkable).")
                .define("ichorVesselUseConditions", false);
        builder.pop();

        builder.push("possession");
        ALLOW_UNCONDITIONAL_POSSESSION_EXIT = builder
                .comment("Allow port-only unconditional possession exit (bound to its own key).",
                        "When false, dissociation follows the original beta.16 conditions.")
                .define("allowUnconditionalPossessionExit", false);
        ALLOW_OWN_BODY_EXIT_WITHOUT_EMANCIPATION = builder
                .comment("Allow a living remnant to leave their own body with the dissociation key (',')",
                        "without the Emancipation effect. When false, the original beta.16 rule applies",
                        "(Emancipation required), unless allowUnconditionalPossessionExit is enabled.")
                .define("allowOwnBodyExitWithoutEmancipation", false);
        IGNORE_ABILITY_CONDITIONS = builder
                .comment("Let abilities of bodies from other mods activate without their conditions:",
                        "health threshold, water, ground or sky, minimum distance, stored resource, food,",
                        "the mod's own recharge. A target is still required where the attack needs one.",
                        "Some animations may stop early outside their natural environment.")
                .define("ignoreAbilityConditions", false);
        POSSESS_ANY_MOB = builder
                .comment("Allow possession of every living mob that is not in the possession blacklist.",
                        "Useful for modpacks: mobs from other mods become possessable without writing a datapack.",
                        "Default movement/inventory profiles still apply (see data/requiem/entity_mobility.json).")
                .define("possessAnyMob", false);
        EXTRA_POSSESSABLE_ENTITIES = builder
                .comment("Extra entity type ids that can be possessed, e.g. [\"somemod:ghoul\", \"#somemod:undead\"].",
                        "Same effect as adding them to the datapack tag requiemunofficial:possession/possessables.")
                .defineListAllowEmpty("extraPossessableEntities", java.util.List.of(), o -> o instanceof String);
        EXTRA_UNPOSSESSABLE_ENTITIES = builder
                .comment("Entity type ids (or #tags) that can never be possessed, even if a datapack allows them.")
                .defineListAllowEmpty("extraUnpossessableEntities", java.util.List.of(), o -> o instanceof String);
        builder.pop();

        builder.push("aggro");
        AGGRO_ON_RELEASE = builder
                .comment("What hostile mobs hunting a possessed body do when the soul leaves it.",
                        "HOST: they keep attacking the abandoned body (mob or player shell). PLAYER: they switch to the",
                        "player (the ethereal soul is usually untargetable, so this tends to drop the aggro). NONE: aggro is cleared.")
                .defineEnum("aggroOnRelease", AggroOnRelease.HOST);
        AGGRO_REMEMBER_PLAYER_HOSTILITY = builder
                .comment("Monsters that were already hunting the player when possession starts switch to the possessed body",
                        "(so they do not forget the player just because the player changed bodies).")
                .define("rememberPlayerHostility", true);
        builder.pop();

        builder.push("compat");
        builder.push("curios");
        CURIOS_HOST_MODE = builder
                .comment("How Curios accessories (and slots other mods add through Curios, e.g. The Aether) follow bodies.",
                        "LEGACY: accessories always stay on the soul. HUMANOID_ONLY: accessories belong to the body and only",
                        "humanoid bodies can wear them (others stash them until release). ALL_MOBS: every body can wear them.")
                .defineEnum("hostMode", CuriosHostMode.HUMANOID_ONLY);
        EXTRA_ACCESSORY_CARRIERS = builder
                .comment("Extra entity type ids (or #tags) treated as humanoid for accessories (HUMANOID_ONLY mode).",
                        "Datapack alternative: tag requiemunofficial:inventory/accessory_carriers.")
                .defineListAllowEmpty("extraAccessoryCarriers", java.util.List.of(), o -> o instanceof String);
        CURIOS_RESPECT_DROP_RULES = builder
                .comment("Honor drop rules defined by Curios and other mods (ICurio#getDropRule, slot drop rules, DropRulesEvent,",
                        "CurioDropsEvent, vanishing curse). When false, every accessory of a dying body drops.")
                .define("respectDropRules", true);
        CURIOS_DROP_ON_HOST_DEATH = builder
                .comment("Accessories worn by a possessed body drop when that body dies (subject to drop rules and the",
                        "requiem:possessionKeepInventory game rule). When false the soul keeps them.")
                .define("dropOnHostDeath", true);
        builder.pop();
        builder.push("origins");
        ORIGINS_MODE = builder
                .comment("Who owns Origins (the origin itself and all its powers, including addons).",
                        "BODY: like the original Requiem - when the soul leaves its body it becomes an origin-less vagrant, the",
                        "body (player shell) remembers the origin, possessed mobs never gain player origin powers.",
                        "SOUL: origins always stay on the player, whatever body they are in.")
                .defineEnum("mode", OriginsMode.BODY);
        ORIGINS_SHELLS_KEEP_ORIGIN = builder
                .comment("Player shells remember the origin of the body that was left in them and give it back on re-entry.")
                .define("shellsKeepOrigin", true);
        ORIGINS_GENERATED_SHELLS_USE_INITIAL = builder
                .comment("Shells created without a real body (commands, cures) get the origin the player picked at the start.")
                .define("generatedShellsUseInitialOrigin", true);
        builder.pop();
        builder.pop();

        builder.pop();

        SPEC = builder.build();
    }

    private RequiemConfig() {
    }
}
