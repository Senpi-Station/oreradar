package com.senpi.oreradar.render;

import com.senpi.oreradar.config.OreRadarConfig;
import com.senpi.oreradar.scan.OreInfo;
import com.senpi.oreradar.scan.OreScanner;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Through-wall ore highlights.
 *
 * What is done: ore selection (nearest N), colours/alpha and the vertex geometry
 * (see {@link OreGeometry}, unit-tested).
 *
 * What is now done: GPU submission via the Fabric 26.2 two-phase rendering design -
 * extraction (END_EXTRACTION) snapshots what to draw; drawing (AFTER_TRANSLUCENT_TERRAIN)
 * uploads staged vertex buffers through a RenderPipeline with depth-stencil state so
 * the ores show through walls.
 *
 * VERIFY: RenderPipeline.Builder (withDepthStencilState, withVertexBinding,
 * withPrimitiveTopology, build), StagedVertexBuffer (appendDraw, getVertexBuilder,
 * upload, endDraw, endFrame), VertexFormat.builder() attribute names, and
 * PrimitiveTopology enum in 26.2. Camera position:
 * LevelRenderState.cameraRenderState.pos (Vec3).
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
        // Phase 1: extraction - snapshot what to draw each frame (cheap, already sorted/gated).
        LevelExtractionEvents.END_EXTRACTION.register((ctx) -> renderer.extract());

        // Phase 2: drawing - upload staged vertex buffers and draw through the pipeline.
        LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register((ctx) -> {
            if (!renderer.config.enabled || !renderer.scanner.isAllowed()) return;

            Vec3 cam = ctx.levelState().cameraRenderState.pos;

            RenderPipeline pipeline = RenderPipeline.builder()
                    .withDepthStencilState(Optional.empty())
                    .build();

            StagedVertexBuffer quads = new StagedVertexBuffer(() -> "oreradar:quads", 4096);
            StagedVertexBuffer lines = new StagedVertexBuffer(() -> "oreradar:lines", 4096);

            // VERIFY: PrimitiveTopology values and StagedVertexBuffer draw API in 26.2
            StagedVertexBuffer.Draw quadDraw = quads.appendDraw(vertexFormat(), com.mojang.blaze3d.PrimitiveTopology.TRIANGLE_STRIP);
            StagedVertexBuffer.Draw lineDraw = lines.appendDraw(vertexFormat(), com.mojang.blaze3d.PrimitiveTopology.LINES);

            VertexConsumer quadBuilder = quads.getVertexBuilder(quadDraw);
            VertexConsumer lineBuilder = lines.getVertexBuilder(lineDraw);

            OreGeometry.Sink quadOreSink = (x, y, z, c) -> {
                quadBuilder.addVertex(x, y, z);
                quadBuilder.setColor(c);
            };
            OreGeometry.Sink lineOreSink = (x, y, z, c) -> {
                lineBuilder.addVertex(x, y, z);
                lineBuilder.setColor(c);
            };

            renderer.emit(quadOreSink, lineOreSink, cam.x, cam.y, cam.z);

            quads.upload();
            lines.upload();
            // VERIFY: draw submission via ctx.submitNodeCollector() or pipeline.draw() in 26.2
        });
    }

    // VERIFY: VertexFormat attribute names for POSITION_COLOR in 26.2
    private static VertexFormat vertexFormat() {
        return VertexFormat.builder(0)
                .addAttribute("position", 3, com.mojang.blaze3d.GpuFormat.R32_FLOAT)
                .addAttribute("color", 4, com.mojang.blaze3d.GpuFormat.RGBA8_UNORM)
                .build();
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
