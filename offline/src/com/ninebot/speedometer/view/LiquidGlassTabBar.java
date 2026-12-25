package com.ninebot.speedometer.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import com.ninebot.speedometer.R;

/**
 * iOS 26 Liquid Glass 风格悬浮底栏（自绘）
 *
 *  - 半透明玻璃胶囊：垂直渐变 + 顶部高光描边
 *  - 两个标签：仪表 / 设置
 *  - 手指按住横向滑动时，选中高亮胶囊跟着走，松手吸附并带回弹
 */
public class LiquidGlassTabBar extends View {

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private static final String[] LABELS = {"仪表", "路线"};
    private static final int[] ICONS = {R.drawable.ic_notification, R.drawable.ic_route};

    private final Paint mGlassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mIndicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mIndicatorStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();

    private final Bitmap[] mIcons = new Bitmap[ICONS.length];
    private final Path mClipPath = new Path();
    private final Paint mBackdropPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    /** 由 Activity 截取并模糊好的背景（底栏下方区域） */
    private Bitmap mBackdrop;

    private int mSelected;
    private float mIndicator;
    private ValueAnimator mAnimator;
    private final float mDensity;
    private OnTabSelectedListener mListener;

    public LiquidGlassTabBar(Context context) {
        this(context, null);
    }

    public LiquidGlassTabBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassTabBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mDensity = getResources().getDisplayMetrics().density;

        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(1.2f * mDensity);
        mStrokePaint.setColor(0x44FFFFFF);

        mHighlightPaint.setStyle(Paint.Style.STROKE);
        mHighlightPaint.setStrokeWidth(1f * mDensity);
        mHighlightPaint.setColor(0x1FFFFFFF);

        mIndicatorPaint.setStyle(Paint.Style.FILL);
        mIndicatorPaint.setColor(0x33FFCE00);

        mIndicatorStroke.setStyle(Paint.Style.STROKE);
        mIndicatorStroke.setStrokeWidth(1f * mDensity);
        mIndicatorStroke.setColor(0x66FFCE00);

        mTextPaint.setTextAlign(Paint.Align.CENTER);
        mTextPaint.setTextSize(11f * getResources().getDisplayMetrics().scaledDensity);

        for (int i = 0; i < ICONS.length; i++) {
            Bitmap b = BitmapFactory.decodeResource(getResources(), ICONS[i]);
            int px = Math.round(24f * mDensity);
            if (b != null) {
                mIcons[i] = Bitmap.createScaledBitmap(b, px, px, true);
            }
        }
    }

    /** 设置背景模糊图（由外部截屏 + 模糊后传入） */
    public void setBackdrop(Bitmap backdrop) {
        mBackdrop = backdrop;
        invalidate();
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        mListener = listener;
    }

    public void setSelected(int index) {
        if (index < 0 || index >= LABELS.length) {
            return;
        }
        mSelected = index;
        mIndicator = index;
        invalidate();
    }

    /** 只更新选中项，不移动指示器（指示器交给页面滑动实时驱动） */
    public void setSelectedOnly(int index) {
        if (index < 0 || index >= LABELS.length) {
            return;
        }
        mSelected = index;
        invalidate();
    }

    /** 由外部（页面滑动）同步高亮胶囊位置，0..1 */
    public void setIndicatorPosition(float position) {
        if (position < 0f) {
            position = 0f;
        }
        if (position > LABELS.length - 1) {
            position = LABELS.length - 1;
        }
        mIndicator = position;
        invalidate();
    }

    public int getSelected() {
        return mSelected;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float radius = h / 2f;

        // 0) 真实的背景模糊 + 透镜折射（drawBitmapMesh 中心放大）
        if (mBackdrop != null) {
            canvas.save();
            mClipPath.reset();
            mClipPath.addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW);
            canvas.clipPath(mClipPath);
            // 背景已经由 LiquidGlassRenderer 做过 SDF 折射 + 色散

            // 轻微暗色底，让白字更清楚
            canvas.drawColor(0x1A000000);
            canvas.restore();
        } else {
            // 还没背景图时的兜底渐变
            mGlassPaint.setShader(new LinearGradient(0f, 0f, 0f, h,
                    new int[]{0x38FFFFFF, 0x14FFFFFF}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, mGlassPaint);
            mGlassPaint.setShader(null);
        }

        // 2) 外描边 + 顶部内高光
        canvas.drawRoundRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, radius, radius, mStrokePaint);
        mRect.set(3f * mDensity, 3f * mDensity, w - 3f * mDensity, h - 3f * mDensity);
        canvas.drawRoundRect(mRect, radius - 3f * mDensity, radius - 3f * mDensity, mHighlightPaint);

        // 3) 选中高亮胶囊（跟手滑动）
        int n = LABELS.length;
        float itemW = w / n;
        float pad = 4f * mDensity;
        float left = pad + mIndicator * itemW;
        float right = left + itemW - pad * 2f;
        mRect.set(left, pad, right, h - pad);
        float ir = (h - pad * 2f) / 2f;
        canvas.drawRoundRect(mRect, ir, ir, mIndicatorPaint);
        canvas.drawRoundRect(mRect, ir, ir, mIndicatorStroke);

        // 4) 图标 + 文字
        for (int i = 0; i < n; i++) {
            float cx = itemW * (i + 0.5f);
            boolean active = (i == mSelected);
            int color = active ? 0xFFFFCE00 : 0xB3FFFFFF;

            Bitmap icon = mIcons[i];
            if (icon != null) {
                mIconPaint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                canvas.drawBitmap(icon, cx - icon.getWidth() / 2f,
                        h * 0.20f, mIconPaint);
            }
            mTextPaint.setColor(color);
            float ty = h * 0.80f;
            canvas.drawText(LABELS[i], cx, ty, mTextPaint);
        }
        super.onDraw(canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float w = getWidth();
        int n = LABELS.length;
        if (w <= 0f) {
            return super.onTouchEvent(event);
        }
        float itemW = w / n;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mIndicator = mSelected;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float t = (event.getX() - itemW / 2f) / itemW;
                if (t < 0f) {
                    t = 0f;
                }
                if (t > n - 1) {
                    t = n - 1;
                }
                mIndicator = t;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                int target = Math.round(mIndicator);
                animateTo(target);
                if (target != mSelected) {
                    mSelected = target;
                    invalidate();
                    if (mListener != null) {
                        mListener.onTabSelected(target);
                    }
                }
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    private void animateTo(int target) {
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        mAnimator = ValueAnimator.ofFloat(mIndicator, target);
        mAnimator.setDuration(260L);
        mAnimator.setInterpolator(new OvershootInterpolator(1.4f));
        mAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                mIndicator = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        mAnimator.start();
    }
}
