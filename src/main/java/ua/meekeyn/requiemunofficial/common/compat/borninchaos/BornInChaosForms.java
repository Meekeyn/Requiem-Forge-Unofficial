package ua.meekeyn.requiemunofficial.common.compat.borninchaos;

import ua.meekeyn.requiemunofficial.common.hook.LivingPostTickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.common.possession.PossessionManager;
import ua.meekeyn.requiemunofficial.common.transformation.TransformationManager;

/**
 * Подоби Born in Chaos: пораненого моба мод прибирає й ставить на його місце іншого без Mob#convertTo.
 * Гравець переходить у нову подобу, а не лишається без тіла. Лише серверний потік.
 */
public final class BornInChaosForms {

    private static final String MOD_ID = "born_in_chaos_v1";
    /** Тіло → його наступні подоби. Коли мод ділить тіло надвоє (вершник і кінь, тулуб і голова), тут головна частина. */
    private static final Map<String, List<String>> FORMS = Map.ofEntries(
            Map.entry("decaying_zombie", List.of("decrepit_skeleton", "swarmer")),
            Map.entry("decaying_zombie_not_despawn", List.of("decrepit_skeleton", "swarmer")),
            Map.entry("siamese_skeletons", List.of("siamese_skeletonsright")),
            Map.entry("supreme_bonescaller", List.of("supreme_bonescaller_stage_2")),
            Map.entry("supreme_bonescaller_not_despawn", List.of("supreme_bonescaller_stage_2")),
            Map.entry("sir_pumpkinhead", List.of("sir_pumpkinhead_without_horse")),
            Map.entry("sir_pumpkinhead_without_horse", List.of("sir_the_headless")),
            Map.entry("lord_pumpkinhead", List.of("lord_pumpkinhead_withouta_horse")),
            Map.entry("lord_pumpkinhead_withouta_horse", List.of("lord_the_headless")),
            Map.entry("lifestealer", List.of("lifestealer_true_form")),
            Map.entry("phantom_creeper", List.of("phantom_creeper_copy")),
            Map.entry("pumpkin_spirit", List.of("seared_spirit_not_despawn")),
            Map.entry("thornshell_crab", List.of("thornshell_crab")));
    /** Одержимі тіла, чий тік чи поранення зараз виконується: лише тоді мод ставить нову подобу. */
    private static final Deque<Change> CHANGES = new ArrayDeque<>();

    private BornInChaosForms() {
    }

    private static final class Change {
        private final LivingEntity body;
        private final List<String> forms;
        @Nullable
        private LivingEntity form;

        private Change(LivingEntity body, List<String> forms) {
            this.body = body;
            this.forms = forms;
        }
    }

    static void onTickStart(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        // Скасований тік не має завершення.
        CHANGES.clear();
        LivingEntity body = event.getEntity();
        if (body != null) {
            begin(body);
        }
    }

    static void onTickEnd(LivingPostTickEvent event) {
        LivingEntity body = event.getEntity();
        if (!CHANGES.isEmpty() && body != null) {
            end(body);
        }
    }

    /** true, якщо ця істота стає новою подобою одержимого тіла. */
    static boolean onJoin(EntityJoinLevelEvent event) {
        Change change = CHANGES.peek();
        if (change == null || change.form != null || event.getLevel().isClientSide()
                || !(event.getEntity() instanceof LivingEntity form) || form == change.body) {
            return false;
        }
        String path = path(form);
        if (path == null || !change.forms.contains(path)) {
            return false;
        }
        change.form = form;
        return true;
    }

    public static void begin(LivingEntity body) {
        if (body.level().isClientSide() || PossessionManager.getPossessorId(body) == null) {
            return;
        }
        String path = path(body);
        List<String> forms = path == null ? null : FORMS.get(path);
        if (forms != null) {
            CHANGES.push(new Change(body, forms));
        }
    }

    public static void end(LivingEntity body) {
        Change change = CHANGES.peek();
        if (change == null || change.body != body) {
            return;
        }
        CHANGES.pop();
        // Якщо старе тіло лишилося, поряд з'явився помічник, а не нова подоба.
        if (change.form != null && !change.form.isRemoved()
                && body.getRemovalReason() == Entity.RemovalReason.DISCARDED) {
            TransformationManager.transferPossessionOnConversion(body, change.form);
        }
    }

    @Nullable
    private static String path(LivingEntity entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id.getNamespace().equals(MOD_ID) ? id.getPath() : null;
    }
}
