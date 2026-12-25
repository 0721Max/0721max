package com.ninebot.speedometer.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.ninebot.speedometer.R;

/**
 * ColorOS 17 风格开关（自绘，不用系统 Switch）
 *
 *   关：深灰胶囊轨道 + 白色圆滑块（左）
 *   开：绿色胶囊轨道 + 白色圆滑块（右）
 *   切换带 180ms 位移动画
 */
public class C17Switch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(C17Switch view, boolean isChecked);
    }

    private static final long ANIM_MS = 180L;

    private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean mChecked;
    private float mAnim;
    private ValueAnimator mAnimator;

    private int mColorOn = 0xFF34C759;
    private int mColorOff = 0xFF3A3A3C;
    private int mColorThumb = 0xFFFFFFFF;

    private OnCheckedChangeListener mListener;

    public C17Switch(Context context) {
        this(context, null);
    }

    public C17Switch(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public C17Switch(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mThumbPaint.setColor(mColorThumb);
        // 滑块加一点柔和阴影
        float density = context.getResources().getDisplayMetrics().density;
        mThumbPaint.setShadowLayer(1.5f * density, 0f, 1f * density, 0x33000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
        setFocusable(true);

        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.C17Switch);
            mColorOn = a.getColor(R.styleable.C17Switch_trackOn, mColorOn);
            mColorOff = a.getColor(R.styleable.C17Switch_trackOff, mColorOff);
            a.recycle();
        }

        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle();
            }
        });
    }

    public boolean isChecked() {
        return mChecked;
    }

    public void setChecked(boolean checked) {
        if (mChecked == checked) {
            return;
        }
        mChecked = checked;
        animateTo(checked ? 1f : 0f);
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        mListener = listener;
    }

    public void setTrackColors(int onColor, int offColor) {
        mColorOn = onColor;
        mColorOff = offColor;
        invalidate();
    }

    public void toggle() {
        mChecked = !mChecked;
        animateTo(mChecked ? 1f : 0f);
        if (mListener != null) {
            mListener.onCheckedChanged(this, mChecked);
        }
    }

    private void animateTo(float target) {
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        if (getWidth() == 0) {
            mAnim = target;
            invalidate();
            return;
        }
        mAnimator = ValueAnimator.ofFloat(mAnim, target);
        mAnimator.setDuration(ANIM_MS);
        mAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                mAnim = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        mAnimator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        // 轨道：按 anim 在深灰与绿色之间插值
        mTrackPaint.setColor(blend(mColorOff, mColorOn, mAnim));
        float radius = h / 2f;
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, mTrackPaint);

        // 滑块
        float inset = h * 0.10f;
        float thumbR = h / 2f - inset;
        float left = h / 2f;
        float right = w - h / 2f;
        float cx = left + (right - left) * mAnim;
        canvas.drawCircle(cx, h / 2f, thumbR, mThumbPaint);
        super.onDraw(canvas);
    }

    private static int blend(int from, int to, float t) {
        if (t < 0f) {
            t = 0f;
        }
        if (t > 1f) {
            t = 1f;
        }
        int a = (int) (((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
        int r = (int) (((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t));
        int g = (int) (((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t));
        int b = (int) ((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
