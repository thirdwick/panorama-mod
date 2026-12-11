package com.thirdwick.lasthorizon.fabric263;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LastHorizonConfigScreen extends Screen {
    private static final String[] SLIDER_LABELS = { "gui.last_horizon.blur_label",
            "gui.last_horizon.rotation_speed_label", "gui.last_horizon.field_of_view_label",
            "gui.last_horizon.capture_resolution_label" };
    private static final String[] SLIDER_TOOLTIPS = { "gui.last_horizon.tooltip.0", "gui.last_horizon.tooltip.1",
            "gui.last_horizon.tooltip.2", "gui.last_horizon.tooltip.3" };
    private static final String[] TOGGLE_LABELS = { "gui.last_horizon.menu_gradients",
            "gui.last_horizon.crisp_textures", "gui.last_horizon.hide_hud", "gui.last_horizon.hide_player",
            "gui.last_horizon.hide_hand", "gui.last_horizon.capture_on_disconnect" };

    private final Screen parent;
    private final Button[] toggles = new Button[TOGGLE_LABELS.length];
    private int top;
    private int left;
    private int right;
    private int columnWidth;
    private int rowHeight;
    private int actionY;

    public LastHorizonConfigScreen(Screen parent) {
        super(Component.translatable("gui.last_horizon.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        clearWidgets();
        calculateLayout();
        addRenderableOnly(this::drawPanels);
        addRenderableOnly(this::drawHeadings);
        for (int i = 0; i < SLIDER_LABELS.length; i++) {
            final int rowY = top + rowHeight * i;
            final Component label = Component.translatable(SLIDER_LABELS[i]);
            addRenderableOnly((graphics, mouseX, mouseY, partialTick) -> graphics.text(font, label, left + 8, rowY + 2,
                    0xFFDDDDDD));
            int sliderId = i;
            int sliderHeight = Math.min(20, rowHeight - 15);
            int sliderY = rowY + (rowHeight - sliderHeight + font.lineHeight + 2) / 2;
            SettingSlider slider = new SettingSlider(left + 8, sliderY, columnWidth - 16, sliderHeight, sliderId);
            slider.setTooltip(Tooltip.create(Component.translatable(SLIDER_TOOLTIPS[i])));
            addRenderableWidget(slider);
        }
        for (int i = 0; i < TOGGLE_LABELS.length; i++) {
            final int option = i;
            int rowY = top + rowHeight * i;
            Button toggle = Button.builder(toggleMessage(i), button -> {
                LastHorizonClient.toggleBooleanOption(option);
                updateToggleLabels();
            }).bounds(right, rowY + (rowHeight - 20) / 2, columnWidth, 20)
                    .tooltip(Tooltip.create(Component.translatable("gui.last_horizon.tooltip." + (i + 4)))).build();
            toggles[i] = addRenderableWidget(toggle);
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.last_horizon.reset"), button -> {
            LastHorizonClient.resetSettings();
            minecraft.gui.setScreen(new LastHorizonConfigScreen(parent));
        }).bounds(left, actionY, columnWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.last_horizon.tooltip.reset"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(right, actionY, columnWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.last_horizon.tooltip.done"))).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, Math.max(2, top - 28), 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private void calculateLayout() {
        int gap = 8;
        columnWidth = Math.min(205, (width - 3 * gap) / 2);
        left = width / 2 - gap / 2 - columnWidth;
        right = width / 2 + gap / 2;
        rowHeight = Math.min(42, Math.max(28, (height - 100) / 6));
        top = Math.max(24, Math.min((height - rowHeight * 6 - 46) / 2 + 20, height - rowHeight * 6 - 46));
        actionY = Math.min(height - 28, top + rowHeight * 6 + 20);
    }

    private void drawPanels(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int panelTop = top - 20;
        int panelBottom = top + rowHeight * 6 + 2;
        drawPanel(graphics, left - 6, panelTop, columnWidth + 12, panelBottom - panelTop);
        drawPanel(graphics, right - 6, panelTop, columnWidth + 12, panelBottom - panelTop);
    }

    private void drawHeadings(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.centeredText(font, Component.translatable("gui.last_horizon.panorama"), left + columnWidth / 2,
                top - 12, 0xFFAAAAAA);
        graphics.centeredText(font, Component.translatable("gui.last_horizon.capture"), right + columnWidth / 2,
                top - 12, 0xFFAAAAAA);
    }

    private void drawPanel(GuiGraphicsExtractor graphics, int x, int y, int panelWidth, int panelHeight) {
        graphics.fill(x, y, x + panelWidth, y + panelHeight, 0x50101520);
        graphics.fill(x, y, x + panelWidth, y + 1, 0xA06688BB);
        graphics.fill(x, y, x + 1, y + panelHeight, 0x704C5C73);
        graphics.fill(x + panelWidth - 1, y, x + panelWidth, y + panelHeight, 0x704C5C73);
        graphics.fill(x, y + panelHeight - 1, x + panelWidth, y + panelHeight, 0x704C5C73);
    }

    private Component toggleMessage(int option) {
        return Component.translatable(TOGGLE_LABELS[option], Component.translatable(
                LastHorizonClient.getBooleanOption(option) ? "gui.last_horizon.on" : "gui.last_horizon.off"));
    }

    private void updateToggleLabels() {
        for (int i = 0; i < toggles.length; i++) {
            if (toggles[i] != null) {
                toggles[i].setMessage(toggleMessage(i));
            }
        }
    }

    private static final class SettingSlider extends AbstractSliderButton {
        private int settingId = -1;

        private SettingSlider(int x, int y, int width, int height, int settingId) {
            super(x, y, width, height, Component.empty(), LastHorizonClient.getSliderValue(settingId));
            this.settingId = settingId;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (settingId >= 0) {
                setMessage(LastHorizonClient.getSliderMessage(settingId));
            }
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            super.onClick(event, doubleClick);
            previewValue();
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double mouseX, double mouseY) {
            super.onDrag(event, mouseX, mouseY);
            previewValue();
        }

        @Override
        protected void applyValue() {
            if (settingId >= 0) {
                LastHorizonClient.setSliderValue(settingId, value);
                updateMessage();
            }
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            super.onRelease(event);
            if (settingId >= 0) {
                LastHorizonClient.saveSliderChanges(settingId);
            }
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            boolean handled = super.keyPressed(event);
            if (handled && settingId >= 0) {
                LastHorizonClient.saveSliderChanges(settingId);
            }
            return handled;
        }

        private void previewValue() {
            if (settingId >= 0) {
                LastHorizonClient.setSliderValue(settingId, value);
                updateMessage();
            }
        }
    }
}
