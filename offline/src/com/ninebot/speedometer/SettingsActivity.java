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
    public static final String KEY_HIDE_CLOCK_G = "hide_clock_g";
    public static final String KEY_ALWAYS_BACKGROUND = "always_background";
    private static final int REQ_PERM_NOTI = 2301;
    private static final int REQ_PERM_BG_LOC = 2302;
    private static final int REQ_IMPORT_ROUTES = 2303;
    private static final int REQ_EXPORT_DOC = 2304;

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
        swTilt.setChecked(mPrefs.getBoolean(KEY_TILT, true));
        swTilt.setOnCheckedChangeListener(new C17Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(C17Switch buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(KEY_TILT, isChecked).apply();
            }
        });

        // 隐藏主页的时间和G值
        C17Switch swHideClockG = (C17Switch) findViewById(R.id.sw_hide_clock_g);
        swHideClockG.setChecked(mPrefs.getBoolean(KEY_HIDE_CLOCK_G, false));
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

        // 速度刷新率（200ms ~ 2000ms 无极调节）
        final android.widget.TextView tvRefresh =
                (android.widget.TextView) findViewById(R.id.tv_refresh_value);
        android.widget.SeekBar sbRefresh = (android.widget.SeekBar) findViewById(R.id.sb_refresh);
        int refreshMs = mPrefs.getInt(KEY_SPEED_REFRESH, 400);
        if (refreshMs < 200) {
            refreshMs = 200;
        }
        if (refreshMs > 2000) {
            refreshMs = 2000;
        }
        sbRefresh.setProgress(refreshMs - 200);
        tvRefresh.setText(refreshMs + " ms");
        sbRefresh.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                int v = 200 + progress;
                tvRefresh.setText(v + " ms");
                if (fromUser) {
                    mPrefs.edit().putInt(KEY_SPEED_REFRESH, v).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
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

        // 导入导出骑行记录
        findViewById(R.id.row_export).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportRoutes();
            }
        });
        findViewById(R.id.row_import).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                importRoutes();
            }
        });

        // 作者主页
        findViewById(R.id.row_author).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAuthorPage();
            }
        });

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
