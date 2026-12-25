package com.ninebot.speedometer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 天气图标（自绘，不依赖图片资源和字体）。
 * 由 Open-Meteo 返回的 WMO weather_code 归类而来。
 */
public class WeatherIconView extends View {

    public static final int SUNNY = 0;      // 晴
    public static final int CLOUDY = 1;     // 少云 / 多云
    public static final int OVERCAST = 2;   // 阴
    public static final int FOG = 3;        // 雾
    public static final int RAIN = 4;       // 雨
    public static final int SNOW = 5;       // 雪
    public static final int THUNDER = 6;    // 雷阵雨

    private static final int C_SUN = 0xFFFFCE00;
    private static final int C_CLOUD = 0xFFC8C8C8;
    private static final int C_RAIN = 0xFF4FC3F7;
    private static final int C_SNOW = 0xFFFFFFFF;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private int mType = SUNNY;

    public WeatherIconView(Context context) {
        this(context, null);
    }

    public WeatherIconView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public WeatherIconView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mPaint.setStyle(Paint.Style.FILL);
    }

    public void setWeatherType(int type) {
        if (mType != type) {
            mType = type;
            invalidate();
        }
    }

    public static int fromWmoCode(int code) {
        if (code == 0) {
            return SUNNY;
        }
        if (code == 1 || code == 2) {
            return CLOUDY;
        }
        if (code == 3) {
            return OVERCAST;
        }
        if (code == 45 || code == 48) {
            return FOG;
        }
        if (code >= 51 && code <= 57) {
            return RAIN;      // 毛毛雨
        }
        if (code >= 61 && code <= 67) {
            return RAIN;
        }
        if (code >= 71 && code <= 77) {
            return SNOW;
        }
        if (code >= 80 && code <= 82) {
            return RAIN;      // 阵雨
        }
        if (code == 85 || code == 86) {
            return SNOW;
        }
        if (code >= 95) {
            return THUNDER;
        }
        return CLOUDY;
    }

    public static String describe(int type) {
        switch (type) {
            case SUNNY:
                return "晴";
            case CLOUDY:
                return "多云";
            case OVERCAST:
                return "阴";
            case FOG:
                return "雾";
            case RAIN:
                return "雨";
            case SNOW:
                return "雪";
            case THUNDER:
                return "雷阵雨";
            default:
                return "";
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float s = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;

        switch (mType) {
            case SUNNY:
                drawSun(canvas, cx, cy, s * 0.26f);
                break;
            case CLOUDY:
                drawSun(canvas, cx - s * 0.16f, cy - s * 0.16f, s * 0.16f);
                drawCloud(canvas, cx + s * 0.05f, cy + s * 0.10f, s * 0.62f);
                break;
            case OVERCAST:
                drawCloud(canvas, cx - s * 0.08f, cy - s * 0.06f, s * 0.60f);
                drawCloud(canvas, cx + s * 0.06f, cy + s * 0.12f, s * 0.64f);
                break;
            case FOG:
                drawCloud(canvas, cx, cy - s * 0.06f, s * 0.66f);
                mPaint.setColor(C_CLOUD);
                mRect.set(cx - s * 0.34f, cy + s * 0.24f, cx + s * 0.20f, cy + s * 0.30f);
                canvas.drawRoundRect(mRect, s * 0.03f, s * 0.03f, mPaint);
                mRect.set(cx - s * 0.26f, cy + s * 0.36f, cx + s * 0.28f, cy + s * 0.42f);
                canvas.drawRoundRect(mRect, s * 0.03f, s * 0.03f, mPaint);
                break;
            case RAIN:
                drawCloud(canvas, cx, cy - s * 0.10f, s * 0.66f);
                mPaint.setColor(C_RAIN);
                mPaint.setStrokeWidth(s * 0.07f);
                mPaint.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 3; i++) {
                    float x = cx - s * 0.18f + i * s * 0.18f;
                    canvas.drawLine(x, cy + s * 0.18f, x - s * 0.06f, cy + s * 0.36f, mPaint);
                }
                mPaint.setStrokeWidth(0f);
                break;
            case SNOW:
                drawCloud(canvas, cx, cy - s * 0.10f, s * 0.66f);
                mPaint.setColor(C_SNOW);
                for (int i = 0; i < 3; i++) {
                    float x = cx - s * 0.18f + i * s * 0.18f;
                    canvas.drawCircle(x, cy + s * 0.28f, s * 0.055f, mPaint);
                }
                break;
            case THUNDER:
                drawCloud(canvas, cx, cy - s * 0.12f, s * 0.66f);
                mPaint.setColor(C_SUN);
                mPath.reset();
                mPath.moveTo(cx + s * 0.02f, cy + s * 0.10f);
                mPath.lineTo(cx - s * 0.12f, cy + s * 0.32f);
                mPath.lineTo(cx - s * 0.01f, cy + s * 0.32f);
                mPath.lineTo(cx - s * 0.08f, cy + s * 0.50f);
                mPath.lineTo(cx + s * 0.14f, cy + s * 0.24f);
                mPath.lineTo(cx + s * 0.02f, cy + s * 0.24f);
                mPath.close();
                canvas.drawPath(mPath, mPaint);
                break;
            default:
                break;
        }
        super.onDraw(canvas);
    }

    private void drawSun(Canvas canvas, float cx, float cy, float r) {
        mPaint.setColor(C_SUN);
        canvas.drawCircle(cx, cy, r, mPaint);
        mPaint.setStrokeWidth(r * 0.28f);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            float x1 = (float) (cx + Math.cos(a) * r * 1.35f);
            float y1 = (float) (cy + Math.sin(a) * r * 1.35f);
            float x2 = (float) (cx + Math.cos(a) * r * 1.75f);
            float y2 = (float) (cy + Math.sin(a) * r * 1.75f);
            canvas.drawLine(x1, y1, x2, y2, mPaint);
        }
        mPaint.setStrokeWidth(0f);
    }

    /** 云朵：三个圆 + 一条底边 */
    private void drawCloud(Canvas canvas, float cx, float cy, float size) {
        mPaint.setColor(C_CLOUD);
        float r = size * 0.20f;
        canvas.drawCircle(cx - size * 0.20f, cy, r, mPaint);
        canvas.drawCircle(cx + size * 0.02f, cy - size * 0.12f, r * 1.25f, mPaint);
        canvas.drawCircle(cx + size * 0.24f, cy, r * 0.95f, mPaint);
        mRect.set(cx - size * 0.32f, cy, cx + size * 0.32f, cy + size * 0.22f);
        canvas.drawRoundRect(mRect, size * 0.11f, size * 0.11f, mPaint);
    }
}
