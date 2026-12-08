package com.streamvault;

import net.minecraft.client.gui.DrawContext;

/** Small drawing helpers for the neon "client" look. */
public final class Fx {
    private Fx() { }

    /** Rectangle with 1px cut corners. */
    public static void rrect(DrawContext c, int x, int y, int w, int h, int col) {
        c.fill(x + 1, y, x + w - 1, y + h, col);
        c.fill(x, y + 1, x + 1, y + h - 1, col);
        c.fill(x + w - 1, y + 1, x + w, y + h - 1, col);
    }

    /** Animated cyan to purple strip. */
    public static void flow(DrawContext c, int x, int y, int w, int h) {
        long t = System.currentTimeMillis();
        for (int i = 0; i < w; i += 2) {
            float k = (float) (0.5 + 0.5 * Math.sin(t * 0.002 + i * 0.02));
            c.fill(x + i, y, Math.min(x + i + 2, x + w), y + h, lerp(0xFF3DE0FF, 0xFFB04CFF, k));
        }
    }

    public static int lerp(int a, int b, float k) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = (int) (ar + (br - ar) * k), g = (int) (ag + (bg - ag) * k), bl = (int) (ab + (bb - ab) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
