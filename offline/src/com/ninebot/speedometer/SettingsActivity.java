package com.ninebot.speedometer;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.os.Build;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import com.ninebot.speedometer.view.C17Switch;
import android.widget.Toast;

/**
 * 设置页（ColorOS 风格，支持深浅色切换）
 *
 * 自动暂停 / 屏幕常亮 / 骑行记录权限 / 开发者模式 / 深色模式
 * 深色模式：切换后保存并重建本页；默认深色。
 */
public class SettingsActivity extends Activity {

    public static final String PREFS = "speedometer_prefs";
    public static final String KEY_AUTO_PAUSE = "auto_pause";
    public static final String KEY_KEEP_ON = "keep_screen_on";
    public static final String KEY_DEVELOPER = "developer_mode";
    public static final String KEY_DARK_MODE = "dark_mode";
    public static final String KEY_SPEED_REFRESH = "speed_refresh_ms";
    public static final String KEY_OVERSPEED = "overspeed_kmh";
    public static final String KEY_TILT = "gauge_tilt";
    public static final String KEY_LOCATION_MODE = "location_mode";
    public static final String KEY_HIDE_CLOCK_G = "hide_clock_g";
    public static final String KEY_ALWAYS_BACKGROUND = "always_background";
    private static final int REQ_PERM_NOTI = 2301;
    private static final int REQ_PERM_BG_LOC = 2302;
    private static final int REQ_IMPORT_ROUTES = 2303;
    private static final int REQ_EXPORT_DOC = 2304;
    private static final int REQ_BLE_PERM = 2601;
    private long mUpdateDownloadId = -1L;
    private android.content.BroadcastReceiver mUpdateReceiver;

