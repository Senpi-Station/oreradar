package com.senpi.oreradar.input;

import com.mojang.blaze3d.platform.InputConstants;
import com.senpi.oreradar.OreRadarClient;
import com.senpi.oreradar.config.ConfigScreens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Keybinds (rebindable in Controls). */
public final class Keybinds {
    // VERIFY in 26.2: KeyMapping constructor (a category argument was added in recent versions),
    // InputConstants location and the Fabric registration helper.
    public static final KeyMapping TOGGLE = new KeyMapping("key.oreradar.toggle", InputConstants.KEY_K, KeyMapping.Category.MISC);
    public static final KeyMapping OPEN_CONFIG = new KeyMapping("key.oreradar.open_config", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);
    public static final KeyMapping RESCAN = new KeyMapping("key.oreradar.rescan", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);
    private static final List<KeyMapping> ALL = List.of(TOGGLE, OPEN_CONFIG, RESCAN);

    public static void register() {
        // VERIFY: Fabric helper name/package for registering key mappings in 26.2
        for (KeyMapping m : ALL) net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(m);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            OreRadarClient.getConfig().enabled = !OreRadarClient.getConfig().enabled;
            OreRadarClient.saveConfig();
        }
        while (OPEN_CONFIG.consumeClick()) {
            if (mc.gui.screen() == null) mc.gui.setScreen(ConfigScreens.create(null)); // Gui#setScreen per the 26.2 primer
        }
        while (RESCAN.consumeClick()) OreRadarClient.getScanner().forceRescanNow();
    }
}
