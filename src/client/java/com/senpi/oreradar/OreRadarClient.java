package com.senpi.oreradar;

import com.senpi.oreradar.command.OreRadarCommands;
import com.senpi.oreradar.config.OreRadarConfig;
import com.senpi.oreradar.input.Keybinds;
import com.senpi.oreradar.render.HudRenderer;
import com.senpi.oreradar.render.OreRenderer;
import com.senpi.oreradar.scan.OreScanner;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

/** Client entrypoint: wires config, scanner, renderer, HUD, keybinds and commands. */
public final class OreRadarClient implements ClientModInitializer {
    private static final OreRadarConfig CONFIG = new OreRadarConfig();
    private static OreScanner scanner;
    private static OreRenderer renderer;
    private static HudRenderer hud;

    public static OreRadarConfig getConfig() { return CONFIG; }
    public static OreScanner getScanner() { return scanner; }
    public static OreRenderer getRenderer() { return renderer; }
    public static HudRenderer getHud() { return hud; }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("oreradar.json");
    }

    public static void saveConfig() { CONFIG.save(configPath()); }

    @Override
    public void onInitializeClient() {
        CONFIG.load(configPath());
        scanner = new OreScanner(CONFIG);
        renderer = new OreRenderer(scanner, CONFIG);
        hud = new HudRenderer(scanner, CONFIG);

        OreRenderer.register(renderer);
        HudRenderer.register(hud);
        Keybinds.register();
        OreRadarCommands.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            scanner.tick();
            Keybinds.tick();
        });
    }
}
