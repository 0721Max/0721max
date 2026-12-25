package com.ninebot.speedometer.view;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Scroller;

/** 简易左右滑动分页（两页即可），支持跟手拖动 + 松手吸附。 */
public class SwipePager extends ViewGroup {

    public interface OnPageChangeListener {
        void onPageScrolled(int position, float offset);
        void onPageSelected(int position);
    }

    private final Scroller mScroller;
    private final int mTouchSlop;

    private int mPage;
    private float mDownX, mDownY, mLastX;
    private boolean mDragging;
    private OnPageChangeListener mListener;

    public SwipePager(Context context) {
        this(context, null);
    }

    public SwipePager(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SwipePager(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mScroller = new Scroller(context);
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(
                    MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, b - t);
        }
    }

    public int getCurrentPage() {
        return mPage;
    }

    /** 当前滚动比例：整数页 + 小数偏移 */
    public float getFraction() {
        int w = getWidth();
        return w > 0 ? (float) getScrollX() / w : mPage;
    }

    /** 拖动时直接设置滚动位置（不吸附） */
    public void scrollToFraction(float fraction) {
        int w = getWidth();
        int count = getChildCount();
        if (w <= 0 || count == 0) {
            return;
        }
        if (fraction < 0f) {
            fraction = 0f;
        }
        if (fraction > count - 1) {
            fraction = count - 1;
        }
        scrollTo(Math.round(fraction * w), 0);
        dispatchScrolled();
    }

    public int getPageCount() {
        return getChildCount();
    }

    public void setOnPageChangeListener(OnPageChangeListener listener) {
        mListener = listener;
    }

    public void setCurrentPage(int page, boolean smooth) {
        int count = getChildCount();
        if (count == 0) {
            return;
        }
        if (page < 0) {
            page = 0;
        }
        if (page > count - 1) {
            page = count - 1;
        }
        mPage = page;
        int w = getWidth();
        if (w <= 0) {
            return;
        }
        int target = page * w;
        if (smooth) {
            mScroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, 280);
            invalidate();
        } else {
            scrollTo(target, 0);
        }
        if (mListener != null) {
            mListener.onPageSelected(page);
        }
        dispatchScrolled();
    }

    private void dispatchScrolled() {
        int w = getWidth();
        if (w <= 0) {
            return;
        }
        float pos = (float) getScrollX() / w;
        int page = (int) Math.floor(pos);
        if (page < 0) {
            page = 0;
            pos = 0;
        }
        if (page > getChildCount() - 1) {
            page = getChildCount() - 1;
            pos = page;
        }
        if (mListener != null) {
            mListener.onPageScrolled(page, pos - page);
        }
    }

    @Override
    public void computeScroll() {
        if (mScroller.computeScrollOffset()) {
            scrollTo(mScroller.getCurrX(), 0);
            dispatchScrolled();
            postInvalidateOnAnimation();
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = ev.getX();
                mDownY = ev.getY();
                mLastX = mDownX;
                mDragging = false;
                if (!mScroller.isFinished()) {
                    mScroller.abortAnimation();
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - mDownX;
                float dy = ev.getY() - mDownY;
                if (Math.abs(dx) > mTouchSlop && Math.abs(dx) > Math.abs(dy)) {
                    mDragging = true;
                    mLastX = ev.getX();
                    return true;
                }
                break;
            }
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
        int w = getWidth();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mLastX = ev.getX();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!mDragging) {
                    if (Math.abs(ev.getX() - mDownX) > mTouchSlop) {
                        mDragging = true;
                    } else {
                        return true;
                    }
                }
                int delta = (int) (mLastX - ev.getX());
                mLastX = ev.getX();
                int max = (getChildCount() - 1) * w;
                int nx = getScrollX() + delta;
                if (nx < 0) {
                    nx = 0;
                }
                if (nx > max) {
                    nx = max;
                }
                scrollTo(nx, 0);
                dispatchScrolled();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (w <= 0 || getChildCount() == 0) {
                    return true;
                }
                int target = Math.round((float) getScrollX() / w);
                if (target < 0) {
                    target = 0;
                }
                if (target > getChildCount() - 1) {
                    target = getChildCount() - 1;
                }
                if (target != mPage) {
                    mPage = target;
                    if (mListener != null) {
                        mListener.onPageSelected(target);
                    }
                }
                int dst = target * w;
                mScroller.startScroll(getScrollX(), 0, dst - getScrollX(), 0, 260);
                invalidate();
                mDragging = false;
                return true;
            }
            default:
                break;
        }
        return true;
    }
}
