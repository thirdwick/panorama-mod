package com.thirdwick.lasthorizon.forge189;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import java.io.IOException;
import java.util.List;

public final class GuiLastHorizonConfig extends GuiScreen {
    private static final int BLUR = 0;
    private static final int ROTATION_SPEED = 1;
    private static final int FIELD_OF_VIEW = 2;
    private static final int CAPTURE_RESOLUTION = 3;
    private static final int MENU_GRADIENTS = 4;
    private static final int CRISP_TEXTURES = 5;
    private static final int HIDE_HUD = 6;
    private static final int HIDE_PLAYER = 7;
    private static final int HIDE_HAND = 8;
    private static final int CAPTURE_ON_DISCONNECT = 9;
    private static final int RESET = 10;
    private static final int DONE = 11;
    private static final int ROW_COUNT = 6;
    private static final int[] SLIDER_IDS = { BLUR, ROTATION_SPEED, FIELD_OF_VIEW, CAPTURE_RESOLUTION };

    private final GuiScreen parent;
    private final LastHorizonForge mod;
    private GuiButton[] settingButtons;
    private int rowHeight;
    private int top;
    private int left;
    private int right;
    private int columnWidth;
    private int actionY;
    private int draggingSlider = -1;
    private String previousTooltipKey;
    private long tooltipHoverStart;

