package com.ninebot.speedometer;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ninebot.speedometer.view.RouteView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 路线页（横屏独立页 / 竖屏备用入口）：
 *   竖屏：列表 → 点击看详情，返回箭头从详情回列表，再返回退出
 *   横屏：左侧列表 + 右侧详情同屏显示（layout-land 适配）
 */
public class RouteActivity extends Activity {

    private RouteView mRouteView;
    private TextView mEmpty;
    private TextView mDetailInfo;
    private TextView mTitle;
    private View mListScroll;
    private View mDetail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.Theme_Settings_Dark);
        super.onCreate(savedInstanceState);
        RouteStore.init(this);
        UiFullscreen.enter(this);
        setContentView(R.layout.activity_route);
        applyInsets();

        mRouteView = (RouteView) findViewById(R.id.route_view);
        mEmpty = (TextView) findViewById(R.id.tv_route_info);
        mDetailInfo = (TextView) findViewById(R.id.tv_route_detail_info);
        mTitle = (TextView) findViewById(R.id.route_title);
        mListScroll = findViewById(R.id.route_list_scroll);
        mDetail = findViewById(R.id.route_detail);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                handleBack();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshList();
    }

    private void applyInsets() {
        final View root = findViewById(R.id.route_root);
        if (root == null) {
            return;
        }
        final float d = getResources().getDisplayMetrics().density;
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets insets) {
                int base = Math.round(6f * d);
                v.setPadding(UiFullscreen.left(insets) + base,
                        UiFullscreen.top(insets) + base,
                        UiFullscreen.right(insets),
                        UiFullscreen.bottom(insets) + base);
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    private void refreshList() {
        LinearLayout list = (LinearLayout) findViewById(R.id.route_list);
        if (list == null) {
            return;
        }
        list.removeAllViews();
        List<RouteStore.Route> routes = RouteStore.getRoutes();
        boolean empty = routes.isEmpty();
        if (mEmpty != null) {
            mEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
        float d = getResources().getDisplayMetrics().density;
        SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm", Locale.US);
        for (int i = 0; i < routes.size(); i++) {
            final int index = i;
            final RouteStore.Route r = routes.get(i);
            View item = getLayoutInflater().inflate(R.layout.item_route, list, false);
            ((TextView) item.findViewById(R.id.tv_item_time)).setText(sdf.format(new Date(r.startTime)));
            ((TextView) item.findViewById(R.id.tv_item_points)).setText(r.points.size() + " 个点");
            ((TextView) item.findViewById(R.id.tv_item_vehicle)).setText(
                    (r.vehicle == null || r.vehicle.isEmpty()) ? "车型未记录" : r.vehicle);
            ((TextView) item.findViewById(R.id.tv_item_dist)).setText(
                    String.format(Locale.US, "%.2f km", r.distanceM / 1000.0));
            ((TextView) item.findViewById(R.id.tv_item_duration)).setText(formatDuration(r.durationSec));
            double avg = r.durationSec > 0 ? r.distanceM / r.durationSec * 3.6 : 0;
            ((TextView) item.findViewById(R.id.tv_item_speed)).setText(String.format(Locale.US,
                    "最大 %.1f km/h   ·   均速 %.1f km/h   ·   G %.2f",
                    r.maxSpeedKmh, avg, r.maxAccelG));
            ((TextView) item.findViewById(R.id.tv_item_extra)).setText((r.hasAltitude
                    ? String.format(Locale.US, "海拔 %.0f~%.0f m", r.minAltM, r.maxAltM)
                    : "海拔 --") + "  ·  点击看地图  ·  长按删除");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(12 * d);
            item.setLayoutParams(lp);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(RouteActivity.this, RouteMapActivity.class)
                            .putExtra("route_index", index));
                }
            });
            item.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    UiDialog.confirm(RouteActivity.this, "删除路线",
                            "确定删除这条路线吗？删除后无法恢复。", "取消", "删除",
                            new UiDialog.OnConfirm() {
                                @Override
                                public void run() {
                                    RouteStore.remove(index);
                                    refreshList();
                                }
                            });
                    return true;
                }
            });
            list.addView(item);
        }

        boolean land = isLandscape();
        if (empty) {
            if (mDetail != null) {
                mDetail.setVisibility(land ? View.VISIBLE : View.GONE);
            }
            if (mDetailInfo != null) {
                mDetailInfo.setText("还没有路线 · 在仪表页点开始记录");
            }
            if (mListScroll != null) {
                mListScroll.setVisibility(View.VISIBLE);
            }
            if (mRouteView != null) {
                mRouteView.setPoints(null);
            }
        } else if (land) {
            // 横屏：左列表右详情，默认展示最新一条
            if (mListScroll != null) {
                mListScroll.setVisibility(View.VISIBLE);
            }
            if (mDetail != null) {
                mDetail.setVisibility(View.VISIBLE);
            }
            showDetail(routes.get(0));
        } else {
            // 竖屏：先列表，点击后再看详情
            if (mListScroll != null) {
                mListScroll.setVisibility(View.VISIBLE);
            }
            if (mDetail != null) {
                mDetail.setVisibility(View.GONE);
            }
            if (mTitle != null) {
                mTitle.setText("路线");
            }
        }
    }

    private void showDetail(RouteStore.Route r) {
        if (mRouteView != null) {
            mRouteView.setPoints(r.points);
        }
        if (mDetailInfo != null) {
            mDetailInfo.setText(String.format(Locale.US, "%.2f km · %d 个点",
                    r.distanceM / 1000.0, r.points.size()));
        }
        if (mTitle != null && isLandscape()) {
            mTitle.setText("路线");
        } else if (mTitle != null) {
            mTitle.setText("路线详情");
        }
        if (mDetail != null) {
            mDetail.setVisibility(View.VISIBLE);
        }
        if (!isLandscape() && mListScroll != null) {
            mListScroll.setVisibility(View.GONE);
        }
    }

    private String formatDuration(long sec) {
        return String.format(Locale.US, "%02d:%02d:%02d",
                sec / 3600, (sec / 60) % 60, sec % 60);
    }

    private void handleBack() {
        boolean land = isLandscape();
        if (!land && mDetail != null && mDetail.getVisibility() == View.VISIBLE) {
            mDetail.setVisibility(View.GONE);
            if (mListScroll != null) {
                mListScroll.setVisibility(View.VISIBLE);
            }
            if (mTitle != null) {
                mTitle.setText("路线");
            }
            return;
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }
}
