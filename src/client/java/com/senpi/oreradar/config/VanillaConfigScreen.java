package com.senpi.oreradar.config;

import com.senpi.oreradar.OreRadarClient;
import com.senpi.oreradar.scan.OreType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Vanilla fallback settings screen (no YACL installed). Simple buttons for the
 * important toggles and number steppers for the distance and y-range.
 * When YACL is present, {@link ConfigScreenFactory} prefers that screen.
 */
public final class VanillaConfigScreen extends Screen {
    private final Screen parent;
    private final List<Runnable> saveActions = new ArrayList<>();

    public VanillaConfigScreen(Screen parent) {
        super(Component.translatable("title.oreradar.config"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        saveActions.clear();
        int y = 30;
        int x = 30;

        // Master toggle + mode
        addToggleButton(x, y, 280, 20, Component.translatable("key.oreradar.toggle"),
                () ->OreRadarClient.getConfig().enabled, v -> OreRadarClient.getConfig().enabled = v);
        y += 26;
        addButton(x, y, 280, 20, Component.translatable("hud.oreradar.mode_seed"),
                () -> setMode(true));
        y += 26;
        addButton(x, y, 280, 20, Component.translatable("hud.oreradar.mode_loaded"),
                () -> setMode(false));
        y += 30;

        // Per-ore toggles
        for (OreType type : OreType.values()) {
            addToggleButton(x, y, 280, 20, Component.translatable("ore." + type.id),
                    () -> OreRadarClient.getConfig().isOreEnabled(type),
                    v -> OreRadarClient.getConfig().setOreEnabled(type, v));
            y += 26;
        }

        // Distance + y range steppers
        addStepper(x, y, 120, "Distance -", -8, () -> OreRadarClient.getConfig().distance -= 8); y += 26;
        addStepper(x + 130, y, 120, "Distance +", +8, () -> OreRadarClient.getConfig().distance += 8); y += 26;
        addStepper(x, y, 120, "Y min -", -8, () -> OreRadarClient.getConfig().yMin -= 8); y += 26;
        addStepper(x + 130, y, 120, "Y min +", +8, () -> OreRadarClient.getConfig().yMin += 8); y += 26;
        addStepper(x, y, 120, "Y max -", -8, () -> OreRadarClient.getConfig().yMax -= 8); y += 26;
        addStepper(x + 130, y, 120, "Y max +", +8, () -> OreRadarClient.getConfig().yMax += 8); y += 30;

        addButton(x, y, 280, 20, Component.translatable("key.oreradar.rescan"),
                () -> OreRadarClient.getScanner().forceRescanNow()); y += 26;
        addButton(x, y, 280, 20, Component.translatable("title.oreradar.config"),
                () -> { OreRadarClient.getConfig().save(); });
    }

    @Override
    public void onClose() {
        OreRadarClient.getConfig().validate();
        OreRadarClient.getConfig().save(OreRadarClient.configFile());
        mc.setScreen(parent);
    }

    // ----- helpers -------------------------------------------------------

    private void setMode(boolean seed) {
        OreRadarClient.getConfig().seedMode = seed;
        OreRadarClient.getConfig().save(OreRadarClient.configFile());
    }

    private void addToggleButton(int x, int y, int w, int h, Component label,
                                 java.util.function.BooleanSupplier state, java.util.function.Consumer<Boolean> setter) {
        // VERIFY: Button constructor in 26.2 (modern signature used here).
        addButton(x, y, w, h, Component.literal(label.getString() + (state.getAsBoolean() ? " [ON]" : " [OFF]")),
                () -> setter.accept(!state.getAsBoolean()));
    }

    private void addStepper(int x, int y, int w, String label, int delta, Runnable action) {
        // VERIFY: Button constructor in 26.2.
        addButton(x, y, w, 20, Component.literal(label), () -> { action.run(); OreRadarClient.getConfig().validate(); });
    }

    private void addButton(int x, int y, int w, int h, Component label, Runnable action) {
        Button button = new Button(x, y, w, h, label, _button -> action.run(), context -> {}); // VERIFY constructor
        addRenderableWidget(button);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
