package com.ninebot.speedometer.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.List;

/** 简易轨迹绘制：把经纬度点归一化铺满视图，画折线 + 起终点。 */
public class RouteView extends View {

    private final Paint mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();

    private List<double[]> mPoints;

    public RouteView(Context context) {
        this(context, null);
    }

    public RouteView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public RouteView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mGridPaint.setColor(0xFF1E1E20);
        mGridPaint.setStrokeWidth(1f);
        mLinePaint.setColor(0xFFFFCE00);
        mLinePaint.setStrokeWidth(4f * getResources().getDisplayMetrics().density);
        mLinePaint.setStyle(Paint.Style.STROKE);
        mLinePaint.setStrokeJoin(Paint.Join.ROUND);
        mLinePaint.setStrokeCap(Paint.Cap.ROUND);
        mPointPaint.setStyle(Paint.Style.FILL);
        mTextPaint.setColor(0xFF8E8E93);
        mTextPaint.setTextAlign(Paint.Align.CENTER);
        mTextPaint.setTextSize(14f * getResources().getDisplayMetrics().scaledDensity);
    }

    public void setPoints(List<double[]> points) {
        mPoints = points;
        invalidate();
    }

    public void setNight(boolean dark) {
        mGridPaint.setColor(dark ? 0xFF1E1E20 : 0xFFE8E8EC);
        mTextPaint.setColor(dark ? 0xFF8E8E93 : 0xFF6B6B70);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        // 背景网格
        float step = w / 8f;
        for (int i = 1; i < 8; i++) {
            canvas.drawLine(step * i, 0, step * i, h, mGridPaint);
        }
        step = h / 8f;
        for (int i = 1; i < 8; i++) {
            canvas.drawLine(0, step * i, w, step * i, mGridPaint);
        }

        if (mPoints == null || mPoints.size() < 2) {
            return;
        }

        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLng = Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (double[] p : mPoints) {
            minLat = Math.min(minLat, p[0]);
            maxLat = Math.max(maxLat, p[0]);
            minLng = Math.min(minLng, p[1]);
            maxLng = Math.max(maxLng, p[1]);
        }
        double dLat = Math.max(1e-6, maxLat - minLat);
        double dLng = Math.max(1e-6, maxLng - minLng);
        float pad = 28f * getResources().getDisplayMetrics().density;
        float sx = w - pad * 2f;
        float sy = h - pad * 2f;
        float scale = Math.min((float) (sx / dLng), (float) (sy / dLat));
        float offX = (w - (float) (dLng * scale)) / 2f;
        float offY = (h - (float) (dLat * scale)) / 2f;

        mPath.reset();
        float lastX = 0, lastY = 0;
        for (int i = 0; i < mPoints.size(); i++) {
            double[] p = mPoints.get(i);
            float x = offX + (float) ((p[1] - minLng) * scale);
            float y = offY + (float) ((maxLat - p[0]) * scale);
            if (i == 0) {
                mPath.moveTo(x, y);
            } else {
                mPath.lineTo(x, y);
            }
            lastX = x;
            lastY = y;
        }
        canvas.drawPath(mPath, mLinePaint);

        // 起点 / 终点
        mPointPaint.setColor(0xFF34C759);
        double[] first = mPoints.get(0);
        canvas.drawCircle(offX + (float) ((first[1] - minLng) * scale),
                offY + (float) ((maxLat - first[0]) * scale), 7f, mPointPaint);
        mPointPaint.setColor(0xFFFF453A);
        canvas.drawCircle(lastX, lastY, 7f, mPointPaint);
    }
}
