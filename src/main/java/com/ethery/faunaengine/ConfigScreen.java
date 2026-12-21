package com.ethery.faunaengine.client;

import com.ethery.faunaengine.Config;
import com.ethery.faunaengine.PopulationManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ConfigScreen extends Screen {
    private final Screen parent;

    private boolean enableDespawning;
    private boolean enableRespawning;

    private EditBox scanIntervalBox;
    private EditBox despawnRadiusBox;
    private EditBox spawnRadiusBox;
    private EditBox maxPerTypeBox;
    private EditBox respawnCooldownBox;
    private EditBox globalCooldownBox;

    public ConfigScreen(Screen parent) {
        super(Component.literal("Ethery FaunaEngine Configuration"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.enableDespawning = Config.SERVER_CONFIG.enableDespawning.get();
        this.enableRespawning = Config.SERVER_CONFIG.enableRespawning.get();

        int centerX = this.width / 2;
        int leftCol = centerX - 185;
        int rightCol = centerX + 35;

        // Dynamically scale row spacing so it never overlaps Save & Done on smaller windows
        int topY = 30;
        int bottomY = this.height - 26;
        int rowHeight = Math.min(24, (bottomY - topY - 32) / 7);
        int y = topY;

        // Row 1: Master Boolean Toggles
        this.addRenderableWidget(CycleButton.onOffBuilder(this.enableDespawning)
                .create(leftCol, y, 175, 18, Component.literal("Despawning"),
                        (btn, val) -> this.enableDespawning = val));

        this.addRenderableWidget(CycleButton.onOffBuilder(this.enableRespawning)
                .create(rightCol, y, 150, 18, Component.literal("Respawning"),
                        (btn, val) -> this.enableRespawning = val));

        y += rowHeight + 4;

        this.scanIntervalBox = createNumberBox(rightCol, y, Config.SERVER_CONFIG.scanIntervalTicks.get());
        y += rowHeight;

        this.maxPerTypeBox = createNumberBox(rightCol, y, Config.SERVER_CONFIG.maxAnimalsPerType.get());
        y += rowHeight;

        this.despawnRadiusBox = createNumberBox(rightCol, y, Config.SERVER_CONFIG.despawnRadius.get());
        y += rowHeight;

        this.spawnRadiusBox = createNumberBox(rightCol, y, Config.SERVER_CONFIG.spawnRadius.get());
        y += rowHeight;

        this.respawnCooldownBox = createNumberBox(rightCol, y, Config.SERVER_CONFIG.respawnCooldownTicks.get());
        y += rowHeight;

        this.globalCooldownBox = createNumberBox(rightCol, y, Config.SERVER_CONFIG.globalSpawnCooldownTicks.get());

        // Bottom Buttons: Save & Done / Cancel
        this.addRenderableWidget(Button.builder(Component.literal("Save & Done"), btn -> {
            saveSettings();
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(leftCol, bottomY, 175, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(rightCol, bottomY, 150, 20).build());
    }

    private EditBox createNumberBox(int x, int y, int initialValue) {
        EditBox box = new EditBox(this.font, x, y, 150, 18, Component.empty());
        box.setValue(String.valueOf(initialValue));
        box.setFilter(s -> s.matches("\\d*")); // Digits only
        this.addRenderableWidget(box);
        return box;
    }

    private void saveSettings() {
        Config.SERVER_CONFIG.enableDespawning.set(this.enableDespawning);
        Config.SERVER_CONFIG.enableRespawning.set(this.enableRespawning);

        Config.SERVER_CONFIG.scanIntervalTicks.set(parseClamped(scanIntervalBox, 20, 120000, 200));
        Config.SERVER_CONFIG.maxAnimalsPerType.set(parseClamped(maxPerTypeBox, 1, 50, 3));
        Config.SERVER_CONFIG.despawnRadius.set(parseClamped(despawnRadiusBox, 24, 512, 128));
        Config.SERVER_CONFIG.spawnRadius.set(parseClamped(spawnRadiusBox, 24, 512, 64));
        Config.SERVER_CONFIG.respawnCooldownTicks.set(parseClamped(respawnCooldownBox, 120, 720000, 12000));
        Config.SERVER_CONFIG.globalSpawnCooldownTicks.set(parseClamped(globalCooldownBox, 0, 720000, 3600));

        Config.SERVER_SPEC.save();
        PopulationManager.onConfigReady();
    }

    private int parseClamped(EditBox box, int min, int max, int fallback) {
        try {
            int val = Integer.parseInt(box.getValue());
            return Math.max(min, Math.min(max, val));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);

        int leftCol = (this.width / 2) - 185;
        int topY = 30;
        int bottomY = this.height - 26;
        int rowHeight = Math.min(24, (bottomY - topY - 32) / 7);
        int y = topY + rowHeight + 8;

        graphics.drawString(this.font, "Scan Interval (20-120000t):", leftCol, y, 0xDDDDDD);
        y += rowHeight;
        graphics.drawString(this.font, "Max Per Type (1-50):", leftCol, y, 0xDDDDDD);
        y += rowHeight;
        graphics.drawString(this.font, "Despawn Radius (24-512):", leftCol, y, 0xDDDDDD);
        y += rowHeight;
        graphics.drawString(this.font, "Respawn Radius (24-512):", leftCol, y, 0xDDDDDD);
        y += rowHeight;
        graphics.drawString(this.font, "Type Cooldown (120-720000t):", leftCol, y, 0xDDDDDD);
        y += rowHeight;
        graphics.drawString(this.font, "Global Cooldown (0-720000t):", leftCol, y, 0xDDDDDD);

        super.render(graphics, mouseX, mouseY, partialTick);
    }



    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(this.parent);
    }
}
