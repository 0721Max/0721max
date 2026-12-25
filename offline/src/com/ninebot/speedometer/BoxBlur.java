package com.ninebot.speedometer;

import android.graphics.Bitmap;

/** 纯 Java 盒式模糊（3 遍近似高斯），用于背景玻璃效果。 */
public class BoxBlur {

    public static void blur(Bitmap bmp, int radius) {
        if (radius < 1) {
            return;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] pix = new int[w * h];
        bmp.getPixels(pix, 0, w, 0, 0, w, h);
        int[] rr = new int[pix.length];
        int[] gg = new int[pix.length];
        int[] bb = new int[pix.length];
        for (int i = 0; i < pix.length; i++) {
            rr[i] = (pix[i] >> 16) & 0xff;
            gg[i] = (pix[i] >> 8) & 0xff;
            bb[i] = pix[i] & 0xff;
        }
        for (int pass = 0; pass < 3; pass++) {
            blurChannel(rr, w, h, radius);
            blurChannel(gg, w, h, radius);
            blurChannel(bb, w, h, radius);
        }
        for (int i = 0; i < pix.length; i++) {
            pix[i] = 0xFF000000 | (rr[i] << 16) | (gg[i] << 8) | bb[i];
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h);
    }

    private static void blurChannel(int[] ch, int w, int h, int r) {
        int[] tmp = new int[ch.length];
        boxBlurH(ch, tmp, w, h, r);
        boxBlurV(tmp, ch, w, h, r);
    }

    private static void boxBlurH(int[] src, int[] dst, int w, int h, int r) {
        float iarr = 1f / (r + r + 1);
        for (int i = 0; i < h; i++) {
            int ti = i * w;
            int li = ti;
            int ri = ti + r;
            int fv = src[ti];
            int lv = src[ti + w - 1];
            int val = (r + 1) * fv;
            for (int j = 0; j < r; j++) {
                val += src[ti + j];
            }
            for (int j = 0; j <= r; j++) {
                val += src[ri++] - fv;
                dst[ti++] = (int) (val * iarr);
            }
            for (int j = r + 1; j < w - r; j++) {
                val += src[ri++] - src[li++];
                dst[ti++] = (int) (val * iarr);
            }
            for (int j = Math.max(0, w - r); j < w; j++) {
                val += lv - src[li++];
                dst[ti++] = (int) (val * iarr);
            }
        }
    }

    private static void boxBlurV(int[] src, int[] dst, int w, int h, int r) {
        float iarr = 1f / (r + r + 1);
        for (int i = 0; i < w; i++) {
            int ti = i;
            int li = ti;
            int ri = ti + r * w;
            int fv = src[ti];
            int lv = src[ti + w * (h - 1)];
            int val = (r + 1) * fv;
            for (int j = 0; j < r; j++) {
                val += src[ti + j * w];
            }
            for (int j = 0; j <= r; j++) {
                val += src[ri] - fv;
                dst[ti] = (int) (val * iarr);
                ri += w;
                ti += w;
            }
            for (int j = r + 1; j < h - r; j++) {
                val += src[ri] - src[li];
                dst[ti] = (int) (val * iarr);
                li += w;
                ri += w;
                ti += w;
            }
            for (int j = Math.max(0, h - r); j < h; j++) {
                val += lv - src[li];
                dst[ti] = (int) (val * iarr);
                li += w;
                ti += w;
            }
        }
    }
}
