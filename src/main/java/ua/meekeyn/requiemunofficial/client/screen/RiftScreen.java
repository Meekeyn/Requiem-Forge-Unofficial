package ua.meekeyn.requiemunofficial.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import ua.meekeyn.requiemunofficial.common.menu.RiftMenu;
import ua.meekeyn.requiemunofficial.common.util.ModIds;

public class RiftScreen extends AbstractContainerScreen<RiftMenu> {

    private Button resurrectionButton;
    private Button decayZombieButton;
    private Button decaySkeletonButton;
    private Button teleportButton;
    private Button previousDestinationButton;
    private Button nextDestinationButton;
    private int selectedDestination;

    public RiftScreen(RiftMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    private static final int PAD = 8;
    private static final int LIGHT = 0xFFE8E8E8;
    private static final int MUTED = 0xFFB8B8C8;

    private Component[] infoLines() {
        return new Component[] {
                Component.translatable("gui.requiemunofficial.rift.stability", Math.round(this.menu.getPowerRate() * 100.0F)),
                Component.translatable("gui.requiemunofficial.rift.energy", this.menu.getStoredSoulEnergy()),
                Component.translatable("gui.requiemunofficial.rift.status", Component.translatable(this.menu.isRitualActive()
                        ? "gui.requiemunofficial.rift.status.active" : "gui.requiemunofficial.rift.status.idle")),
                Component.translatable("gui.requiemunofficial.rift.runes", this.menu.getAttritionLevel(),
                        this.menu.getEmancipationLevel(), this.menu.getPenanceLevel(),
                        this.menu.getReclamationLevel(), this.menu.getRiftLevel())
        };
    }

    @Override
    protected void init() {
        // The panel adapts to the text width (long translations) and to the window width.
        int need = this.font.width(this.title);
        for (Component line : infoLines()) {
            need = Math.max(need, this.font.width(line));
        }
        Component resLabel = Component.translatable("gui.requiemunofficial.rift.start_resurrection");
        Component zombieLabel = Component.translatable("gui.requiemunofficial.rift.decay_zombie");
        Component skeletonLabel = Component.translatable("gui.requiemunofficial.rift.decay_skeleton");
        Component teleportLabel = Component.translatable("gui.requiemunofficial.rift.teleport");
        need = Math.max(need, this.font.width(resLabel) + 16);
        need = Math.max(need, (Math.max(this.font.width(zombieLabel), this.font.width(skeletonLabel)) + 16) * 2 + 4);
        need = Math.max(need, this.font.width(teleportLabel) + 16);
        for (var destination : this.menu.getDestinations()) {
            need = Math.max(need, this.font.width(destination.resolveName()) + 2 * 24 + 8);
        }
        need = Math.max(need, this.font.width(Component.translatable("gui.requiemunofficial.rift.destination.none")) + 2 * 24 + 8);
        this.imageWidth = Math.max(190, Math.min(need + 2 * PAD, this.width - 16));
        this.imageHeight = 176;
        super.init();
        int w = this.imageWidth - 2 * PAD;
        int x = this.leftPos + PAD;
        int y = this.topPos + 76;
        this.resurrectionButton = addRenderableWidget(Button.builder(resLabel,
                button -> clickMenuButton(RiftMenu.START_RESURRECTION_BUTTON)
        ).bounds(x, y, w, 20).build());
        int half = (w - 4) / 2;
        this.decayZombieButton = addRenderableWidget(Button.builder(zombieLabel,
                button -> clickMenuButton(RiftMenu.START_DECAY_ZOMBIE_BUTTON)
        ).bounds(x, y + 24, half, 20).build());
        this.decaySkeletonButton = addRenderableWidget(Button.builder(skeletonLabel,
                button -> clickMenuButton(RiftMenu.START_DECAY_SKELETON_BUTTON)
        ).bounds(x + half + 4, y + 24, half, 20).build());
        this.previousDestinationButton = addRenderableWidget(Button.builder(Component.literal("<"),
                button -> cycleDestination(-1)
        ).bounds(x, y + 52, 20, 20).build());
        this.nextDestinationButton = addRenderableWidget(Button.builder(Component.literal(">"),
                button -> cycleDestination(1)
        ).bounds(x + w - 20, y + 52, 20, 20).build());
        this.teleportButton = addRenderableWidget(Button.builder(teleportLabel,
                button -> clickMenuButton(RiftMenu.TELEPORT_DESTINATION_BUTTON_BASE + selectedDestination)
        ).bounds(x, y + 76, w, 20).build());
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        int x = this.leftPos, y = this.topPos, r = x + this.imageWidth, b = y + this.imageHeight;
        graphics.fill(x - 2, y - 2, r + 2, b + 2, 0xFF000000);          // outer shadow
        graphics.fill(x - 1, y - 1, r + 1, b + 1, 0xFF8A6FD0);          // border
        graphics.fill(x, y, r, b, 0xFF1B1724);                          // dark panel: text always contrasts
        graphics.fill(x + 4, y + 18, r - 4, y + 19, 0xFF4A3F66);        // divider under the title
        graphics.fill(x + 4, y + 70, r - 4, y + 71, 0xFF4A3F66);        // divider above the buttons
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, PAD, 6, 0xFFFFFFFF, true);
        Component[] lines = infoLines();
        int[] colors = {0xFFC9A6FF, LIGHT, LIGHT, MUTED};
        for (int i = 0; i < lines.length; i++) {
            graphics.drawString(this.font, lines[i], PAD, 24 + i * 11, colors[i], false);
        }
        int w = this.imageWidth - 2 * PAD;
        Component destination = selectedDestinationName();
        String shown = this.font.plainSubstrByWidth(destination.getString(), w - 48);
        graphics.drawString(this.font, shown, (this.imageWidth - this.font.width(shown)) / 2, 76 + 52 + 6, LIGHT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics, mouseX, mouseY, partialTicks);
        boolean available = this.menu.isStructureValid()
                    && this.menu.isPowered()
                    && !this.menu.isRitualActive()
                    && this.menu.getRiftLevel() > 0;
        if (this.resurrectionButton != null) {
            this.resurrectionButton.active = available && this.menu.getStoredSoulEnergy() >= 5;
            this.decayZombieButton.active = available && this.menu.getStoredSoulEnergy() >= 3;
            this.decaySkeletonButton.active = available && this.menu.getStoredSoulEnergy() >= 3;
            this.teleportButton.active = available
                    && this.menu.getStoredSoulEnergy() >= this.menu.getTeleportEnergyCost()
                    && !this.menu.getDestinations().isEmpty();
            this.previousDestinationButton.active = this.menu.getDestinations().size() > 1;
            this.nextDestinationButton.active = this.menu.getDestinations().size() > 1;
        }
        super.render(graphics, mouseX, mouseY, partialTicks);
        renderTooltip(graphics, mouseX, mouseY);
    }

    private Component selectedDestinationName() {
        if (this.menu.getDestinations().isEmpty()) {
            return Component.translatable("gui.requiemunofficial.rift.destination.none");
        }
        if (selectedDestination >= this.menu.getDestinations().size()) {
            selectedDestination = 0;
        }
        return this.menu.getDestinations().get(selectedDestination).resolveName();
    }

    private void cycleDestination(int delta) {
        int size = this.menu.getDestinations().size();
        if (size <= 0) {
            selectedDestination = 0;
            return;
        }
        selectedDestination = Math.floorMod(selectedDestination + delta, size);
    }

    private void clickMenuButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }
}
