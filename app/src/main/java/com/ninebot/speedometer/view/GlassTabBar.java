package com.ninebot.speedometer.view;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

/**
 * 底栏玻璃容器：在开源库 LiquidGlassView 的基础上，
 * 增加「在底栏上按住左右拖 = 拖动页面」的手势。
 */
public class GlassTabBar extends com.example.liquidglass.LiquidGlassView {

    private SwipePager mPager;
    private final int mSlop;
    private float mDownX, mDownY;
    private float mStartFraction;
    private float mLastFraction;
    private boolean mDragging;

    public GlassTabBar(Context context) {
        this(context, null);
    }

    public GlassTabBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassTabBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public void setPager(SwipePager pager) {
        mPager = pager;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (mPager == null) {
            return super.onInterceptTouchEvent(ev);
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = ev.getX();
                mDownY = ev.getY();
                mDragging = false;
                mStartFraction = mPager.getFraction();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!mDragging) {
                    float dx = ev.getX() - mDownX;
                    float dy = ev.getY() - mDownY;
                    if (Math.abs(dx) > mSlop && Math.abs(dx) > Math.abs(dy)) {
                        mDragging = true;
                        return true;
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mDragging = false;
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (mPager == null) {
            return super.onTouchEvent(ev);
        }
        int action = ev.getActionMasked();
        int w = getWidth();
        if (w <= 0) {
            return true;
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                mDownX = ev.getX();
                mDownY = ev.getY();
                mStartFraction = mPager.getFraction();
                mLastFraction = mStartFraction;
                mDragging = false;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = mDownX - ev.getX();
                float f = mStartFraction + dx / w;
                if (f < 0f) {
                    f = 0f;
                }
                if (f > mPager.getPageCount() - 1) {
                    f = mPager.getPageCount() - 1;
                }
                mLastFraction = f;
                mPager.scrollToFraction(f);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (mDragging) {
                    int target = Math.round(mLastFraction);
                    mPager.setCurrentPage(target, true);
                    mDragging = false;
                }
                return true;
            }
            default:
                return true;
        }
    }
}
