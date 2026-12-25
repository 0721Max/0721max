package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 记录开关按钮：
 *   未记录 → 画一个三角形（播放/开始）
 *   记录中 → 画一个方块（停止记录）
 *
 * 原版这个位置是一个固定的小方块（tools_suspend_small_shape），
 * 这里改成随状态变化，一眼能看出当前是否在记录。
 */
public class PlayPauseView extends View {

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private boolean mPlaying;

    public PlayPauseView(Context context) {
        this(context, null);
    }

    public PlayPauseView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PlayPauseView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0xFFC3C3C3);
    }

    public void setPlaying(boolean playing) {
        if (mPlaying != playing) {
            mPlaying = playing;
            invalidate();
        }
    }

    public void setColor(int color) {
        mPaint.setColor(color);
        invalidate();
    }

    public boolean isPlaying() {
        return mPlaying;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float s = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;

        if (mPlaying) {
            // 记录中：停止方块
            float side = s * 0.66f;
            mRect.set(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f);
            canvas.drawRoundRect(mRect, side * 0.18f, side * 0.18f, mPaint);
        } else {
            // 开始：三角形
            float hh = s * 0.80f;
            float hw = hh * 0.86f;
            float left = cx - hw / 2.2f;
            mPath.reset();
            mPath.moveTo(left, cy - hh / 2f);
            mPath.lineTo(left, cy + hh / 2f);
            mPath.lineTo(left + hw, cy);
            mPath.close();
            canvas.drawPath(mPath, mPaint);
        }
        super.onDraw(canvas);
    }
}
