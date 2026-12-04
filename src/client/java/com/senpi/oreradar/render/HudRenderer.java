package com.senpi.oreradar.render;

import com.senpi.oreradar.config.OreRadarConfig;
import com.senpi.oreradar.scan.OreInfo;
import com.senpi.oreradar.scan.OreScanner;
import com.senpi.oreradar.scan.OreType;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * HUD text. {@link #buildLines()} is pure logic; {@link #register} wires it to the
 * Fabric 26.2 HUD element system so the mode/distance/seed/counts overlay actually
 * appears on screen top-left (or bottom-left when {@code !config.hudAtTop}) at
 * 9px line spacing.
 *
 * VERIFY: HudElementRegistry.addLast() identifier naming, GuiGraphicsExtractor.text()
 * signature, and screen dimension handling in 26.2.
 */
public final class HudRenderer {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("oreradar", "hud");

    private final OreScanner scanner;
    private final OreRadarConfig config;

    public HudRenderer(OreScanner scanner, OreRadarConfig config) {
        this.scanner = scanner;
        this.config = config;
    }

    /**
     * Registers a HUD element that draws {@link #buildLines()} each frame.
     * Runs on the client render thread via Fabric's HUD element system.
     */
    public static void register(HudRenderer hud) {
        HudElementRegistry.addLast(HUD_ID, new HudElement() {
            @Override
            public void extractRenderState(GuiGraphicsExtractor extractor, DeltaTracker deltaTracker) {
                List<String> lines = hud.buildLines();
                if (lines.isEmpty()) return;

                Minecraft mc = Minecraft.getInstance();
                Font font = mc.font;
                int x = 2;
                int windowHeight = extractor.guiHeight();
                int startY = hud.config.hudAtTop ? 2 : windowHeight - 2 - lines.size() * 9;

                for (int i = 0; i < lines.size(); i++) {
                    extractor.text(font, lines.get(i), x, startY + i * 9, 0xFFFFFF, true);
                }
            }
        });
    }

    public List<String> buildLines() {
        List<String> lines = new ArrayList<>();
        if (!config.enabled) return lines;
        if (!scanner.isAllowed()) {
            lines.add("Ore Radar - disabled on multiplayer");
            return lines;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return lines;

        String mode = scanner.currentMode() == OreScanner.Mode.SEED ? "Seed Mode" : "Loaded Chunks Mode";
        lines.add("Ore Radar - " + mode + " - Distance: " + config.getDistance());
        String key = com.senpi.oreradar.scan.WorldKey.current();
        if (key != null && config.getSeed(key) != null) lines.add("Seed saved for this world");
        if (scanner.isScanning()) lines.add("Scanning...");

        List<OreInfo> near = scanner.getNearbyOres();
        Map<OreType, Integer> counts = new EnumMap<>(OreType.class);
        for (OreInfo info : near) counts.merge(info.type(), 1, Integer::sum);
        StringBuilder sb = new StringBuilder("Ores in range:");
        for (OreType t : OreType.values()) {
            int c = counts.getOrDefault(t, 0);
            if (c > 0) sb.append(' ').append(t.displayName).append(':').append(c);
        }
        lines.add(sb.toString());

        if (config.showLabels) {
            BlockPos p = mc.player.blockPosition();
            int shown = 0;
            for (OreInfo info : near) {
                if (shown++ >= config.maxLabelsClamped()) break;
                double d = Math.sqrt(info.pos().distSqr(p));
                lines.add(info.type().displayName + " " + Math.round(d) + "m");
            }
        }
        return lines;
    }
}
