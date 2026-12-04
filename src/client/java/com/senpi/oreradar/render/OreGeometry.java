package com.senpi.oreradar.render;

/**
 * Pure geometry for ore highlights (no Minecraft dependency, unit-testable).
 * Coordinates are emitted relative to the camera so callers can draw without a
 * model-view translation. Quads are wound counter-clockwise seen from outside.
 */
public final class OreGeometry {
    private OreGeometry() {}

    /** Receives one vertex; color is ARGB. */
    public interface Sink {
        void vertex(float x, float y, float z, int argb);
    }

    /** Opaque-RGB colour plus alpha percentage (0..100) -> ARGB. */
    public static int argb(int rgb, float alpha01) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha01)) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    /** A cube of side {@code size} centred on the block centre (bx+.5, by+.5, bz+.5). */
    public static void filledBlock(Sink s, int bx, int by, int bz, double size,
                                   double camX, double camY, double camZ, int argb) {
        double h = size / 2;
        float x0 = (float) (bx + 0.5 - h - camX), x1 = (float) (bx + 0.5 + h - camX);
        float y0 = (float) (by + 0.5 - h - camY), y1 = (float) (by + 0.5 + h - camY);
        float z0 = (float) (bz + 0.5 - h - camZ), z1 = (float) (bz + 0.5 + h - camZ);
        quad(s, argb, x1, y0, z0,  x1, y1, z0,  x1, y1, z1,  x1, y0, z1); // +X
        quad(s, argb, x0, y0, z0,  x0, y0, z1,  x0, y1, z1,  x0, y1, z0); // -X
        quad(s, argb, x0, y1, z0,  x0, y1, z1,  x1, y1, z1,  x1, y1, z0); // +Y
        quad(s, argb, x0, y0, z0,  x1, y0, z0,  x1, y0, z1,  x0, y0, z1); // -Y
        quad(s, argb, x0, y0, z1,  x1, y0, z1,  x1, y1, z1,  x0, y1, z1); // +Z
        quad(s, argb, x0, y0, z0,  x0, y1, z0,  x1, y1, z0,  x1, y0, z0); // -Z
    }

    /** The 12 edges of the same cube as line pairs (24 vertices). */
    public static void outlineBlock(Sink s, int bx, int by, int bz, double size,
                                    double camX, double camY, double camZ, int argb) {
        double h = size / 2;
        float x0 = (float) (bx + 0.5 - h - camX), x1 = (float) (bx + 0.5 + h - camX);
        float y0 = (float) (by + 0.5 - h - camY), y1 = (float) (by + 0.5 + h - camY);
        float z0 = (float) (bz + 0.5 - h - camZ), z1 = (float) (bz + 0.5 + h - camZ);
        line(s, argb, x0, y0, z0, x1, y0, z0); line(s, argb, x0, y0, z1, x1, y0, z1);
        line(s, argb, x0, y1, z0, x1, y1, z0); line(s, argb, x0, y1, z1, x1, y1, z1);
        line(s, argb, x0, y0, z0, x0, y1, z0); line(s, argb, x1, y0, z0, x1, y1, z0);
        line(s, argb, x0, y0, z1, x0, y1, z1); line(s, argb, x1, y0, z1, x1, y1, z1);
        line(s, argb, x0, y0, z0, x0, y0, z1); line(s, argb, x1, y0, z0, x1, y0, z1);
        line(s, argb, x0, y1, z0, x0, y1, z1); line(s, argb, x1, y1, z0, x1, y1, z1);
    }

    /** Tracer from the camera (origin) to the block centre. */
    public static void tracer(Sink s, int bx, int by, int bz, double camX, double camY, double camZ, int argb) {
        line(s, argb, 0, 0, 0, (float) (bx + 0.5 - camX), (float) (by + 0.5 - camY), (float) (bz + 0.5 - camZ));
    }

    private static void quad(Sink s, int c, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4) {
        s.vertex(x1, y1, z1, c); s.vertex(x2, y2, z2, c); s.vertex(x3, y3, z3, c); s.vertex(x4, y4, z4, c);
    }

    private static void line(Sink s, int c, float x1, float y1, float z1, float x2, float y2, float z2) {
        s.vertex(x1, y1, z1, c); s.vertex(x2, y2, z2, c);
    }
}
