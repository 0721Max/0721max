package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** 液态玻璃圆形/胶囊按钮底（与底部玻璃栏同材质：渐变 + 顶部高光 + 底部内阴影 + 外描边） */
public class GlassCircleView extends View {

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mHi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSh = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBackdropPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path mClip = new Path();
    private final RectF mRect = new RectF();
    private final RectF mArcRect = new RectF();
    private Bitmap mBackdrop;

    public GlassCircleView(Context context) {
        this(context, null);
    }

    public GlassCircleView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassCircleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float d = getResources().getDisplayMetrics().density;
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeWidth(1.2f * d);
        mStroke.setColor(0x44FFFFFF);
        mHi.setStyle(Paint.Style.STROKE);
        mHi.setStrokeWidth(2f * d);
        mHi.setStrokeCap(Paint.Cap.ROUND);
        mHi.setColor(0x66FFFFFF);
        mSh.setStyle(Paint.Style.STROKE);
        mSh.setStrokeWidth(2f * d);
        mSh.setStrokeCap(Paint.Cap.ROUND);
        mSh.setColor(0x33000000);
    }

    public void setBackdrop(Bitmap b) {
        mBackdrop = b;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float r = Math.min(w, h) / 2f;
        mRect.set(0f, 0f, w, h);
        mClip.reset();
        mClip.addRoundRect(mRect, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(mClip);

        if (mBackdrop != null) {
            int cols = 6, rows = 6;
            float[] verts = new float[(cols + 1) * (rows + 1) * 2];
            int k = 0;
            for (int row = 0; row <= rows; row++) {
                for (int col = 0; col <= cols; col++) {
                    float x = w * col / cols;
                    float y = h * row / rows;
                    float nx = (x - w / 2f) / (w / 2f);
                    float ny = (y - h / 2f) / (h / 2f);
                    float d2 = nx * nx + ny * ny;
                    float f = 1.01f + 0.08f * (1f - Math.min(1f, d2));
                    verts[k++] = w / 2f + (x - w / 2f) * f;
                    verts[k++] = h / 2f + (y - h / 2f) * f;
                }
            }
            canvas.drawBitmapMesh(mBackdrop, cols, rows, verts, 0, null, 0, mBackdropPaint);
        }

        // 玻璃内部渐变
        RadialGradient rg = new RadialGradient(w / 2f, h * 0.22f, Math.max(w, h) * 0.95f,
                new int[]{0x3DFFFFFF, 0x14FFFFFF, 0x0AFFFFFF},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        mFill.setShader(rg);
        canvas.drawRect(mRect, mFill);
        mFill.setShader(null);

        // 顶部高光弧 + 底部内阴影
        float ir = r * 0.86f;
        mArcRect.set(w / 2f - ir, h / 2f - ir, w / 2f + ir, h / 2f + ir);
        canvas.drawArc(mArcRect, -155f, 130f, false, mHi);
        canvas.drawArc(mArcRect, 25f, 130f, false, mSh);
        canvas.restore();

        // 外描边
        mRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
        canvas.drawRoundRect(mRect, r - 0.5f, r - 0.5f, mStroke);
    }
}
