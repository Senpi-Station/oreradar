package com.senpi.oreradar.render;

import com.senpi.oreradar.config.OreRadarConfig;
import com.senpi.oreradar.scan.OreInfo;
import com.senpi.oreradar.scan.OreScanner;

import java.util.List;

/**
 * Through-wall ore highlights.
 *
 * What is done: ore selection (nearest N), colours/alpha and the vertex geometry
 * (see {@link OreGeometry}, unit-tested).
 *
 * What is NOT done, deliberately: the GPU submission. The 26.2 Fabric docs
 * ("Rendering in the World") describe a two-phase design - extraction, then drawing -
 * using LevelExtractionEvents.END_EXTRACTION, LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN
 * (package net.fabricmc.fabric.api.client.rendering.v1.level), a RenderPipeline with
 * withDepthStencilState(Optional.empty()) and a StagedVertexBuffer, with the camera
 * position at context.levelState().cameraRenderState.pos. I could not read the
 * reference source for the buffer/command-encoder calls, so they are not guessed here.
 * Follow that page: implement a Sink that writes into the staged vertex buffer's
 * builder, call {@link #emit}, then upload and draw. Use one pipeline per topology
 * (quads for filled boxes, lines for outlines and tracers).
 */
public final class OreRenderer {
    private static final double BOX_SIZE = 1.05;

    private final OreScanner scanner;
    private final OreRadarConfig config;
    private List<OreInfo> extracted = List.of();

    public OreRenderer(OreScanner scanner, OreRadarConfig config) {
        this.scanner = scanner;
        this.config = config;
    }

    public static void register(OreRenderer renderer) {
        // TODO(26.2): LevelExtractionEvents.END_EXTRACTION.register(ctx -> renderer.extract());
        // TODO(26.2): LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(ctx -> draw with renderer.emit(...))
    }

    /** Extraction phase: snapshot what to draw (cheap; the list is already sorted and gated). */
    public void extract() {
        if (!config.enabled || !scanner.isAllowed()) {
            extracted = List.of();
            return;
        }
        List<OreInfo> ores = scanner.getNearbyOres();
        int max = config.maxBoxesClamped();
        extracted = ores.size() > max ? ores.subList(0, max) : ores;
    }

    /** Writes geometry for the extracted ores; camera position makes coordinates camera-relative. */
    public void emit(OreGeometry.Sink quads, OreGeometry.Sink lines, double camX, double camY, double camZ) {
        float alpha = config.getFilledAlpha();
        for (OreInfo o : extracted) {
            int rgb = config.colorFor(o.type());
            int x = o.pos().getX(), y = o.pos().getY(), z = o.pos().getZ();
            if (config.showFilled && alpha > 0f) {
                OreGeometry.filledBlock(quads, x, y, z, BOX_SIZE, camX, camY, camZ, OreGeometry.argb(rgb, alpha));
            }
            if (config.outlines) {
                OreGeometry.outlineBlock(lines, x, y, z, BOX_SIZE, camX, camY, camZ, OreGeometry.argb(rgb, 1f));
            }
            if (config.showTracers) {
                OreGeometry.tracer(lines, x, y, z, camX, camY, camZ, OreGeometry.argb(rgb, 1f));
            }
        }
    }
}