    private SharedPreferences mPrefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        mPrefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        setTheme(R.style.Theme_Settings_Dark);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        // 自动暂停
        C17Switch swAutoPause = (C17Switch) findViewById(R.id.sw_auto_pause);
        swAutoPause.setChecked(mPrefs.getBoolean(KEY_AUTO_PAUSE, true));
        swAutoPause.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_AUTO_PAUSE, isChecked).apply();
            }
        });

        // 屏幕常亮
        C17Switch swKeepOn = (C17Switch) findViewById(R.id.sw_keep_on);
        swKeepOn.setChecked(mPrefs.getBoolean(KEY_KEEP_ON, true));
        swKeepOn.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_KEEP_ON, isChecked).apply();
            }
        });

        // 仪表随动（陀螺仪微立体效果）
        C17Switch swTilt = (C17Switch) findViewById(R.id.sw_tilt);
        swTilt.setChecked(mPrefs.getBoolean(KEY_TILT, false));
        swTilt.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_TILT, isChecked).apply();
            }
        });

        // 隐藏主页的时间和G值
        C17Switch swHideClockG = (C17Switch) findViewById(R.id.sw_hide_clock_g);
        swHideClockG.setChecked(mPrefs.getBoolean(KEY_HIDE_CLOCK_G, true));
        swHideClockG.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_HIDE_CLOCK_G, isChecked).apply();
            }
        });

        // 开发者模式
        C17Switch swDev = (C17Switch) findViewById(R.id.sw_developer);
        swDev.setChecked(mPrefs.getBoolean(KEY_DEVELOPER, false));
        swDev.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_DEVELOPER, isChecked).apply();
                Toast.makeText(SettingsActivity.this,
                        isChecked ? "开发者模式已开启" : "开发者模式已关闭",
                        Toast.LENGTH_SHORT).show();
            }
        });

        // 超速阈值（0~150 km/h，0 = 关闭）
        final android.widget.TextView tvLimit =
                (android.widget.TextView) findViewById(R.id.tv_speed_limit_value);
        android.widget.SeekBar sbLimit = (android.widget.SeekBar) findViewById(R.id.sb_speed_limit);
        int limit = mPrefs.getInt(KEY_OVERSPEED, 0);
        if (limit < 0) {
            limit = 0;
        }
        if (limit > 150) {
            limit = 150;
        }
        sbLimit.setProgress(limit);
        tvLimit.setText(limit == 0 ? "关闭" : limit + " km/h");
        sbLimit.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                tvLimit.setText(progress == 0 ? "关闭" : progress + " km/h");
                if (fromUser) {
                    mPrefs.edit().putInt(KEY_OVERSPEED, progress).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
            }
        });

        // 后台始终运行
        C17Switch swAlways = (C17Switch) findViewById(R.id.sw_always_bg);
        swAlways.setChecked(mPrefs.getBoolean(KEY_ALWAYS_BACKGROUND, false));
        swAlways.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_ALWAYS_BACKGROUND, isChecked).apply();
            }
        });

        // 后台权限申请（通知 / 后台定位 / 电池优化）
        findViewById(R.id.row_bg_perm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestBackgroundPermissions();
            }
        });

        // GitHub 仓库链接
        findViewById(R.id.tv_github_link).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openGithubRepo();
            }
        });

        // 作者主页
        findViewById(R.id.row_author).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAuthorPage();
            }
        });

        // 九号蓝牙配对
        findViewById(R.id.row_ble).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startBleScanFlow();
            }
        });
        updateBleStatusText();

        // 定位方式切换
        findViewById(R.id.row_location_mode).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleLocationMode();
            }
        });
        updateLocationModeLabel();

        // 导出日志
        findViewById(R.id.row_log).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportLogs();
            }
        });

        // 检查 GitHub 更新
        findViewById(R.id.row_update).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkGithubUpdate();
            }
        });
        updateVersionLabel();

        // 权限设置 -> 系统应用详情页
        findViewById(R.id.row_perm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAppDetail();
            }
        });
    }


    private void requestBackgroundPermissions() {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_PERM_NOTI);
                return;
            }
            if (Build.VERSION.SDK_INT >= 29
                    && checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.ACCESS_BACKGROUND_LOCATION"},
                        REQ_PERM_BG_LOC);
                return;
            }
        } catch (Throwable ignored) {
        }
        requestIgnoreBatteryOptimization();
    }

    private void requestIgnoreBatteryOptimization() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
                Toast.makeText(this, "后台权限已就绪", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent it = new Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS");
            it.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(it);
        } catch (Throwable t) {
            Toast.makeText(this, "请到系统设置里允许后台运行", Toast.LENGTH_LONG).show();
            openAppDetail();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            Toast.makeText(this, "未授予权限，可稍后再点", Toast.LENGTH_SHORT).show();
            return;
        }
        if (requestCode == REQ_PERM_NOTI) {
            requestBackgroundPermissions();
        } else if (requestCode == REQ_PERM_BG_LOC) {
            requestIgnoreBatteryOptimization();
        } else if (requestCode == REQ_BLE_PERM) {
            startBleScanFlow();
        }
    }

    private boolean hasBlePermissions() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                return checkSelfPermission("android.permission.BLUETOOTH_SCAN")
                        == PackageManager.PERMISSION_GRANTED
                        && checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                        == PackageManager.PERMISSION_GRANTED;
            }
            return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void startBleScanFlow() {
        if (!hasBlePermissions()) {
            if (Build.VERSION.SDK_INT >= 31) {
                requestPermissions(new String[]{
                        "android.permission.BLUETOOTH_SCAN",
                        "android.permission.BLUETOOTH_CONNECT"}, REQ_BLE_PERM);
            } else {
                requestPermissions(new String[]{
                        android.Manifest.permission.ACCESS_FINE_LOCATION}, REQ_BLE_PERM);
            }
            return;
        }
        NinebotBleManager mgr = NinebotBleManager.get(this);
        mgr.setListener(new NinebotBleManager.Listener() {
            @Override
            public void onBleStatus(final String status) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        updateBleStatusText(status);
                    }
                });
            }

            @Override
            public void onBleDevices(final java.util.List<NinebotBleManager.DeviceItem> devices) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showBleDeviceDialog(devices);
                    }
                });
            }
        });
        updateBleStatusText("正在扫描…");
        mgr.startScan();
    }

    private void showBleDeviceDialog(final java.util.List<NinebotBleManager.DeviceItem> devices) {
        if (isFinishing() || devices == null || devices.isEmpty()) {
            Toast.makeText(this, "没有扫描到蓝牙设备，请靠近车辆重试", Toast.LENGTH_SHORT).show();
            updateBleStatusText("未找到设备");
            return;
        }
        String[] items = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            items[i] = devices.get(i).label();
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("选择九号车辆")
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        NinebotBleManager.DeviceItem it = devices.get(which);
                        NinebotBleManager.get(SettingsActivity.this)
                                .connect(it.device, it.name);
                        updateBleStatusText("正在连接 " + it.name + " …");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void updateBleStatusText() {
        NinebotBleManager mgr = NinebotBleManager.get(this);
        if (mgr.isAuthenticated()) {
            updateBleStatusText("已连接 " + (mgr.getSerial() == null ? "" : mgr.getSerial()));
        } else if (mgr.isConnected()) {
            updateBleStatusText("连接中…");
        } else {
            updateBleStatusText("未连接");
        }
    }

    private void updateBleStatusText(String text) {
        android.widget.TextView tv = (android.widget.TextView) findViewById(R.id.tv_ble_status);
        if (tv != null) {
            tv.setText(text);
        }
    }

    private void exportRoutes() {
        RouteStore.init(this);
        String json = RouteStore.exportJson();
        String name = "ninebot_routes.json";
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                ContentValues cv = new ContentValues();
                cv.put("_display_name", name);
                cv.put("mime_type", "application/json");
                cv.put("relative_path", "Download/");
                android.net.Uri uri = getContentResolver().insert(
                        android.net.Uri.parse("content://media/external/downloads"), cv);
                if (uri != null) {
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                    os.write(json.getBytes("UTF-8"));
                    os.close();
                    Toast.makeText(this, "已导出到 Download/" + name, Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("application/json");
            it.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(it, REQ_EXPORT_DOC);
        } catch (Throwable t) {
            Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void importRoutes() {
        RouteStore.init(this);
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("*/*");
            it.putExtra("android.provider.extra.INITIAL_URI",
                    android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"));
            startActivityForResult(it, REQ_IMPORT_ROUTES);
        } catch (Throwable t) {
            Toast.makeText(this, "打开文件选择器失败", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == REQ_IMPORT_ROUTES) {
            try {
                java.io.InputStream in = getContentResolver().openInputStream(data.getData());
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                }
                in.close();
                int added = RouteStore.importJson(new String(bos.toByteArray(), "UTF-8"));
                Toast.makeText(this, added > 0 ? ("已导入 " + added + " 条骑行记录")
                        : "没有可导入的新记录", Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(this, "导入失败：文件格式不对", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_EXPORT_DOC) {
            try {
                java.io.OutputStream os = getContentResolver().openOutputStream(data.getData());
                os.write(RouteStore.exportJson().getBytes("UTF-8"));
                os.close();
                Toast.makeText(this, "已导出骑行记录", Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(this, "导出失败", Toast.LENGTH_LONG).show();
            }
        }
    }

    private String getLocationMode() {
        String v = mPrefs.getString(KEY_LOCATION_MODE, null);
        if (v == null) {
            v = mPrefs.contains("location_use_amap")
                    ? (mPrefs.getBoolean("location_use_amap", false) ? "amap" : "system")
                    : "system";
        }
        return v;
    }

    private static String locationModeLabel(String mode) {
        if ("ninebot".equals(mode)) {
            return "九号定位";
        }
        return "system".equals(mode) ? "系统定位" : "高德定位";
    }

    private void updateLocationModeLabel() {
        android.widget.TextView tv = (android.widget.TextView) findViewById(R.id.tv_location_mode);
        if (tv != null) {
            tv.setText(locationModeLabel(getLocationMode()));
        }
    }

    private void toggleLocationMode() {
        String cur = getLocationMode();
        String next = "amap".equals(cur) ? "system"
                : ("system".equals(cur) ? "ninebot" : "amap");
        mPrefs.edit().putString(KEY_LOCATION_MODE, next).apply();
        updateLocationModeLabel();
        Toast.makeText(this, "已切换为" + locationModeLabel(next), Toast.LENGTH_SHORT).show();
    }

    private void updateVersionLabel() {
        android.widget.TextView tv = (android.widget.TextView) findViewById(R.id.tv_update_value);
        if (tv == null) {
            return;
        }
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            tv.setText("当前 " + v);
        } catch (Throwable ignored) {
        }
    }

    private void checkGithubUpdate() {
        Toast.makeText(this, "正在检查更新…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String tag = null;
                String apkUrl = null;
                String err = null;
                try {
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(
                            "https://api.github.com/repos/0721Max/0721max/releases/latest").openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestProperty("Accept", "application/vnd.github+json");
                    conn.setRequestProperty("User-Agent", "NinebotSpeedometer");
                    java.io.InputStream in = conn.getResponseCode() == 200
                            ? conn.getInputStream() : conn.getErrorStream();
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                    in.close();
                    org.json.JSONObject o = new org.json.JSONObject(
                            new String(bos.toByteArray(), "UTF-8"));
                    tag = o.optString("tag_name", "");
                    org.json.JSONArray assets = o.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            org.json.JSONObject a = assets.getJSONObject(i);
                            if (a.optString("name", "").endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url", null);
                                break;
                            }
                        }
                    }
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName();
                }
                final String fTag = tag, fUrl = apkUrl, fErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handleUpdateInfo(fTag, fUrl, fErr);
                    }
                });
            }
        }).start();
    }

    private void handleUpdateInfo(String tag, String apkUrl, String err) {
        if (err != null || tag == null || tag.isEmpty()) {
            Toast.makeText(this, "检查更新失败，请检查网络", Toast.LENGTH_SHORT).show();
            return;
        }
        String latest = (tag.startsWith("v") || tag.startsWith("V"))
                ? tag.substring(1) : tag;
        String current = "";
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (v != null) {
                current = v;
            }
        } catch (Throwable ignored) {
        }
        if (!isVersionNewer(latest, current)) {
            Toast.makeText(this, "已是最新版本 " + current, Toast.LENGTH_SHORT).show();
            return;
        }
        if (apkUrl == null || apkUrl.isEmpty()) {
            Toast.makeText(this, "发现新版本 " + latest + "，但该 Release 没有 APK 附件",
                    Toast.LENGTH_LONG).show();
            return;
        }
        final String url = apkUrl;
        final String ver = latest;
        UiDialog.confirm(this, "发现新版本 " + ver,
                "当前版本 " + current + "，是否下载并安装？",
                "取消", "下载安装",
                new UiDialog.OnConfirm() {
                    @Override
                    public void run() {
                        downloadUpdate(url, ver);
                    }
                });
    }

    private static boolean isVersionNewer(String latest, String current) {
        try {
            String[] a = latest.split("\\.");
            String[] b = current.split("\\.");
            int len = Math.max(a.length, b.length);
            for (int i = 0; i < len; i++) {
                int x = i < a.length
                        ? Integer.parseInt(a[i].replaceAll("[^0-9]", "")) : 0;
                int y = i < b.length
                        ? Integer.parseInt(b[i].replaceAll("[^0-9]", "")) : 0;
                if (x != y) {
                    return x > y;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void downloadUpdate(String url, String version) {
        try {
            final android.app.DownloadManager dm =
                    (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (dm == null) {
                Toast.makeText(this, "下载服务不可用", Toast.LENGTH_SHORT).show();
                return;
            }
            if (mUpdateReceiver != null) {
                try {
                    unregisterReceiver(mUpdateReceiver);
                } catch (Throwable ignored) {
                }
                mUpdateReceiver = null;
            }
            mUpdateReceiver = new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context context, Intent intent) {
                    long id = intent.getLongExtra(
                            android.app.DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
                    if (id != mUpdateDownloadId) {
                        return;
                    }
                    try {
                        android.net.Uri uri = dm.getUriForDownloadedFile(id);
                        if (uri == null) {
                            throw new Exception("no uri");
                        }
                        Intent it = new Intent(Intent.ACTION_VIEW);
                        it.setDataAndType(uri, "application/vnd.android.package-archive");
                        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(it);
                    } catch (Throwable t) {
                        Toast.makeText(SettingsActivity.this,
                                "安装失败，请在 Download 目录手动打开 APK",
                                Toast.LENGTH_LONG).show();
                    }
                }
            };
            registerReceiver(mUpdateReceiver,
                    new android.content.IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE));
            android.app.DownloadManager.Request req =
                    new android.app.DownloadManager.Request(android.net.Uri.parse(url));
            req.setTitle("速度表 " + version);
            req.setDescription("正在下载新版本 APK");
            req.setNotificationVisibility(
                    android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS,
                    "NinebotSpeedometer-update.apk");
            mUpdateDownloadId = dm.enqueue(req);
            Toast.makeText(this, "开始下载更新…", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "下载启动失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportLogs() {
        String mode = getLocationMode();
        StringBuilder sb = new StringBuilder();
        sb.append("速度表运行日志\n");
        try {
            android.content.pm.PackageInfo pi =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            sb.append("版本: ").append(pi.versionName).append(" (code ")
                    .append(pi.versionCode).append(")\n");
        } catch (Throwable ignored) {
        }
        sb.append("时间: ").append(new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date())).append('\n');
        sb.append("定位方式: ").append("ninebot".equals(mode) ? "九号定位"
                : ("system".equals(mode) ? "系统定位" : "高德定位")).append('\n');
        NinebotBleManager ble = NinebotBleManager.get(this);
        sb.append("九号蓝牙: ").append(ble.isAuthenticated() ? "已认证"
                : (ble.isConnected() ? "连接中" : "未连接"));
        if (ble.getSerial() != null) {
            sb.append(" SN=").append(ble.getSerial());
        }
        sb.append('\n').append("----------------------------------------\n");
        sb.append(AppLog.dump());
        String text = sb.toString();
        String name = "ninebot_log_" + new java.text.SimpleDateFormat(
                "yyyyMMdd_HHmmss", java.util.Locale.US).format(new java.util.Date()) + ".txt";
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put("_display_name", name);
                cv.put("mime_type", "text/plain");
                cv.put("relative_path", "Download/");
                android.net.Uri uri = getContentResolver().insert(
                        android.net.Uri.parse("content://media/external/downloads"), cv);
                if (uri != null) {
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                    os.write(text.getBytes("UTF-8"));
                    os.close();
                    Toast.makeText(this, "日志已导出到 Download/" + name,
                            Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            java.io.File dir = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            java.io.File f = new java.io.File(dir, name);
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(text.getBytes("UTF-8"));
            fos.close();
            Toast.makeText(this, "日志已导出到 " + f.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "导出失败：" + t.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openGithubRepo() {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/0721Max/0721max"));
            startActivity(it);
        } catch (Throwable t) {
            Toast.makeText(this, "未找到可打开的浏览器", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAuthorPage() {
        String id = "1314.520xyz";
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("douyin", id));
            }
            Toast.makeText(this, "抖音号已复制：" + id, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
        // 先尝试在抖音 App 里按用户搜索（抖音号无法直接定位到主页，需要 sec_uid）
        try {
            Intent deep = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                    "snssdk1128://search/result?keyword=" + android.net.Uri.encode(id) + "&type=user"));
            deep.setPackage("com.ss.android.ugc.aweme");
            startActivity(deep);
            return;
        } catch (Throwable ignored) {
        }
        // 没装抖音/不支持该 scheme：打开网页版“用户”搜索
        try {
            Intent it = new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.douyin.com/search/" + id + "?type=user"));
            startActivity(it);
        } catch (Throwable t) {
            Toast.makeText(this, "未找到抖音或浏览器", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppDetail() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "请在系统设置中给本应用开启定位权限", Toast.LENGTH_LONG).show();
        }
    }
}
