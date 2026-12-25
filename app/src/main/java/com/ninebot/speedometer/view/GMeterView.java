package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * 田字形 G 值摩擦圆：2x2 网格 + 中心小点随实时横向/纵向加速度浮动。
 */
public class GMeterView extends View {

    private final Paint mGrid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mCross = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDotRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float mGx;
    private float mGy;
    private static final float MAX_G = 1.5f;

    public GMeterView(Context context) {
        this(context, null);
    }

    public GMeterView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float d = context.getResources().getDisplayMetrics().density;
        mGrid.setStyle(Paint.Style.STROKE);
        mGrid.setStrokeWidth(1.1f * d);
        mGrid.setColor(0x66FFFFFF);
        mCross.setStyle(Paint.Style.STROKE);
        mCross.setStrokeWidth(1.6f * d);
        mCross.setColor(0x99FFCE00);
        mDot.setStyle(Paint.Style.FILL);
        mDot.setColor(0xFFFFCE00);
        mDotRing.setStyle(Paint.Style.STROKE);
        mDotRing.setStrokeWidth(1.4f * d);
        mDotRing.setColor(0xFFFFFFFF);
    }

    public void setG(float gx, float gy) {
        mGx = gx;
        mGy = gy;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        float cx = w / 2f;
        float cy = h / 2f;
        float half = Math.min(w, h) / 2f - 5f * d;
        // 外框
        canvas.drawRect(cx - half, cy - half, cx + half, cy + half, mGrid);
        // 田字格十字
        canvas.drawLine(cx - half, cy, cx + half, cy, mCross);
        canvas.drawLine(cx, cy - half, cx, cy + half, mCross);
        // 中心参考点
        canvas.drawCircle(cx, cy, 1.5f * d, mDotRing);
        // 实时 G 点
        float nx = clamp(mGx / MAX_G, -1f, 1f);
        float ny = clamp(mGy / MAX_G, -1f, 1f);
        float dx = cx + nx * half;
        float dy = cy - ny * half;
        float r = 4.2f * d;
        canvas.drawCircle(dx, dy, r + 1.6f * d, mDotRing);
        canvas.drawCircle(dx, dy, r, mDot);
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }
}
