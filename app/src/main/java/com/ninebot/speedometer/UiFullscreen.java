package com.ninebot.speedometer;

import android.app.Activity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

/** 全面屏 / 刘海屏适配：隐藏系统栏、读取安全区（系统栏 + DisplayCutout 取大值） */
public final class UiFullscreen {

    private UiFullscreen() {
    }

    public static void enter(Activity a) {
        Window w = a.getWindow();
        try {
            WindowManager.LayoutParams lp = w.getAttributes();
            java.lang.reflect.Field f = lp.getClass().getField("layoutInDisplayCutoutMode");
            f.setInt(lp, 1);                 // SHORT_EDGES：内容延伸到挖孔区域
            w.setAttributes(lp);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> cls = Class.forName("android.view.WindowInsetsController");
            Window.class.getMethod("setDecorFitsSystemWindows", boolean.class).invoke(w, false);
            Object c = Window.class.getMethod("getInsetsController").invoke(w);
            if (c != null) {
                cls.getMethod("hide", int.class).invoke(c, 0x1 | 0x2);
                cls.getMethod("setSystemBarsBehavior", int.class).invoke(c, 2);
            }
        } catch (Throwable ignored) {
        }
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    public static int top(WindowInsets insets) {
        return Math.max(insets.getSystemWindowInsetTop(),
                cutout(insets, "getSafeInsetTop"));
    }

    public static int bottom(WindowInsets insets) {
        return Math.max(insets.getSystemWindowInsetBottom(),
                cutout(insets, "getSafeInsetBottom"));
    }

    public static int left(WindowInsets insets) {
        return Math.max(insets.getSystemWindowInsetLeft(),
                cutout(insets, "getSafeInsetLeft"));
    }

    public static int right(WindowInsets insets) {
        return Math.max(insets.getSystemWindowInsetRight(),
                cutout(insets, "getSafeInsetRight"));
    }

    private static int cutout(WindowInsets insets, String method) {
        try {
            Object dc = insets.getClass().getMethod("getDisplayCutout").invoke(insets);
            if (dc != null) {
                return (Integer) dc.getClass().getMethod(method).invoke(dc);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }
}
