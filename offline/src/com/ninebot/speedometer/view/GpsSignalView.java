package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * GPS 信号条（4 格）。
 *
 * 原来这里用的是原 App 的 gps_signal_01 图标，三格竖条看起来像电池电量，
 * 改成自绘的阶梯信号条：格子越多 = 定位越好，颜色随等级变化。
 *
 * 等级判定（MainActivity 里按 Location.getAccuracy() 换算）：
 *   ≤10m → 4 格    ≤20m → 3 格    ≤40m → 2 格    >40m → 1 格    无定位 → 0 格
 */
public class GpsSignalView extends View {

    private static final int BARS = 4;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private int mLevel;

    private int mActiveColor = 0xFFFFCE00;
    private int mIdleColor = 0xFF4A4A4A;

    public GpsSignalView(Context context) {
        this(context, null);
    }

    public GpsSignalView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GpsSignalView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mPaint.setStyle(Paint.Style.FILL);
    }

    /** 0~4 */
    public void setLevel(int level) {
        if (level < 0) {
            level = 0;
        }
        if (level > BARS) {
            level = BARS;
        }
        if (mLevel != level) {
            mLevel = level;
            invalidate();
        }
    }

    public int getLevel() {
        return mLevel;
    }

    public void setColors(int active, int idle) {
        mActiveColor = active;
        mIdleColor = idle;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float gap = w * 0.10f;
        float barW = (w - gap * (BARS - 1)) / BARS;
        float radius = barW * 0.30f;

        for (int i = 0; i < BARS; i++) {
            float ratio = 0.30f + 0.70f * i / (float) (BARS - 1);
            float barH = h * ratio;
            float left = i * (barW + gap);
            float top = h - barH;
            mRect.set(left, top, left + barW, h);
            mPaint.setColor(i < mLevel ? mActiveColor : mIdleColor);
            canvas.drawRoundRect(mRect, radius, radius, mPaint);
        }
        super.onDraw(canvas);
    }
}
