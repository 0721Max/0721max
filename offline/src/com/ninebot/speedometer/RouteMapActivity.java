package com.ninebot.speedometer;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 路线详情页：全屏地图 + 悬浮“数据小窗”（可点击折叠）。
 * 地图 = WebView + Leaflet + 高德国内栅格瓦片（无 Key）；GPS 为 WGS-84，绘制前转 GCJ-02。
 */
public class RouteMapActivity extends Activity {

    private WebView mWebView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.Theme_Settings_Dark);
        super.onCreate(savedInstanceState);
        RouteStore.init(this);
        UiFullscreen.enter(this);
        setContentView(R.layout.activity_route_map);
        applyInsets();

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        int index = getIntent().getIntExtra("route_index", 0);
        List<RouteStore.Route> routes = RouteStore.getRoutes();
        if (routes.isEmpty()) {
            finish();
            return;
        }
        if (index < 0 || index >= routes.size()) {
            index = 0;
        }
        RouteStore.Route route = routes.get(index);

        initMap(route);
        bindStats(route);
    }

    /** 全面屏安全区：返回键/缩放键避开状态栏与挖孔，数据小窗避开底部手势条 */
    private void applyInsets() {
        final View root = findViewById(R.id.map_root);
        if (root == null) {
            return;
        }
        final float d = getResources().getDisplayMetrics().density;
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets insets) {
                int top = UiFullscreen.top(insets);
                int bottom = UiFullscreen.bottom(insets);
                int left = UiFullscreen.left(insets);
                int right = UiFullscreen.right(insets);
                int base = Math.round(16f * d);
                View back = findViewById(R.id.btn_back);
                if (back != null) {
                    android.widget.FrameLayout.LayoutParams lp =
                            (android.widget.FrameLayout.LayoutParams) back.getLayoutParams();
                    lp.topMargin = top + base;
                    lp.leftMargin = left + base;
                    back.setLayoutParams(lp);
                }
                View zoom = findViewById(R.id.zoom_box);
                if (zoom != null) {
                    android.widget.FrameLayout.LayoutParams lp =
                            (android.widget.FrameLayout.LayoutParams) zoom.getLayoutParams();
                    lp.topMargin = top + base;
                    lp.rightMargin = right + base;
                    zoom.setLayoutParams(lp);
                }
                View stat = findViewById(R.id.stat_window);
                if (stat != null) {
                    android.widget.FrameLayout.LayoutParams lp =
                            (android.widget.FrameLayout.LayoutParams) stat.getLayoutParams();
                    lp.bottomMargin = bottom + base;
                    stat.setLayoutParams(lp);
                }
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    // ---------------- 地图 ----------------

    private void initMap(RouteStore.Route route) {
        mWebView = (WebView) findViewById(R.id.map_web);
        WebSettings ws = mWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        mWebView.setBackgroundColor(0xFF101010);

        View zin = findViewById(R.id.btn_zoom_in);
        if (zin != null) {
            zin.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mWebView.evaluateJavascript("(function(){if(window.map){map.zoomIn(1,{animate:true});}})()", null);
                }
            });
        }
        View zout = findViewById(R.id.btn_zoom_out);
        if (zout != null) {
            zout.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mWebView.evaluateJavascript("(function(){if(window.map){map.zoomOut(1,{animate:true});}})()", null);
                }
            });
        }

        StringBuilder coords = new StringBuilder("[");
        for (int i = 0; i < route.points.size(); i++) {
            double[] p = route.points.get(i);
            if (i > 0) {
                coords.append(',');
            }
            coords.append('[').append(p[0]).append(',').append(p[1]).append(']');
        }
        coords.append(']');

        mWebView.loadDataWithBaseURL("https://map.local/",
                buildHtml(coords.toString()), "text/html", "UTF-8", null);
    }

    private String readAsset(String path) {
        try (InputStream in = getAssets().open(path)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private String buildHtml(String coordsJson) {
        String css = readAsset("leaflet/leaflet.css");
        String js = readAsset("leaflet/leaflet.js");
        return "<!DOCTYPE html><html><head><meta charset='utf-8'/>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no'/>"
                + "<style>" + css + "</style>"
                + "<style>html,body,#map{height:100%;margin:0;background:#101010}</style>"
                + "<style>"
                + ".route-glow{filter:drop-shadow(0 0 4px rgba(255,206,0,.9));}"
                + ".route-flow{animation:routeFlow 1.2s linear infinite;}"
                + "@keyframes routeFlow{from{stroke-dashoffset:0}to{stroke-dashoffset:-32}}"
                + ".se-label{background:rgba(0,0,0,.65);color:#fff;font-size:11px;line-height:18px;"
                + "padding:1px 6px;border-radius:9px;white-space:nowrap;font-family:sans-serif;"
                + "border:1px solid rgba(255,255,255,.25);}"
                + "</style>"
                + "</head><body><div id='map'></div>"
                + "<script>" + js + "</script>"
                + "<script>" + mapScript(coordsJson) + "</script></body></html>";
    }

    private String mapScript(String coordsJson) {
        return ""
                + "var pts=" + coordsJson + ";"
                + "function outOfChina(lat,lng){return(lng<72.004||lng>137.8347||lat<0.8293||lat>55.8271);}"
                + "function transformLat(x,y){"
                + "var ret=-100.0+2.0*x+3.0*y+0.2*y*y+0.1*x*y+0.2*Math.sqrt(Math.abs(x));"
                + "ret+=(20.0*Math.sin(6.0*x*Math.PI)+20.0*Math.sin(2.0*x*Math.PI))*2.0/3.0;"
                + "ret+=(20.0*Math.sin(y*Math.PI)+40.0*Math.sin(y/3.0*Math.PI))*2.0/3.0;"
                + "ret+=(160.0*Math.sin(y/12.0*Math.PI)+320*Math.sin(y*Math.PI/30.0))*2.0/3.0;"
                + "return ret;}"
                + "function transformLng(x,y){"
                + "var ret=300.0+x+2.0*y+0.1*x*x+0.1*x*y+0.1*Math.sqrt(Math.abs(x));"
                + "ret+=(20.0*Math.sin(6.0*x*Math.PI)+20.0*Math.sin(2.0*x*Math.PI))*2.0/3.0;"
                + "ret+=(20.0*Math.sin(x*Math.PI)+40.0*Math.sin(x/3.0*Math.PI))*2.0/3.0;"
                + "ret+=(150.0*Math.sin(x/12.0*Math.PI)+300.0*Math.sin(x/30.0*Math.PI))*2.0/3.0;"
                + "return ret;}"
                + "function wgs2gcj(lat,lng){"
                + "if(outOfChina(lat,lng))return[lat,lng];"
                + "var dLat=transformLat(lng-105.0,lat-35.0);"
                + "var dLng=transformLng(lng-105.0,lat-35.0);"
                + "var radLat=lat/180.0*Math.PI;"
                + "var magic=Math.sin(radLat);magic=1-0.00669342162296594323*magic*magic;"
                + "var sqrtMagic=Math.sqrt(magic);"
                + "dLat=(dLat*180.0)/((6378245.0*(1-0.00669342162296594323))/(magic*sqrtMagic)*Math.PI);"
                + "dLng=(dLng*180.0)/(6378245.0/sqrtMagic*Math.cos(radLat)*Math.PI);"
                + "return[lat+dLat,lng+dLng];}"
                + "var ll=pts.map(function(p){var g=wgs2gcj(p[0],p[1]);return[g[0],g[1]];});"
                + "var map=L.map('map',{zoomControl:false,touchZoom:true,dragging:true,doubleClickZoom:true,scrollWheelZoom:true});"
                + "L.tileLayer('https://webrd0{s}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x={x}&y={y}&z={z}',"
                + "{subdomains:['1','2','3','4'],maxZoom:20,maxNativeZoom:18,attribution:'© 高德地图'}).addTo(map);"
                + "if(ll.length>0){"
                + "L.polyline(ll,{color:'#000000',weight:11,opacity:0.35,lineCap:'round',lineJoin:'round'}).addTo(map);"
                + "var line=L.polyline(ll,{color:'#FFCE00',weight:5,lineCap:'round',lineJoin:'round',className:'route-glow'}).addTo(map);"
                + "L.polyline(ll,{color:'#FFFFFF',weight:2,opacity:0.6,dashArray:'2 14',lineCap:'round',lineJoin:'round',className:'route-flow'}).addTo(map);"
                + "L.circleMarker(ll[0],{radius:8,color:'#FFFFFF',weight:2,fillColor:'#22C55E',fillOpacity:1}).addTo(map);"
                + "L.circleMarker(ll[ll.length-1],{radius:8,color:'#FFFFFF',weight:2,fillColor:'#EF4444',fillOpacity:1}).addTo(map);"
                + "var sIcon=L.divIcon({className:'',html:\"<div class='se-label'>起点</div>\",iconSize:[40,20],iconAnchor:[20,26]});"
                + "var eIcon=L.divIcon({className:'',html:\"<div class='se-label'>终点</div>\",iconSize:[40,20],iconAnchor:[20,26]});"
                + "L.marker(ll[0],{icon:sIcon}).addTo(map);"
                + "L.marker(ll[ll.length-1],{icon:eIcon}).addTo(map);"
                + "if(ll.length>1){map.fitBounds(line.getBounds(),{padding:[30,30],maxZoom:17});}"
                + "else{map.setView(ll[0],16);}"
                + "}else{map.setView([39.9,116.4],4);}";
    }

    // ---------------- 统计小窗 ----------------

    private void bindStats(final RouteStore.Route r) {
        TextView duration = (TextView) findViewById(R.id.tv_duration);
        TextView datetime = (TextView) findViewById(R.id.tv_datetime);
        TextView vmax = (TextView) findViewById(R.id.tv_stat_vmax);
        TextView vavg = (TextView) findViewById(R.id.tv_stat_vavg);
        TextView gmax = (TextView) findViewById(R.id.tv_stat_gmax);
        TextView dist = (TextView) findViewById(R.id.tv_stat_dist);
        TextView alt = (TextView) findViewById(R.id.tv_stat_alt);
        TextView points = (TextView) findViewById(R.id.tv_stat_points);
        final View detail = findViewById(R.id.stat_detail);
        final TextView summary = (TextView) findViewById(R.id.tv_stat_summary);

        long sec = Math.max(0, r.durationSec);
        String dur = String.format(Locale.US, "%02d:%02d:%02d",
                sec / 3600, (sec / 60) % 60, sec % 60);
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.US)
                .format(new Date(r.startTime));
        double avg = sec > 0 ? r.distanceM / sec * 3.6 : 0;

        if (duration != null) {
            duration.setText(dur);
        }
        if (datetime != null) {
            datetime.setText(when + ((r.vehicle == null || r.vehicle.isEmpty())
                    ? "" : "  ·  " + r.vehicle));
        }
        if (vmax != null) {
            vmax.setText(String.format(Locale.US, "%.1f km/h", r.maxSpeedKmh));
        }
        if (vavg != null) {
            vavg.setText(String.format(Locale.US, "%.1f km/h", avg));
        }
        if (gmax != null) {
            gmax.setText(String.format(Locale.US, "%.2f G", r.maxAccelG));
        }
        if (dist != null) {
            dist.setText(String.format(Locale.US, "%.2f km", r.distanceM / 1000.0));
        }
        if (alt != null) {
            alt.setText(r.hasAltitude
                    ? String.format(Locale.US, "%.0f~%.0f m", r.minAltM, r.maxAltM)
                    : "--");
        }
        if (points != null) {
            points.setText(String.valueOf(r.points.size()));
        }
        if (summary != null) {
            summary.setText(String.format(Locale.US, "最大 %.1f km/h · G %.2f · %.2f km",
                    r.maxSpeedKmh, r.maxAccelG, r.distanceM / 1000.0));
        }

        View window = findViewById(R.id.stat_window);
        if (window != null && detail != null && summary != null) {
            window.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean expanded = detail.getVisibility() == View.VISIBLE;
                    detail.setVisibility(expanded ? View.GONE : View.VISIBLE);
                    summary.setVisibility(expanded ? View.VISIBLE : View.GONE);
                }
            });
        }
    }
}