    public GuiLastHorizonConfig(GuiScreen parent, LastHorizonForge mod) {
        this.parent = parent;
        this.mod = mod;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        calculateLayout();
        settingButtons = new GuiButton[10];
        addSettingButton(MENU_GRADIENTS, 0);
        addSettingButton(CRISP_TEXTURES, 1);
        addSettingButton(HIDE_HUD, 2);
        addSettingButton(HIDE_PLAYER, 3);
        addSettingButton(HIDE_HAND, 4);
        addSettingButton(CAPTURE_ON_DISCONNECT, 5);
        buttonList.add(new GuiButton(RESET, left, actionY, columnWidth, 20, I18n.format("gui.last_horizon.reset")));
        buttonList.add(new GuiButton(DONE, right, actionY, columnWidth, 20, I18n.format("gui.done")));
        updateLabels();
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        switch (button.id) {
        case MENU_GRADIENTS:
            mod.toggleMenuGradients();
            break;
        case CRISP_TEXTURES:
            mod.toggleCrispTextures();
            break;
        case HIDE_HUD:
            mod.toggleHideHud();
            break;
        case HIDE_PLAYER:
            mod.toggleHideLocalPlayer();
            break;
        case HIDE_HAND:
            mod.toggleHideHand();
            break;
        case CAPTURE_ON_DISCONNECT:
            mod.toggleCaptureOnDisconnect();
            break;
        case RESET:
            mod.resetSettings();
            break;
        case DONE:
            mc.displayGuiScreen(parent);
            return;
        default:
            return;
        }
        updateLabels();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 0) {
            int slider = sliderAt(mouseX, mouseY);
            if (slider >= 0) {
                draggingSlider = slider;
                updateSlider(mouseX);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (draggingSlider >= 0 && clickedMouseButton == 0) {
            updateSlider(mouseX);
        } else {
            super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state == 0 && draggingSlider >= 0) {
            int slider = draggingSlider;
            updateSlider(mouseX);
            draggingSlider = -1;
            mod.saveSliderChanges(slider);
            updateLabels();
            return;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == 1) {
            mc.displayGuiScreen(parent);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        calculateLayout();
        drawSectionPanels();
        drawCenteredString(fontRendererObj, I18n.format("gui.last_horizon.title"), width / 2, top - 28, 0xFFFFFF);
        drawCenteredString(fontRendererObj, I18n.format("gui.last_horizon.panorama"), left + columnWidth / 2, top - 12,
                0xAAAAAA);
        drawCenteredString(fontRendererObj, I18n.format("gui.last_horizon.capture"), right + columnWidth / 2, top - 12,
                0xAAAAAA);
        super.drawScreen(mouseX, mouseY, partialTicks);
        drawSliders(mouseX, mouseY);
        drawTooltip(mouseX, mouseY);
    }

    private void calculateLayout() {
        int gap = 8;
        columnWidth = Math.min(205, (width - 3 * gap) / 2);
        left = width / 2 - gap / 2 - columnWidth;
        right = width / 2 + gap / 2;
        rowHeight = Math.min(38, Math.max(28, (height - 156) / ROW_COUNT));
        top = Math.max(44, (height - rowHeight * ROW_COUNT) / 2 - 2);
        actionY = Math.min(height - 28, top + rowHeight * ROW_COUNT + 20);
    }

    private void addSettingButton(int id, int row) {
        GuiButton button = new GuiButton(id, right, top + rowHeight * row + (rowHeight - 20) / 2, columnWidth, 20, "");
        buttonList.add(button);
        settingButtons[id] = button;
    }

    private void updateLabels() {
        settingButtons[MENU_GRADIENTS].displayString = toggleLabel("gui.last_horizon.menu_gradients",
                mod.hasMenuGradients());
        settingButtons[CRISP_TEXTURES].displayString = toggleLabel("gui.last_horizon.crisp_textures",
                mod.isCrispTextures());
        settingButtons[HIDE_HUD].displayString = toggleLabel("gui.last_horizon.hide_hud", mod.hidesHud());
        settingButtons[HIDE_PLAYER].displayString = toggleLabel("gui.last_horizon.hide_player", mod.hidesLocalPlayer());
        settingButtons[HIDE_HAND].displayString = toggleLabel("gui.last_horizon.hide_hand", mod.hidesHand());
        settingButtons[CAPTURE_ON_DISCONNECT].displayString = toggleLabel("gui.last_horizon.capture_on_disconnect",
                mod.capturesOnDisconnect());
    }

    private String toggleLabel(String key, boolean enabled) {
        return I18n.format(key, I18n.format(enabled ? "gui.last_horizon.on" : "gui.last_horizon.off"));
    }

    private void drawSliders(int mouseX, int mouseY) {
        String[] labels = { I18n.format("gui.last_horizon.blur_label"),
                I18n.format("gui.last_horizon.rotation_speed_label"),
                I18n.format("gui.last_horizon.field_of_view_label"),
                I18n.format("gui.last_horizon.capture_resolution_label") };
        String[] values = { mod.getBlurLabel(), mod.getRotationSpeedLabel(), mod.getFieldOfViewLabel(),
                mod.getCaptureResolutionLabel() };
        int trackLeft = left + 8;
        int trackRight = left + columnWidth - 8;
        for (int i = 0; i < SLIDER_IDS.length; i++) {
            int rowY = top + rowHeight * i;
            float value = mod.getSliderValue(SLIDER_IDS[i]);
            boolean hovered = mouseX >= left && mouseX < left + columnWidth && mouseY >= rowY
                    && mouseY < rowY + rowHeight;
            int textColor = hovered ? 0xFFFFFF : 0xDDDDDD;
            drawString(fontRendererObj, labels[i], left + 8, rowY + 2, textColor);
            drawRightAligned(values[i], left + columnWidth - 8, rowY + 2, textColor);
            int railY = rowY + (rowHeight + fontRendererObj.FONT_HEIGHT - 1) / 2;
            drawRect(trackLeft, railY, trackRight, railY + 3, 0xFF333333);
            int knobX = trackLeft + Math.round((trackRight - trackLeft) * value);
            drawRect(trackLeft, railY, knobX, railY + 3, 0xFF6688BB);
            drawRect(knobX - 3, railY - 3, knobX + 4, railY + 6,
                    draggingSlider == SLIDER_IDS[i] ? 0xFFFFFFFF : 0xFFCCCCCC);
        }
    }

    private void drawTooltip(int mouseX, int mouseY) {
        String tooltipKey = tooltipAt(mouseX, mouseY);
        if (tooltipKey == null) {
            previousTooltipKey = null;
            return;
        }
        if (!tooltipKey.equals(previousTooltipKey)) {
            previousTooltipKey = tooltipKey;
            tooltipHoverStart = Minecraft.getSystemTime();
            return;
        }
        if (Minecraft.getSystemTime() - tooltipHoverStart < 300L) {
            return;
        }
        int panelWidth = Math.min(width - 16, columnWidth * 2 + 28);
        List<String> lines = fontRendererObj.listFormattedStringToWidth(I18n.format(tooltipKey),
                Math.max(80, panelWidth - 16));
        int lineHeight = fontRendererObj.FONT_HEIGHT;
        int panelHeight = lines.size() * lineHeight + 8;
        int panelTop = Math.max(4, actionY - panelHeight - 5);
        int panelLeft = (width - panelWidth) / 2;
        drawRect(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight, 0xE0101218);
        drawRect(panelLeft, panelTop, panelLeft + panelWidth, panelTop + 1, 0xFF6688BB);
        for (int i = 0; i < lines.size(); i++) {
            drawString(fontRendererObj, lines.get(i), panelLeft + 8, panelTop + 4 + i * lineHeight, 0xEEEEEE);
        }
    }

    private void drawSectionPanels() {
        int panelTop = top - 20;
        int panelBottom = top + rowHeight * ROW_COUNT + 2;
        drawPanel(left - 6, panelTop, columnWidth + 12, panelBottom - panelTop);
        drawPanel(right - 6, panelTop, columnWidth + 12, panelBottom - panelTop);
    }

    private void drawPanel(int x, int y, int panelWidth, int panelHeight) {
        drawRect(x, y, x + panelWidth, y + panelHeight, 0x50101520);
        drawRect(x, y, x + panelWidth, y + 1, 0xA06688BB);
        drawRect(x, y, x + 1, y + panelHeight, 0x704C5C73);
        drawRect(x + panelWidth - 1, y, x + panelWidth, y + panelHeight, 0x704C5C73);
        drawRect(x, y + panelHeight - 1, x + panelWidth, y + panelHeight, 0x704C5C73);
    }

    private String tooltipAt(int mouseX, int mouseY) {
        int slider = sliderAt(mouseX, mouseY);
        if (slider >= 0) {
            return "gui.last_horizon.tooltip." + slider;
        }
        for (GuiButton button : settingButtons) {
            if (button != null && button.isMouseOver()) {
                return "gui.last_horizon.tooltip." + button.id;
            }
        }
        if (mouseX >= left && mouseX < left + columnWidth && mouseY >= actionY && mouseY < actionY + 20) {
            return "gui.last_horizon.tooltip.reset";
        }
        if (mouseX >= right && mouseX < right + columnWidth && mouseY >= actionY && mouseY < actionY + 20) {
            return "gui.last_horizon.tooltip.done";
        }
        return null;
    }

    private int sliderAt(int mouseX, int mouseY) {
        if (mouseX < left || mouseX >= left + columnWidth) {
            return -1;
        }
        int row = (mouseY - top) / rowHeight;
        return mouseY >= top && row >= 0 && row < SLIDER_IDS.length ? SLIDER_IDS[row] : -1;
    }

    private void updateSlider(int mouseX) {
        float value = (mouseX - (left + 8.0F)) / (columnWidth - 16.0F);
        mod.setSliderValue(draggingSlider, Math.max(0.0F, Math.min(1.0F, value)));
    }

    private void drawRightAligned(String text, int rightX, int y, int color) {
        drawString(fontRendererObj, text, rightX - fontRendererObj.getStringWidth(text), y, color);
    }
}
