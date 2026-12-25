package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

/**
 * 一条加速成绩进度条。
 *
 * 对应原版：com.motoband.ui.view.rideLine.RideAppAccelerateView 里的
 * IndicatorSeekBar（isb_progress_one / two / three）。
 *
 * 原版结构（Kotlin，classes15.dex）：
 *   tv_left_tag_one/two/three  = "0-60km/h" / "0-100km/h" / "0-400m"
 *   isb_progress_one/two/three = IndicatorSeekBar，只读，顶部气泡显示秒数
 *   进度映射（convertSixTime 反编译）： progress = clamp(100 - 秒数*10, 0, 100)
 *   也就是「越快 → 条越长」，0-60 的量程是 10 秒。
 *
 * 这里不引入第三方 seekbar 库，直接自绘：底部圆角轨道 + 进度 + 右侧数值。
 */
public class AccelerateBar extends View {

    private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mValuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();

    private String mLabel = "";
    private float mValue = -1f;      // 秒或米，负数表示无数据
    private float mMaxValue = 10f;   // 量程：成绩等于这个值时进度为 0
    private String mUnit = "s";

    private final float mDensity;

    public AccelerateBar(Context context) {
        this(context, null);
    }

    public AccelerateBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AccelerateBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mDensity = getResources().getDisplayMetrics().density;

        mTrackPaint.setStyle(Paint.Style.FILL);
        mTrackPaint.setColor(0xFF2B2B2B);

        mProgressPaint.setStyle(Paint.Style.FILL);
        mProgressPaint.setColor(0xFFE25555);   // 原版 ride_speed_progress

        mLabelPaint.setColor(0xFF969696);      // 原版 ride_speed_left_tag
        mLabelPaint.setTextSize(12f * getResources().getDisplayMetrics().scaledDensity);

        mValuePaint.setColor(0xFFF2F2F2);
        mValuePaint.setTextSize(13f * getResources().getDisplayMetrics().scaledDensity);
        mValuePaint.setTextAlign(Paint.Align.RIGHT);
    }

    /** 用原版 DIN 字体（asset/fonts/DIN_Medium.otf） */
    public void setValueTypeface(Typeface tf) {
        if (tf != null) {
            mValuePaint.setTypeface(tf);
            invalidate();
        }
    }

    public void setBar(String label, float maxValue, String unit) {
        mLabel = label;
        mMaxValue = maxValue;
        mUnit = unit;
        invalidate();
    }

    /** 传成绩；传负数表示没有成绩 */
    public void setValue(float value) {
        mValue = value;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = (int) (26f * mDensity);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int h = getHeight();
        int w = getWidth();

        // 左侧标签
        float baseline = h / 2f - (mLabelPaint.descent() + mLabelPaint.ascent()) / 2f;
        canvas.drawText(mLabel, 0f, baseline, mLabelPaint);
        float labelWidth = mLabelPaint.measureText(mLabel) + 8f * mDensity;

        // 右侧数值
        String text = mValue < 0f ? "--" : String.format(Locale.US, "%.2f%s", mValue, mUnit);
        float valueBaseline = h / 2f - (mValuePaint.descent() + mValuePaint.ascent()) / 2f;
        canvas.drawText(text, w, valueBaseline, mValuePaint);
        float valueWidth = mValuePaint.measureText(text) + 8f * mDensity;

        // 轨道：标签与数值之间
        float left = labelWidth;
        float right = w - valueWidth;
        float barHeight = 6f * mDensity;
        float top = (h - barHeight) / 2f;
        float radius = barHeight / 2f;

        mRect.set(left, top, right, top + barHeight);
        canvas.drawRoundRect(mRect, radius, radius, mTrackPaint);

        if (mValue >= 0f && mMaxValue > 0f) {
            float ratio = 1f - mValue / mMaxValue;     // 越快 → 条越长
            if (ratio < 0f) {
                ratio = 0f;
            }
            if (ratio > 1f) {
                ratio = 1f;
            }
            if (ratio > 0f) {
                mRect.set(left, top, left + (right - left) * ratio, top + barHeight);
                canvas.drawRoundRect(mRect, radius, radius, mProgressPaint);
            }
        }
        super.onDraw(canvas);
    }
}
