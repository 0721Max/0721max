package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 速度表圆环控件。
 *
 * 原始实现：com.motoband.ui.view.SpeedometerView（classes15.dex）
 * 原字节码：init() / onDraw(Canvas) / onMeasure(int,int) / setDelta(float)
 *
 * 还原要点（与原版一致）：
 *   mRingWidth  = 12dp  → 背景整圈线宽
 *   mRingWidth2 = 14dp  → 进度弧线宽，同时决定内缩
 *   onMeasure   = min(宽, 高)，强制正方形
 *   onDraw      = 先画 -90° 起、360° 的整圈，再画 -90° 起、delta 度的进度弧
 *   setDelta    = 速度 clamp 到 0..240，再按 360/240 换算成角度
 */
public class SpeedometerView extends View {

    /** 表盘满量程（原版按 240 换算角度） */
    public static final float MAX_SPEED = 240f;

    private float mRingWidth;
    private float mRingWidth2;

    private Paint mRemainderPaint;   // 背景整圈
    private Paint mPaint;            // 进度弧

    private float delta;             // 当前弧长（角度）

    /** 默认整圈；横屏可改成 135° 起、270° 开口弧 */
    private float mStartAngle = -90f;
    private float mSweepAngle = 360f;

    private final RectF mRect = new RectF();

    /* 原版这两个颜色来自皮肤资源（MBResHelper.getColor → SkinCompatResources），
       换肤后才是黄色，这里按截图取色固定，可用 setRingColor 覆盖 */
    private int mTrackColor = 0xFF2B2B2B;
    private int mProgressColor = 0xFFFFCE00;

    public SpeedometerView(Context context) {
        super(context);
        init();
    }

    public SpeedometerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SpeedometerView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        float density = getContext().getResources().getDisplayMetrics().density;
        mRingWidth = 12f * density;
        mRingWidth2 = 14f * density;

        mRemainderPaint = new Paint();
        mRemainderPaint.setAntiAlias(true);
        mRemainderPaint.setStyle(Paint.Style.STROKE);
        mRemainderPaint.setStrokeWidth(mRingWidth);
        mRemainderPaint.setColor(mTrackColor);
        mRemainderPaint.setStrokeJoin(Paint.Join.ROUND);
        mRemainderPaint.setStrokeCap(Paint.Cap.ROUND);

        mPaint = new Paint();
        mPaint.setAntiAlias(true);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(mRingWidth2);
        mPaint.setColor(mProgressColor);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = Math.min(MeasureSpec.getSize(widthMeasureSpec),
                MeasureSpec.getSize(heightMeasureSpec));
        setMeasuredDimension(size, size);
    }

    public void setNight(boolean dark) {
        mTrackColor = dark ? 0xFF2B2B2B : 0xFFE3E3E6;
        if (mRemainderPaint != null) {
            mRemainderPaint.setColor(mTrackColor);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float half = mRingWidth2 / 2f;
        mRect.set(half,
                half,
                getWidth() - (mRingWidth2 + 1f) / 2f,
                getHeight() - (mRingWidth2 + 1f) / 2f);

        // 背景弧（竖屏整圈 / 横屏 270° 开口）
        canvas.drawArc(mRect, mStartAngle, mSweepAngle, false, mRemainderPaint);
        // 进度弧：同样的起点，长度 = delta
        canvas.drawArc(mRect, mStartAngle, delta, false, mPaint);

        super.onDraw(canvas);
    }

    /** 设置速度（km/h），内部换算成弧长角度 */
    public void setDelta(float speed) {
        if (speed < 0f) {
            speed = 0f;
        }
        if (speed > MAX_SPEED) {
            speed = MAX_SPEED;
        }
        delta = speed * mSweepAngle / MAX_SPEED;
        invalidate();
    }

    /** 设置弧的起点与张角（横屏用 135f / 270f） */
    public void setArc(float startAngle, float sweepAngle) {
        mStartAngle = startAngle;
        mSweepAngle = sweepAngle;
        invalidate();
    }

    /** 自定义配色（对应原版的皮肤换色） */
    public void setRingColor(int trackColor, int progressColor) {
        this.mTrackColor = trackColor;
        this.mProgressColor = progressColor;
        mRemainderPaint.setColor(trackColor);
        mPaint.setColor(progressColor);
        invalidate();
    }
}
