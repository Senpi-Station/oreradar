package com.senpi.oreradar.config;

import com.senpi.oreradar.OreRadarClient;
import com.senpi.oreradar.scan.OreType;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Consumer;

/** Entry point for the settings screen. */
public final class ConfigScreens {
    private ConfigScreens() {}

    public static Screen create(Screen parent) { return new SettingsScreen(parent); }

    /** Plain vanilla settings screen. Changes apply immediately and are saved on close. */
    private static final class SettingsScreen extends Screen {
        private final Screen parent;

        SettingsScreen(Screen parent) {
            super(Component.translatable("title.oreradar.config"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            OreRadarConfig c = OreRadarClient.getConfig();
            int x = 30, y = 30, w = 280;
            toggle(x, y, w, "key.oreradar.toggle", () -> c.enabled, v -> c.enabled = v); y += 24;
            toggle(x, y, w, "hud.oreradar.mode_seed", () -> c.seedMode, v -> c.seedMode = v); y += 24;
            toggle(x, y, w, "title.oreradar.limit_y", () -> c.limitY, v -> c.limitY = v); y += 28;
            for (OreType type : OreType.values()) {
                toggle(x, y, w, "ore.oreradar." + type.id.replace("_ore", ""),
                        () -> c.isOreEnabled(type), v -> c.setOreEnabled(type, v));
                y += 22;
            }
            y += 6;
            stepper(x, y, "Distance", () -> c.distance, d -> c.distance += d); y += 24;
            stepper(x, y, "Y min", () -> c.yMin, d -> c.yMin += d); y += 24;
            stepper(x, y, "Y max", () -> c.yMax, d -> c.yMax += d); y += 28;
            addRenderableWidget(Button.builder(Component.translatable("key.oreradar.rescan"),
                    b -> OreRadarClient.getScanner().forceRescanNow()).bounds(x, y, w, 20).build());
        }

        private void toggle(int x, int y, int w, String labelKey, BooleanSupplier get, Consumer<Boolean> set) {
            Component label = Component.translatable(labelKey);
            Button b = Button.builder(text(label, get.getAsBoolean()), btn -> {
                set.accept(!get.getAsBoolean());
                btn.setMessage(text(label, get.getAsBoolean()));
            }).bounds(x, y, w, 20).build();
            addRenderableWidget(b);
        }

        private static Component text(Component label, boolean on) {
            return label.copy().append(on ? " [ON]" : " [OFF]");
        }

        /** "-" [value] "+" row; the middle button is a read-only value display. */
        private void stepper(int x, int y, String name, IntSupplier get, IntConsumer add) {
            Button value = Button.builder(Component.literal(name + ": " + get.getAsInt()), b -> {})
                    .bounds(x + 24, y, 232, 20).build();
            value.active = false;
            IntConsumer bump = d -> {
                add.accept(d);
                OreRadarClient.getConfig().validate();
                value.setMessage(Component.literal(name + ": " + get.getAsInt()));
            };
            addRenderableWidget(Button.builder(Component.literal("-"), b -> bump.accept(-8)).bounds(x, y, 20, 20).build());
            addRenderableWidget(value);
            addRenderableWidget(Button.builder(Component.literal("+"), b -> bump.accept(8)).bounds(x + 260, y, 20, 20).build());
        }

        @Override
        public void onClose() {
            OreRadarClient.getConfig().validate();
            OreRadarClient.saveConfig();
            minecraft.gui.setScreen(parent);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
