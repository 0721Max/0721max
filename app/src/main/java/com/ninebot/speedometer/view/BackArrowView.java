package com.ninebot.speedometer.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import com.ninebot.speedometer.R;

/**
 * 设置页返回箭头（自绘 chevron，线条圆头，比例固定不随字号变化）。
 * 替代原来的「‹」字符，避免系统字体导致的粗细/大小不一致。
 */
public class BackArrowView extends View {

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private int mColor = 0xFFFFFFFF;

    public BackArrowView(Context context) {
        this(context, null);
    }

    public BackArrowView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public BackArrowView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
        mPaint.setStrokeWidth(2.2f * density);
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.BackArrowView);
            mColor = a.getColor(R.styleable.BackArrowView_arrowColor, mColor);
            a.recycle();
        }
        mPaint.setColor(mColor);
    }

    public void setArrowColor(int color) {
        mColor = color;
        mPaint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float cx = w / 2f;
        float cy = h / 2f;
        float hh = Math.min(w, h) * 0.23f;
        float hw = hh * 0.62f;

        mPath.reset();
        mPath.moveTo(cx + hw, cy - hh);
        mPath.lineTo(cx - hw, cy);
        mPath.lineTo(cx + hw, cy + hh);
        canvas.drawPath(mPath, mPaint);
        super.onDraw(canvas);
    }
}
