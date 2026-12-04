package com.senpi.oreradar.render;

import com.senpi.oreradar.config.OreRadarConfig;
import com.senpi.oreradar.scan.OreInfo;
import com.senpi.oreradar.scan.OreScanner;
import com.senpi.oreradar.scan.OreType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** HUD text. {@link #buildLines()} is pure logic; only {@link #register} touches the 26.2 HUD API. */
public final class HudRenderer {
    private final OreScanner scanner;
    private final OreRadarConfig config;

    public HudRenderer(OreScanner scanner, OreRadarConfig config) {
        this.scanner = scanner;
        this.config = config;
    }

    /**
     * TODO(26.2): register a HUD element that draws buildLines() top-left (or bottom-left when
     * !config.hudAtTop) at 9px line spacing. The 26.2 primer shows HUD code moved into
     * net.minecraft.client.gui.Hud; confirm Fabric's HUD registration API (HudElementRegistry
     * in recent versions) and the text-drawing call against genSources before wiring it.
     */
    public static void register(HudRenderer hud) {}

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
