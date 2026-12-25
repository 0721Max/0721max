package com.ninebot.speedometer;

import android.graphics.Bitmap;

/**
 * 液态玻璃后处理（纯 Java，参考 QWEA0/Liquid-Glass-Android 的算法思路）：
 *   1) 圆角矩形 SDF
 *   2) 边缘带内按法线做折射采样（inward compression ring）
 *   3) R/G/B 三个通道采样偏移不同 → 色散（chromatic dispersion）
 *   4) 顶部/边缘法线方向叠加高光
 *
 * 输入为已经模糊好的背景图，输出为带圆角透明和折射效果的玻璃图。
 */
public class LiquidGlassRenderer {

    public static Bitmap render(Bitmap src, int w, int h, float radius,
                                float bevel, float refrHeight, float dispersion) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int[] in = new int[w * h];
        src.getPixels(in, 0, w, 0, 0, w, h);
        int[] o = new int[w * h];

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float fx = x + 0.5f, fy = y + 0.5f;
                float d = sdf(fx, fy, w, h, radius);
                if (d < 0f) {
                    o[y * w + x] = 0;
                    continue;
                }
                float nx = 0f, ny = 0f;
                float disp = 0f;
                float hi = 0f;
                if (d < bevel) {
                    float e = 0.75f;
                    float dx = sdf(fx + e, fy, w, h, radius) - sdf(fx - e, fy, w, h, radius);
                    float dy = sdf(fx, fy + e, w, h, radius) - sdf(fx, fy - e, w, h, radius);
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    if (len > 1e-4f) {
                        nx = dx / len;
                        ny = dy / len;
                    }
                    float u = d / bevel;                 // 0=边缘 1=内缘
                    float p = 1f - u;
                    disp = refrHeight * p * p;           // 向内衰减
                    // 高光：朝向“上”的法线（ny<0）最亮
                    float top = Math.max(0f, -ny);
                    hi = top * p * p * 0.55f;
                }

                int cR, cG, cB;
                if (disp > 0.01f) {
                    cR = sample(in, w, h, fx - nx * disp * (1f + dispersion), fy - ny * disp * (1f + dispersion));
                    cG = sample(in, w, h, fx - nx * disp, fy - ny * disp);
                    cB = sample(in, w, h, fx - nx * disp * (1f - dispersion), fy - ny * disp * (1f - dispersion));
                } else {
                    int c = in[y * w + x];
                    cR = cG = cB = c;
                }
                int r = (cR >> 16) & 0xff;
                int g = (cG >> 8) & 0xff;
                int b = cB & 0xff;

                if (hi > 0f) {
                    r = r + Math.round((255 - r) * hi);
                    g = g + Math.round((255 - g) * hi);
                    b = b + Math.round((255 - b) * hi);
                }
                if (r > 255) r = 255;
                if (g > 255) g = 255;
                if (b > 255) b = 255;
                o[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
        out.setPixels(o, 0, w, 0, 0, w, h);
        return out;
    }

    private static int sample(int[] in, int w, int h, float x, float y) {
        int ix = (int) x;
        int iy = (int) y;
        if (ix < 0) ix = 0;
        if (iy < 0) iy = 0;
        if (ix >= w) ix = w - 1;
        if (iy >= h) iy = h - 1;
        return in[iy * w + ix];
    }

    /** 圆角矩形 SDF，内部为正 */
    private static float sdf(float x, float y, int w, int h, float r) {
        float hw = w / 2f, hh = h / 2f;
        if (r > hw) r = hw;
        if (r > hh) r = hh;
        float px = Math.abs(x - hw) - (hw - r);
        float py = Math.abs(y - hh) - (hh - r);
        float ox = Math.max(px, 0f);
        float oy = Math.max(py, 0f);
        float outside = (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(px, py), 0f) - r;
        return -outside;
    }
}
