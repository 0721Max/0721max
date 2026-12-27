package com.ninebot.speedometer;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import com.ninebot.speedometer.view.AccelerateBar;
import com.ninebot.speedometer.view.GpsSignalView;
import com.ninebot.speedometer.view.PlayPauseView;
import com.ninebot.speedometer.view.SpeedometerView;

import java.util.List;
import java.util.Locale;

/**
 * 九号 TFT 仪表「速度表」· GPS + 传感器融合版
 *
 * 定位/测速策略：
 *   1. GPS 提供绝对位置与速度，只采信精度 ≤ 50m 的点；
 *   2. 速度优先用「两点距离 / 时间差」推算，getSpeed() 只作上限约束（更抗漂移）；
 *   3. 加速度计做静止检测（滑动窗口标准差），静止时速度强制归零、里程停止累加；
 *   4. 陀螺仪做运动检测，角速度超阈值立即解除静止判定（避免起步延迟）；
 *   5. 输出做一阶低通平滑，避免数字跳动。
 *
 * 没有加速度计时退化为「连续 3 次低速即视为静止」。
 */
public class MainActivity extends Activity implements LocationListener, SensorEventListener {

    private static final int REQ_LOCATION = 1001;
    /** 定位刷新间隔（毫秒）：越小越跟手，越费电。硬件实际刷新率通常 1Hz，部分机型支持 5Hz */
    private static final long GPS_INTERVAL_MS = 400L;
    private static final long NET_INTERVAL_MS = 1000L;

    /** 九号（Segway-Ninebot）常见车型，按系列分组，供用户挑选 */
    private static final String[] MODELS = {
            // 极核 ZEEHO
            "AE8 S+", "AE8", "AE7", "AE6 Ultra", "AE6", "AE6+",
            "AE4 SE+", "AE4", "AE3 Pro", "AE2 Pro", "AE2", "MO",
            // 小牛 NIU
            "NXT", "NQi", "NQi GT", "NQi Sport", "MQi2", "MQi GT",
            "MQiL", "UQi", "UQis", "GOVA G0", "GOVA F0", "GOVA F2",
            "N1S", "RQi",
            // 九号
            "E300P Mk2", "E300P", "E200P", "E125", "E100", "E80C",
            "N100P", "N100", "N90C", "N90", "N85", "N70C",
            "Nz", "Mmax110P", "Mmax110", "Mmax90", "M95C+", "M95C",
            "M85C", "F2z 110", "F2z", "F200", "F90M", "F90",
            "B110P", "B90", "B80", "B65", "B40", "B30C",
            "A90+", "A80+", "A60+", "A40", "A30C", "C90",
            "C80", "C65", "C60", "C40", "Qz", "Q90",
            "Q85", "Q80C", "V70", "V40", "V30C", "Kz",
            "Dz 110P", "Ui", "U1", "MAX G2",
    };


    private static final String[] MODEL_GROUPS = {
            "极核", "小牛", "E 系列", "N 系列", "M 系列", "F 系列", "B 系列", "A 系列", "C 系列", "Q 系列", "V 系列", "其他两轮", "热门"};
    private static final int[] MODEL_GROUP_END = {12, 26, 32, 39, 45, 50, 56, 61, 66, 70, 73, 77, 78};
    private static final int[] MODEL_IMAGES = {
            R.drawable.model_0, R.drawable.model_1, R.drawable.model_2, R.drawable.model_3, R.drawable.model_4, R.drawable.model_5, R.drawable.model_6, R.drawable.model_7, R.drawable.model_8, R.drawable.model_9, R.drawable.model_10, R.drawable.model_11, R.drawable.model_12, R.drawable.model_13, R.drawable.model_14, R.drawable.model_15, R.drawable.model_16, R.drawable.model_17, R.drawable.model_18, R.drawable.model_19, R.drawable.model_20, R.drawable.model_21, R.drawable.model_22, R.drawable.model_23, R.drawable.model_24, R.drawable.model_25, R.drawable.model_26, R.drawable.model_27, R.drawable.model_28, R.drawable.model_29, R.drawable.model_30, R.drawable.model_31, R.drawable.model_32, R.drawable.model_33, R.drawable.model_34, R.drawable.model_35, R.drawable.model_36, R.drawable.model_37, R.drawable.model_38, R.drawable.model_39, R.drawable.model_40, R.drawable.model_41, R.drawable.model_42, R.drawable.model_43, R.drawable.model_44, R.drawable.model_45, R.drawable.model_46, R.drawable.model_47, R.drawable.model_48, R.drawable.model_49, R.drawable.model_50, R.drawable.model_51, R.drawable.model_52, R.drawable.model_53, R.drawable.model_54, R.drawable.model_55, R.drawable.model_56, R.drawable.model_57, R.drawable.model_58, R.drawable.model_59, R.drawable.model_60, R.drawable.model_61, R.drawable.model_62, R.drawable.model_63, R.drawable.model_64, R.drawable.model_65, R.drawable.model_66, R.drawable.model_67, R.drawable.model_68, R.drawable.model_69, R.drawable.model_70, R.drawable.model_71, R.drawable.model_72, R.drawable.model_73, R.drawable.model_74, R.drawable.model_75, R.drawable.model_76, R.drawable.model_77};

    /** 低于该速度按 0 处理（km/h） */
    private static final float SPEED_DEAD_ZONE = 0.8f;
    /** 精度差于此值的定位点不参与测速（米） */
    private static final float MAX_ACCURACY_M = 50f;
    /** 单次跳变超过此距离不计入里程（米） */
    private static final float MAX_JUMP_METER = 300f;
    /** 加速度模长标准差低于此值判为静止（m/s²） */
    private static final float ACC_STILL_STD = 0.15f;
    /** 加速度滑动窗口长度 */
    private static final int ACC_WIN = 16;
    /** 陀螺仪角速度超过此值判为移动（rad/s） */
    private static final float GYRO_MOVE = 0.8f;

    private final android.os.Handler mHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final android.os.Handler mSpeedHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private int mLastShownSpeed = -1;
    private long mLastSpeedTick = 0L;

    /** 约 30fps 显示刷新：把 GPS 1Hz 的速度目标值平滑过渡，并给数字跳动做缩放动画 */
    private final Runnable mSpeedTick = new Runnable() {
        @Override
        public void run() {
            long now = android.os.SystemClock.uptimeMillis();
            long dt = mLastSpeedTick == 0L ? 33L : (now - mLastSpeedTick);
            mLastSpeedTick = now;
            if (dt <= 0L) {
                dt = 33L;
            }
            if (dt > 100L) {
                dt = 100L;
            }
            float timeK = Math.min(1f, dt / 150f);
            float target = mSpeedKmh;
            // 蓝牙已连接九号车辆且速度新鲜时，优先显示车辆速度
            if ("ninebot".equals(mLocationMode)) {
                NinebotBleManager ble = NinebotBleManager.get(MainActivity.this);
                target = ble.hasFreshSpeed() ? ble.getSpeedKmh() : 0f;
                if (target > mMaxSpeedKmh) {
                    mMaxSpeedKmh = target;
                }
            }
            float diff = target - mDisplaySpeed;
            if (target <= 0.05f) {
                // 已判定停车：显示速度快速回零，避免拖尾
                mDisplaySpeed *= (float) Math.pow(0.55, dt / 200.0);
                if (mDisplaySpeed < 0.3f) {
                    mDisplaySpeed = 0f;
                }
            } else if (Math.abs(diff) < 0.4f) {
                mDisplaySpeed = target;
            } else {
                mDisplaySpeed += diff * timeK;
            }
            applyTiltEffect();
            if (mSpeedometer != null && Math.abs(mDisplaySpeed - mLastArcDelta) > 0.03f) {
                mLastArcDelta = mDisplaySpeed;
                mSpeedometer.setDelta(mDisplaySpeed);
            }
            if (mTvSpeed != null) {
                int shown = Math.round(mDisplaySpeed);
                if (shown != mLastShownSpeed) {
                    mLastShownSpeed = shown;
                    mTvSpeed.setText(String.valueOf(shown));
                    // 数字变化时轻微弹一下，变完再回落
                    mTvSpeed.animate().cancel();
                    mTvSpeed.setScaleX(1f);
                    mTvSpeed.setScaleY(1f);
                    mTvSpeed.animate()
                            .scaleX(1.06f).scaleY(1.06f)
                            .setDuration(70L)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator())
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    mTvSpeed.animate()
                                            .scaleX(1f).scaleY(1f)
                                            .setDuration(180L)
                                            .setInterpolator(new android.view.animation.DecelerateInterpolator())
                                            .start();
                                }
                            })
                            .start();
                }
            }
            mDevTickCounter++;
            if (mDeveloperMode && mDevFloatText != null && (mDevTickCounter % 3) == 0
                    && !"ninebot".equals(mLocationMode)) {
                updateDevFloatText();
            }
            boolean over = mOverSpeedKmh > 0 && mDisplaySpeed >= mOverSpeedKmh;
            if (over != mFlashOn) {
                mFlashOn = over;
                if (over) {
                    startOverSpeedFlash();
                } else {
                    stopOverSpeedFlash();
                }
            }
            mSpeedHandler.postDelayed(this, 8L);
        }
    };

    private final Runnable mSecondTick = new Runnable() {
        @Override
        public void run() {
            if (mRecording) {
                boolean stationary = mStill && mSpeedKmh < 1.5f;
                if (stationary) {
                    if (mStillTicks < 1000) {
                        mStillTicks++;
                    }
                } else {
                    mStillTicks = 0;
                }
                boolean shouldPause = mAutoPauseEnabled && stationary && mStillTicks >= 5;
                if (!mAutoPaused && shouldPause) {
                    // 连续静止 5 秒才自动暂停，避免等红灯刚停下就跳
                    mAutoPaused = true;
                } else if (mAutoPaused && (!mAutoPauseEnabled || !stationary)) {
                    // 一起步就恢复计时（重置基准，已过去的暂停时间不补回来）
                    mAutoPaused = false;
                    mSecondsAtStart = mSeconds;
                    mRecordStartElapsed = android.os.SystemClock.elapsedRealtime();
                }
                if (!mAutoPaused && mRecordStartElapsed > 0) {
                    mSeconds = mSecondsAtStart + (int) ((android.os.SystemClock.elapsedRealtime()
                            - mRecordStartElapsed) / 1000L);
                }
            }
            if (mTvClock != null) {
                mTvClock.setText(new java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        .format(new java.util.Date()));
            }
            if ("ninebot".equals(mLocationMode)) {
                updateBleStatsValues();
                NinebotBleManager bleMgr = NinebotBleManager.get(MainActivity.this);
                if (!bleMgr.isConnected() && !bleMgr.isAuthenticated()
                        && SystemClock.elapsedRealtime() - mBleReconnectAt > 8000L) {
                    mBleReconnectAt = SystemClock.elapsedRealtime();
                    bleMgr.connectLast();
                }
            }
            // 前台且长时间没有定位：每 12 秒重新触发一次寻星
            if (mForeground && mLocationManager != null && mLocationRequested
                    && !"ninebot".equals(mLocationMode)) {
                long now = SystemClock.elapsedRealtime();
                boolean noFix = mLastFixElapsed <= 0
                        || now - mLastFixElapsed > 10000L;
                if (noFix && now - mLastSearchKick > 12000L) {
                    restartLocationSearch(false);
                }
            }
            updateTime();
            if (mDeveloperMode) {
                updateBadgeLast();
                updateDevFloatText();
            }
            mHandler.postDelayed(this, 1000L);
        }
    };

    private SpeedometerView mSpeedometer;
    private TextView mTvSpeed;
    private TextView mTvTime;
    private TextView mTvMaxSpeed;
    private TextView mTvMileage;
    private TextView mTvAltitude;
    private TextView mTvGps;
    private TextView mTvMotoBrand;
    private TextView mTvMotoModel;
    private TextView mTvMotoLand;
    private TextView mTvWeather;
    private TextView mTvRouteInfo;
    private TextView mPlayLabel;
    private View mGpsBadge;
    private View mAcceleratePanel;
    private GpsSignalView mGpsSignal;
    private com.ninebot.speedometer.WeatherIconView mWeatherIcon;
    private PlayPauseView mPlayView;
    private com.ninebot.speedometer.view.RouteView mRouteView;
    private AccelerateBar mBar060;
    private AccelerateBar mBar0100;
    private AccelerateBar mBar0400;
    private android.location.LocationManager mLocationManager;
    private android.hardware.SensorManager mSensorManager;
    private android.location.Location mLastLocation;
    private int mSatUsed, mSatVisible;
    private float mSatSnrSum, mSatSnrMax;
    private float mLiveG;
    private int mDevTickCounter;
    private com.ninebot.speedometer.view.GMeterView mGMeterView;
    private android.view.View mSpeedGroup;
    private android.widget.TextView mTvClock;
    private android.view.View mClockGRow;
    private com.ninebot.speedometer.view.GMeterView mHomeGMeter;
    private boolean mHasLinear;
    private float mGx, mGy, mGravX, mGravY, mGravZ = 9.80665f;
    private float mAccRoll, mAccPitch, mTiltRoll, mTiltPitch;
    private float mBasePitch, mBaseRoll;
    private boolean mBaseReady;
    private int mBaseCount;
    private boolean mTiltEnabled = false;
    private boolean mLandscape;
    private boolean mTiltApplied;
    private boolean mSensorsRegistered;
    private boolean mLocationRequested;
    private boolean mGpsFastMode;
    private boolean mUseAmap = false;
    private String mLocationMode = "system";
    private android.view.View mBleStatsRow;
    private android.widget.TextView mTvBleTemp, mTvBleBatt, mTvBlePower;
    private long mBleReconnectAt;
    private com.amap.api.location.AMapLocationClient mAmapClient;
    private boolean mAmapReady;
    private boolean mAmapErrorShown;
    private boolean mForeground;
    private long mSearchStartElapsed;
    private long mLastSearchKick;
    private long mLocationInterval = -1L;
    private String mRideServiceState;
    private int mRouteListVersion = -1;
    private static final int REQ_IMPORT_ROUTES = 2401;
    private static final int REQ_EXPORT_DOC = 2402;
    private android.view.View mRouteListBound;
    private boolean mTiltPivotsReady;
    private boolean mGroupHasRing;
    private float mLastTiltNx;
    private float mLastArcDelta = -1f;
    private float mLastTiltNy;
    private boolean mHideClockG = true;
    private boolean mLastSaveOk;
    private boolean mAlwaysBackground;
    private long mLastGyroNs;
    private final DeviceProfile mDevice = DeviceProfile.detect();
    private final float[] mAccHistory = new float[31];
    private int mAccHistCount;
    private int mAccHistPos;
    private float mAccMedian = 25f;
    private long mLastFixUptime;
    private float mAvgFixInterval;
    private boolean mWarnedLocMode;
    private long mLastFixElapsed;
    private float mLastAccuracy;
    private double mDriftPrevLat, mDriftPrevLng;
    private long mDriftPrevElapsed;
    private boolean mDriftHasPrev;
    private float mLastDriftSpeedKmh;
    private long mLastDriftElapsed;
    private final android.location.GpsStatus.Listener mGpsStatusListener =
            new android.location.GpsStatus.Listener() {
                @Override
                public void onGpsStatusChanged(int event) {
                    if (event != android.location.GpsStatus.GPS_EVENT_SATELLITE_STATUS
                            || mLocationManager == null) {
                        return;
                    }
                    try {
                        android.location.GpsStatus status = mLocationManager.getGpsStatus(null);
                        if (status == null) {
                            return;
                        }
                        int used = 0, visible = 0;
                        float sum = 0f, max = 0f;
                        for (android.location.GpsSatellite sat : status.getSatellites()) {
                            visible++;
                            if (sat.usedInFix()) {
                                used++;
                            }
                            float snr = sat.getSnr();
                            if (snr > 0) {
                                sum += snr;
                                if (snr > max) {
                                    max = snr;
                                }
                            }
                        }
                        mSatUsed = used;
                        mSatVisible = visible;
                        mSatSnrSum = sum;
                        mSatSnrMax = max;
                        if (mDeveloperMode) {
                            updateBadgeLast();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
    private boolean mHasAccel;
    private long mLastGyroMove;
    private boolean mAccStill = true;
    private android.view.View mDevFloat;
    private android.widget.TextView mDevFloatText;
    private android.widget.TextView mDevFloatTitle;
    private String mDevFloatLastText;
    private boolean mHasGyro;
    private boolean mHasPressure;
    private boolean mStill;
    private boolean mAutoPaused;
    private boolean mAutoPauseEnabled = true;
    private boolean mDeveloperMode;
    private boolean mRecording;
    private boolean mHasAltitude;
    private boolean mAltInit;
    private int mSeconds;
    private int mSecondsAtStart;
    private int mSlowStreak;
    private int mMotionStreak;
    private int mStillTicks;
    private int mAccCount;
    private int mAccPos;
    private int mAltCount;
    private int mAltPos;
    private final float[] mAccWindow = new float[ACC_WIN];
    private final float[] mAltSamples = new float[5];
    private float mSpeedKmh;
    private float mDisplaySpeed;
    private float mMaxSpeedKmh;
    private float mTripKm;
    private float mAltitude;
    private float mBaseAltitude;
    private float mBasePressure;
    private float mCurrentPressure;
    private float mSessionMaxSpeed;
    private float mSessionMaxG;
    private float mSessionAltMin;
    private float mSessionAltMax;
    private boolean mSessionHasAltitude;
    private String mSessionVehicle = "";
    private String mModelName = "E300P";
    private long mRecordStartElapsed;
    private long mRecordStartWall;
    private long mLastBackTime;
    private long mRefreshMs = 400L;
    private int mOverSpeedKmh;
    private View mFlashView;
    private android.animation.ValueAnimator mFlashAnim;
    private boolean mFlashOn;
    private long mWeatherFetchedAt;
    private double mWeatherLat;
    private double mWeatherLon;
    private boolean mWeatherRequesting;
    private boolean mTabSync;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        RouteStore.init(this);
        enterFullscreen();

        bindViews();
        addOverSpeedLayer();
        initSensors();
        requestLocation();
        mHandler.postDelayed(mSecondTick, 1000L);
        mSpeedHandler.postDelayed(mSpeedTick, 8L);
        requestHighRefreshRate();
    }

    private TextView text(int... ids) {
        for (int id : ids) {
            View v = findViewById(id);
            if (v instanceof TextView) {
                return (TextView) v;
            }
        }
        return null;
    }

    private View view(int... ids) {
        for (int id : ids) {
            View v = findViewById(id);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private void bindViews() {
        mLandscape = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        mSpeedometer = (SpeedometerView) view(R.id.port_sv_speedometer, R.id.land_sv_speedometer);
        mTvSpeed = text(R.id.port_tv_speed, R.id.land_tv_speed);
        mTvTime = text(R.id.port_tv_time, R.id.land_tv_time);
        mTvMaxSpeed = text(R.id.port_tv_maxspeed, R.id.land_tv_maxspeed);
        mTvMileage = text(R.id.port_tv_mileage, R.id.land_tv_mileage);
        mTvAltitude = text(R.id.port_tv_altitude, R.id.land_tv_altitude);
        mGpsBadge = view(R.id.port_ll_gps, R.id.land_ll_gps);
        mTvGps = text(R.id.port_tv_gps, R.id.land_tv_gps);
        mGpsSignal = (GpsSignalView) view(R.id.port_iv_gps, R.id.land_iv_gps);
        mSpeedGroup = view(R.id.ll_sudu, R.id.land_gauge_wrap);
        setupTilt();
        float camD = getResources().getDisplayMetrics().density;
        if (mSpeedometer != null) {
            mSpeedometer.setCameraDistance(6000f * camD);
        }
        if (mSpeedGroup != null) {
            mSpeedGroup.setCameraDistance(6000f * camD);
        }
        mBleStatsRow = view(R.id.port_ll_ble_stats, R.id.land_ll_ble_stats);
        mTvBleTemp = text(R.id.port_ble_temp, R.id.land_ble_temp);
        mTvBleBatt = text(R.id.port_ble_batt, R.id.land_ble_batt);
        mTvBlePower = text(R.id.port_ble_power, R.id.land_ble_power);
        mTvClock = text(R.id.port_tv_clock, R.id.land_tv_clock);
        mClockGRow = view(R.id.port_clock_grow, R.id.land_clock_grow);
        mHomeGMeter = (com.ninebot.speedometer.view.GMeterView) view(R.id.home_gmeter, R.id.land_home_gmeter);
        mTvMotoBrand = text(R.id.port_tv_moto_brand);
        mTvMotoModel = text(R.id.port_tv_moto_model);
        mTvMotoLand = text(R.id.land_tv_moto_brand);
        mWeatherIcon = (WeatherIconView) view(R.id.port_iv_weatherandtemp);
        mTvWeather = text(R.id.port_tv_weatherandtemp, R.id.land_tv_weatherandtemp);
        applyArcForOrientation();
        restoreWeatherCache();

        String saved = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE)
                .getString("moto_model", "E300P");
        if (saved != null && saved.length() > 0) {
            mModelName = saved;
        }
        applyModel();
        if (mGpsBadge != null) {
            mGpsBadge.setVisibility(View.INVISIBLE);
            mGpsBadge.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    restartLocationSearch();
                }
            });
        }

        // 原版 App 用的是 DIN 系列（classes2.dex 里引用 DIN-Bold/Medium/Regular）
        Typeface bold = loadFont("fonts/DIN-Bold.otf", Typeface.DEFAULT_BOLD);
        Typeface medium = loadFont("fonts/DIN_Medium.otf", Typeface.DEFAULT);
        Typeface regular = loadFont("fonts/DIN_Regular.otf", Typeface.DEFAULT);
        Typeface din = medium;
        setTf(bold, mTvSpeed, mTvTime, mTvMaxSpeed, mTvMileage, mTvAltitude);
        setTf(medium, mTvWeather);
        setTf(regular, text(R.id.port_tv_speed_km, R.id.land_tv_speed_km));
        setTf(regular, mTvMotoBrand, mTvMotoModel, mTvMotoLand);

        // 计时点击效果：按一下轻微缩放再弹回
        if (mTvTime != null) {
            mTvTime.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    v.animate().cancel();
                    v.setScaleX(0.90f);
                    v.setScaleY(0.90f);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                }
            });
        }

        mAcceleratePanel = view(R.id.ll_accelerate_wrap, R.id.ll_accelerate);
        mBar060 = (AccelerateBar) view(R.id.bar_acc_0_60);
        mBar0100 = (AccelerateBar) view(R.id.bar_acc_0_100);
        mBar0400 = (AccelerateBar) view(R.id.bar_acc_0_400);
        if (mBar060 != null) {
            mBar060.setBar(getString(R.string.acc_0_60), 10f, "s");
            mBar060.setValueTypeface(din);
            mBar060.setValue(-1f);
        }
        if (mBar0100 != null) {
            mBar0100.setBar(getString(R.string.acc_0_100), 20f, "s");
            mBar0100.setValueTypeface(din);
            mBar0100.setValue(-1f);
        }
        if (mBar0400 != null) {
            mBar0400.setBar(getString(R.string.acc_0_400), 30f, "s");
            mBar0400.setValueTypeface(din);
            mBar0400.setValue(-1f);
        }

        applySystemBarInsets();
        final com.ninebot.speedometer.view.SwipePager pager =
                (com.ninebot.speedometer.view.SwipePager) view(R.id.pager);
        mRouteView = (com.ninebot.speedometer.view.RouteView) view(R.id.route_view);
        mTvRouteInfo = text(R.id.tv_route_info);
        if (pager != null && pager.getPageCount() > 1) {
            pager.setOnPageChangeListener(new com.ninebot.speedometer.view.SwipePager.OnPageChangeListener() {
                @Override
                public void onPageScrolled(int position, float offset) {
                }

                @Override
                public void onPageSelected(int position) {
                    if (position == 1) {
                        refreshRoutePage();
                    }
                }
            });
            pager.setCurrentPage(0, false);
            refreshRoutePage();
        }
        View routeBack = view(R.id.route_back);
        if (routeBack != null) {
            routeBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    View detail = view(R.id.route_detail);
                    if (detail != null && detail.getVisibility() == View.VISIBLE) {
                        detail.setVisibility(View.GONE);
                        View list = view(R.id.route_list_scroll);
                        if (list != null) {
                            list.setVisibility(View.VISIBLE);
                        }
                        TextView title = text(R.id.route_title);
                        if (title != null) {
                            title.setText("路线");
                        }
                    } else if (pager != null) {
                        pager.setCurrentPage(0, true);
                    }
                }
            });
        }
        View routeImport = view(R.id.route_import);
        if (routeImport != null) {
            routeImport.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    importRoutes();
                }
            });
        }
        View routeExport = view(R.id.route_export);
        if (routeExport != null) {
            routeExport.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    exportRoutes();
                }
            });
        }
        styleLiquidGlassButtons();
        mPlayView = (PlayPauseView) view(R.id.iv_play_pause);
        mPlayLabel = text(R.id.tv_play_label);
        if (mPlayView != null) {
            mPlayView.setPlaying(false);
        }
        if (mPlayLabel != null) {
            mPlayLabel.setText("开始");
        }
        syncPlayUi();
        View stop = view(R.id.port_rl_riding_stop);
        if (stop != null) {
            stop.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!mRecording) {
                        String reason = gpsInstabilityReason();
                        if (reason != null) {
                            UiDialog.confirm(MainActivity.this, "定位尚未稳定",
                                    reason + "\n\n建议等待卫星信号稳定后再开始记录；继续使用可能导致速度、里程和轨迹不准确。",
                                    "等待稳定", "继续使用",
                                    new UiDialog.OnConfirm() {
                                        @Override
                                        public void run() {
                                            startRecordingSession();
                                        }
                                    });
                            return;
                        }
                        startRecordingSession();
                    } else {
                        stopRecordingSession();
                    }
                }
            });
        }
        // 原「地图」按钮已改为「归零」：里程 / 时间 / 极速 清零
        View moto = view(R.id.ll_moto, R.id.port_tv_moto_brand, R.id.port_tv_moto_model,
                R.id.land_tv_moto_brand);
        if (moto != null) {
            moto.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showModelPicker();
                }
            });
        }

        // 原「归零」键改为「路线」：跳到路线页
        View routeBtn = view(R.id.port_iv_map, R.id.land_iv_map);
        if (routeBtn != null) {
            routeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    com.ninebot.speedometer.view.SwipePager p =
                            (com.ninebot.speedometer.view.SwipePager) view(R.id.pager);
                    if (p != null && p.getPageCount() > 1) {
                        p.setCurrentPage(1, true);
                    } else {
                        startActivity(new Intent(MainActivity.this, RouteActivity.class));
                    }
                }
            });
        }
        View setting = view(R.id.port_iv_setting, R.id.land_iv_setting);
        if (setting != null) {
            setting.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                }
            });
        }
    }

    private void setTf(Typeface tf, TextView... tvs) {
        for (TextView t : tvs) {
            if (t != null) {
                t.setTypeface(tf);
            }
        }
    }

    private Typeface loadFont(String path, Typeface fallback) {
        try {
            return Typeface.createFromAsset(getAssets(), path);
        } catch (Throwable t) {
            return fallback;
        }
    }

    // ---------------- 传感器 ----------------

    private void initSensors() {
        try {
            mSensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            if (mSensorManager == null) {
                return;
            }
            mHasAccel = mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
            mHasGyro = mSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null;
            mHasPressure = mSensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE) != null;
        } catch (Throwable ignored) {
            mHasAccel = false;
            mHasGyro = false;
        }
    }

    private void registerSensors() {
        if (mSensorManager == null || mSensorsRegistered) {
            return;
        }
        Sensor acc = mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc != null) {
            mSensorManager.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI);
        }
        Sensor linear = mSensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
        mHasLinear = linear != null;
        if (linear != null) {
            mSensorManager.registerListener(this, linear, SensorManager.SENSOR_DELAY_UI);
        }
        Sensor gyro = mSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (gyro != null) {
            mLastGyroMove = SystemClock.elapsedRealtime();
            mSensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME);
        }
        Sensor pressure = mSensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE);
        if (pressure != null) {
            mSensorManager.registerListener(this, pressure, SensorManager.SENSOR_DELAY_UI);
        }
        mSensorsRegistered = true;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_LINEAR_ACCELERATION) {
            updateG(event.values[0] / 9.80665f, event.values[1] / 9.80665f);
            return;
        }
        if (type == Sensor.TYPE_ACCELEROMETER) {
            float x = event.values[0], y = event.values[1], z = event.values[2];
            float mag = (float) Math.sqrt(x * x + y * y + z * z);
            float gInst = (mag - 9.80665f) / 9.80665f;
            if (gInst > 3.5f) {
                gInst = 3.5f;
            }
            if (gInst < -3.5f) {
                gInst = -3.5f;
            }
            mLiveG += (gInst - mLiveG) * 0.25f;
            // 重力向量低通（倾斜角用）
            mGravX = mGravX * 0.6f + x * 0.4f;
            mGravY = mGravY * 0.6f + y * 0.4f;
            mGravZ = mGravZ * 0.6f + z * 0.4f;
            // 姿态无关的俯仰/横滚角（平放/竖放都连续）
            float pitchNow = (float) Math.atan2(mGravY, mGravZ);
            float rollNow = (float) Math.atan2(-mGravX,
                    (float) Math.sqrt(mGravY * mGravY + mGravZ * mGravZ));
            if (!mBaseReady) {
                // 等重力低通稳定后记录基线（启动/旋转后约 1 秒）
                mBaseCount++;
                if (mBaseCount >= 20) {
                    mBasePitch = pitchNow;
                    mBaseRoll = rollNow;
                    mTiltPitch = 0f;
                    mTiltRoll = 0f;
                    mBaseReady = true;
                }
            } else {
                mAccPitch = wrapPi(pitchNow - mBasePitch);
                mAccRoll = wrapPi(rollNow - mBaseRoll);
            }
            if (!mHasLinear) {
                // 没有线性加速度传感器：用重力估值算线性加速度
                updateG((x - mGravX) / 9.80665f, (y - mGravY) / 9.80665f);
            }
            if (mRecording) {
                float g = Math.abs(mag - 9.80665f) / 9.80665f;
                if (g > mSessionMaxG && g < 4.0f) {
                    mSessionMaxG = g;
                }
            }
            mAccWindow[mAccPos] = mag;
            mAccPos = (mAccPos + 1) % ACC_WIN;
            if (mAccCount < ACC_WIN) {
                mAccCount++;
            }
            if (mAccCount >= ACC_WIN) {
                float mean = 0f;
                for (float v : mAccWindow) {
                    mean += v;
                }
                mean /= ACC_WIN;
                float var = 0f;
                for (float v : mAccWindow) {
                    float d = v - mean;
                    var += d * d;
                }
                var /= ACC_WIN;
                mAccStill = (float) Math.sqrt(var) < ACC_STILL_STD;
            }
        } else if (type == Sensor.TYPE_PRESSURE) {
            onPressureChanged(event.values[0]);
        } else if (type == Sensor.TYPE_GYROSCOPE) {
            float gx = event.values[0], gy = event.values[1], gz = event.values[2];
            if (mLastGyroNs > 0) {
                float dt = (event.timestamp - mLastGyroNs) / 1e9f;
                if (dt > 0f && dt < 0.2f) {
                    mTiltPitch += gx * dt;
                    mTiltRoll += gy * dt;
                }
            }
            mLastGyroNs = event.timestamp;
            // 互补滤波：陀螺仪快跟随 + 重力角慢校正
            mTiltRoll += (mAccRoll - mTiltRoll) * 0.12f;
            mTiltPitch += (mAccPitch - mTiltPitch) * 0.12f;
            float g = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
            if (g > GYRO_MOVE) {
                // 有明显转动，立即解除静止并重置窗口（避免 1 秒延迟）
                mLastGyroMove = SystemClock.elapsedRealtime();
                mAccCount = 0;
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    // ---------------- ColorOS 流体云：媒体会话 ----------------




    // ---------------- 定位 ----------------

    /** 请求设备最高的显示刷新率（120Hz 机型）并把应用帧率往上拉 */
    private void requestHighRefreshRate() {
        try {
            android.view.Display display = getWindowManager().getDefaultDisplay();
            android.view.Display.Mode[] modes = display.getSupportedModes();
            android.view.Display.Mode best = null;
            if (modes != null) {
                for (android.view.Display.Mode m : modes) {
                    if (best == null || m.getRefreshRate() > best.getRefreshRate()) {
                        best = m;
                    }
                }
            }
            if (best != null) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.preferredDisplayModeId = best.getModeId();
                getWindow().setAttributes(lp);
            }
        } catch (Throwable ignored) {
        }
        try {
            Window w = getWindow();
            w.getClass().getMethod("setFrameRate", float.class).invoke(w, 120f);
        } catch (Throwable ignored) {
        }
    }

    /** 初始化高德定位客户端（高精度 + 传感器 + WiFi 辅助，参考摩托邦配置） */
    private boolean initAmapLocation() {
        if (mAmapClient != null) {
            return true;
        }
        try {
            com.amap.api.location.AMapLocationClient.updatePrivacyShow(this, true, true);
            com.amap.api.location.AMapLocationClient.updatePrivacyAgree(this, true);
            mAmapClient = new com.amap.api.location.AMapLocationClient(getApplicationContext());
            com.amap.api.location.AMapLocationClientOption opt =
                    new com.amap.api.location.AMapLocationClientOption();
            opt.setNeedAddress(false);
            opt.setSensorEnable(true);
            opt.setWifiScan(true);
            opt.setOnceLocation(false);
            opt.setOnceLocationLatest(false);
            opt.setLocationCacheEnable(false);
            opt.setMockEnable(false);
            opt.setLocationMode(
                    com.amap.api.location.AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
            opt.setInterval(Math.max(500L, mRefreshMs));
            mAmapClient.setLocationOption(opt);
            mAmapClient.setLocationListener(new com.amap.api.location.AMapLocationListener() {
                @Override
                public void onLocationChanged(com.amap.api.location.AMapLocation am) {
                    handleAmapLocation(am);
                }
            });
            return true;
        } catch (Throwable t) {
            mAmapClient = null;
            return false;
        }
    }

    private void handleAmapLocation(com.amap.api.location.AMapLocation am) {
        if (am == null) {
            return;
        }
        if (am.getErrorCode() != 0) {
            if (!mAmapErrorShown) {
                mAmapErrorShown = true;
                toast("高德定位异常：" + am.getErrorInfo() + "，已切换系统定位");
            }
            mAmapReady = false;
            if (mLocationManager != null) {
                requestSystemProviders(200L);
            }
            return;
        }
        am.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        onLocationChanged(am);
    }

    /** 系统定位请求（高德不可用或出错时兜底） */
    private void requestSystemProviders(long gpsMinMs) {
        if (mLocationManager == null) {
            return;
        }
        try {
            if (mLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                mLocationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                        gpsMinMs, 0f, this, Looper.getMainLooper());
            }
            if (mLocationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                mLocationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,
                        NET_INTERVAL_MS, 0f, this, Looper.getMainLooper());
            }
            java.util.List<String> providers = mLocationManager.getAllProviders();
            if (providers != null && providers.contains("fused")) {
                mLocationManager.requestLocationUpdates("fused",
                        gpsMinMs, 0f, this, Looper.getMainLooper());
            }
            if (providers != null && providers.contains(LocationManager.PASSIVE_PROVIDER)) {
                mLocationManager.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER,
                        0L, 0f, this, Looper.getMainLooper());
            }
        } catch (Throwable ignored) {
        }
    }

    /** 重新触发寻星：清掉并重新请求各 provider，同时注入 AGPS 数据 */
    private void restartLocationSearch() {
        restartLocationSearch(true);
    }

    private void restartLocationSearch(boolean showToast) {
        if ("ninebot".equals(mLocationMode)) {
            if (mLocationManager != null) {
                try {
                    mLocationManager.removeUpdates(this);
                } catch (Throwable ignored) {
                }
            }
            if (mAmapClient != null) {
                try {
                    mAmapClient.stopLocation();
                } catch (Throwable ignored) {
                }
            }
            mAmapReady = false;
            mLocationRequested = true;
            mLocationInterval = mRefreshMs;
            NinebotBleManager.get(this).connectLast();
            if (showToast) {
                toast("九号定位：正在连接车辆蓝牙…");
            }
            return;
        }
        if (mLocationManager != null) {
            try {
                mLocationManager.removeUpdates(this);
            } catch (Throwable ignored) {
            }
            try {
                mLocationManager.sendExtraCommand(LocationManager.GPS_PROVIDER,
                        "force_xtra_injection", null);
                mLocationManager.sendExtraCommand(LocationManager.GPS_PROVIDER,
                        "force_time_injection", null);
            } catch (Throwable ignored) {
            }
        }
        if (mAmapClient != null) {
            try {
                if (mUseAmap) {
                    mAmapClient.stopLocation();
                    mAmapReady = true;
                    mAmapClient.startLocation();
                } else {
                    mAmapClient.stopLocation();
                    mAmapReady = false;
                }
            } catch (Throwable ignored) {
            }
        }
        mLocationRequested = false;
        mLocationInterval = -1L;
        mLastSearchKick = SystemClock.elapsedRealtime();
        mGpsFastMode = true;
        requestLocation();
        if (showToast) {
            toast("正在重新寻星…");
        }
    }

    private void requestLocation() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        } else {
            startLocationUpdates();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) {
            return;
        }
        boolean granted = false;
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_GRANTED) {
                granted = true;
            }
        }
        if (granted) {
            startLocationUpdates();
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    if (checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION")
                            != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{
                                "android.permission.ACCESS_BACKGROUND_LOCATION"}, 1003);
                    }
                } catch (Throwable ignored) {
                }
            }
        } else {
            toast("未授予定位权限，速度/里程无法工作");
        }
    }

    private long getSpeedRefreshMs() {
        // 速度刷新率调节已移除，固定 400ms
        return 400L;
    }

    private void addOverSpeedLayer() {
        if (mFlashView != null) {
            return;
        }
        // 全屏边缘红色光晕（中心透明，不挡数值），挂到 DecorView 顶层并放到最后
        mFlashView = new View(this);
        android.graphics.drawable.GradientDrawable glow =
                new android.graphics.drawable.GradientDrawable();
        glow.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        glow.setColors(new int[]{0x00FF3B30, 0x00FF3B30, 0x66FF3B30});
        glow.setGradientRadius(Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels) * 0.78f);
        glow.setGradientCenter(0.5f, 0.5f);
        mFlashView.setBackground(glow);
        mFlashView.setAlpha(0f);
        mFlashView.setClickable(false);
        mFlashView.setFocusable(false);
        android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
        decor.addView(mFlashView, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** 横竖屏切换（手动 setContentView）后重新贴合闪烁层，保证全屏覆盖 */
    private void refreshOverSpeedLayer() {
        if (mFlashView == null) {
            addOverSpeedLayer();
            return;
        }
        android.graphics.drawable.GradientDrawable glow =
                new android.graphics.drawable.GradientDrawable();
        glow.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        glow.setColors(new int[]{0x00FF3B30, 0x00FF3B30, 0x66FF3B30});
        glow.setGradientRadius(Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels) * 0.78f);
        glow.setGradientCenter(0.5f, 0.5f);
        mFlashView.setBackground(glow);
        android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
        if (mFlashView.getParent() != decor) {
            if (mFlashView.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) mFlashView.getParent()).removeView(mFlashView);
            }
            decor.addView(mFlashView, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            decor.bringChildToFront(mFlashView);
        }
        mFlashView.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void startOverSpeedFlash() {
        if (mFlashView == null) {
            return;
        }
        if (mFlashAnim == null) {
            mFlashAnim = android.animation.ValueAnimator.ofFloat(0.2f, 1f);
            mFlashAnim.setDuration(900L);
            mFlashAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            mFlashAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            mFlashAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            mFlashAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                    if (mFlashView != null) {
                        mFlashView.setAlpha((Float) animation.getAnimatedValue());
                    }
                }
            });
        }
        mFlashAnim.start();
    }

    private void stopOverSpeedFlash() {
        if (mFlashAnim != null) {
            mFlashAnim.cancel();
        }
        if (mFlashView != null) {
            mFlashView.setAlpha(0f);
        }
    }

    /** Android 8+ 有 getSpeedAccuracyMetersPerSecond，没有则返回 -1 */
    private float speedAccuracy(Location loc) {
        try {
            Object v = Location.class.getMethod("getSpeedAccuracyMetersPerSecond").invoke(loc);
            if (v instanceof Float) {
                return (Float) v;
            }
        } catch (Throwable ignored) {
        }
        return -1f;
    }

    private static float wrapPi(float a) {
        while (a > (float) Math.PI) {
            a -= (float) (2.0 * Math.PI);
        }
        while (a < -(float) Math.PI) {
            a += (float) (2.0 * Math.PI);
        }
        return a;
    }

    private static float clampTilt(float v, float limit) {
        return v < -limit ? -limit : (v > limit ? limit : v);
    }

    /** 陀螺仪随动微立体：仪表/速度/计时做轻微 3D 倾斜与视差位移 */
    private void setupTilt() {
        View root = view(R.id.root);
        if (root instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) root).setClipChildren(false);
        }
        View page = view(R.id.page_instrument);
        if (page instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) page).setClipChildren(false);
        }
        if (mSpeedometer == null) {
            return;
        }
        mTiltPivotsReady = false;
        mBaseReady = false;
        mBaseCount = 0;
        mTiltPitch = 0f;
        mTiltRoll = 0f;
        mSpeedometer.post(new Runnable() {
            @Override
            public void run() {
                android.view.ViewParent p = mSpeedometer.getParent();
                mGroupHasRing = false;
                while (p instanceof View) {
                    if (p == mSpeedGroup) {
                        mGroupHasRing = true;
                        break;
                    }
                    p = p.getParent();
                }
                alignTiltPivots();
                mTiltPivotsReady = true;
            }
        });
    }

    /** 让仪表环 / 速度 / 计时共用同一个旋转中心（环心），避免各自绕中心转而互相错位 */
    private void alignTiltPivots() {
        if (mSpeedometer == null) {
            return;
        }
        int[] r = new int[2];
        mSpeedometer.getLocationInWindow(r);
        float cx = r[0] + mSpeedometer.getWidth() / 2f;
        float cy = r[1] + mSpeedometer.getHeight() / 2f;
        applyPivot(mSpeedometer, cx, cy);
        if (mSpeedGroup != null && mSpeedGroup != mSpeedometer) {
            applyPivot(mSpeedGroup, cx, cy);
        }
        if (mTvSpeed != null) {
            applyPivot(mTvSpeed, cx, cy);
        }
        if (mTvTime != null) {
            applyPivot(mTvTime, cx, cy);
        }
    }

    private void applyPivot(View v, float cx, float cy) {
        if (v == null) {
            return;
        }
        int[] l = new int[2];
        v.getLocationInWindow(l);
        v.setPivotX(cx - l[0]);
        v.setPivotY(cy - l[1]);
    }

    /** 参考 E300P 仪表的随动：小角度 3D 倾斜 + 轻微视差，统一枢轴，幅度足够小不会互相穿透 */
    private void applyTiltEffect() {
        if (!mTiltEnabled || mLandscape) {
            if (mTiltApplied) {
                resetTiltEffect();
            }
            return;
        }
        if (!mTiltPivotsReady) {
            return;
        }
        mTiltApplied = true;
        float nx = clampTilt(mTiltRoll / 0.22f, 1f);
        float ny = clampTilt(mTiltPitch / 0.22f, 1f);
        if (Math.abs(nx - mLastTiltNx) < 0.008f && Math.abs(ny - mLastTiltNy) < 0.008f) {
            return;   // 角度没变化就不再提交变换，省渲染
        }
        mLastTiltNx = nx;
        mLastTiltNy = ny;
        float d = getResources().getDisplayMetrics().density;
        float rotX = ny * 6.5f;
        float rotY = nx * 7.5f;
        float tx = nx * 7f * d;
        float ty = -ny * 6f * d;
        float scale = 1f + Math.abs(ny) * 0.012f;
        // 竖屏：环单独转；横屏：land_gauge_wrap 已经包住环和速度，避免双重旋转
        if (mSpeedometer != null && !mGroupHasRing) {
            mSpeedometer.setRotationX(rotX);
            mSpeedometer.setRotationY(rotY);
            mSpeedometer.setTranslationX(tx);
            mSpeedometer.setTranslationY(ty);
            mSpeedometer.setScaleX(scale);
            mSpeedometer.setScaleY(scale);
        }
        if (mSpeedGroup != null) {
            mSpeedGroup.setRotationX(rotX);
            mSpeedGroup.setRotationY(rotY);
            mSpeedGroup.setTranslationX(tx);
            mSpeedGroup.setTranslationY(ty);
            mSpeedGroup.setScaleX(scale);
            mSpeedGroup.setScaleY(scale);
        }
        if (mTvTime != null) {
            mTvTime.setRotationX(rotX * 0.6f);
            mTvTime.setRotationY(rotY * 0.6f);
            mTvTime.setTranslationX(tx * 0.7f);
            mTvTime.setTranslationY(ty * 0.7f);
        }
    }

    private void resetTiltEffect() {
        if (mTiltApplied) {
            mTiltApplied = false;
        }
        mLastTiltNx = 0f;
        mLastTiltNy = 0f;
        if (mSpeedometer != null) {
            mSpeedometer.setRotationX(0f);
            mSpeedometer.setRotationY(0f);
            mSpeedometer.setTranslationX(0f);
            mSpeedometer.setTranslationY(0f);
            mSpeedometer.setScaleX(1f);
            mSpeedometer.setScaleY(1f);
        }
        if (mSpeedGroup != null) {
            mSpeedGroup.setRotationX(0f);
            mSpeedGroup.setRotationY(0f);
            mSpeedGroup.setTranslationX(0f);
            mSpeedGroup.setTranslationY(0f);
            mSpeedGroup.setScaleX(1f);
            mSpeedGroup.setScaleY(1f);
        }
        if (mTvSpeed != null) {
            mTvSpeed.setRotationX(0f);
            mTvSpeed.setRotationY(0f);
            mTvSpeed.setTranslationX(0f);
            mTvSpeed.setTranslationY(0f);
        }
        if (mTvTime != null) {
            mTvTime.setRotationX(0f);
            mTvTime.setRotationY(0f);
            mTvTime.setTranslationX(0f);
            mTvTime.setTranslationY(0f);
        }
    }

    private void updateG(float gx, float gy) {
        if (gx > 3f) {
            gx = 3f;
        } else if (gx < -3f) {
            gx = -3f;
        }
        if (gy > 3f) {
            gy = 3f;
        } else if (gy < -3f) {
            gy = -3f;
        }
        mGx += (gx - mGx) * 0.35f;
        mGy += (gy - mGy) * 0.35f;
        if (mGMeterView != null) {
            mGMeterView.setG(mGx, mGy);
        }
        if (mHomeGMeter != null) {
            mHomeGMeter.setG(mGx, mGy);
        }
    }

    /** 开发者模式：可拖动的 GPS 数据悬浮窗（应用内，不需要系统悬浮窗权限） */
    private void showDevFloat() {
        if (mDevFloat != null) {
            mDevFloat.setVisibility(android.view.View.VISIBLE);
            updateDevFloatText();
            return;
        }
        mDevFloat = getLayoutInflater().inflate(R.layout.dev_float, null);
        mDevFloatTitle = (android.widget.TextView) mDevFloat.findViewById(R.id.dev_float_title);
        mDevFloatText = (android.widget.TextView) mDevFloat.findViewById(R.id.dev_float_text);
        mGMeterView = (com.ninebot.speedometer.view.GMeterView)
                mDevFloat.findViewById(R.id.dev_float_gmeter);
        if (mGMeterView != null) {
            mGMeterView.setG(mGx, mGy);
        }
        final android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
        final float density = getResources().getDisplayMetrics().density;
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
        lp.leftMargin = Math.round(12 * density);
        lp.topMargin = Math.round(56 * density);
        decor.addView(mDevFloat, lp);
        mDevFloat.setOnTouchListener(new android.view.View.OnTouchListener() {
            float downRawX;
            float downRawY;
            int startX;
            int startY;

            @Override
            public boolean onTouch(android.view.View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                        startX = ((android.widget.FrameLayout.LayoutParams) v.getLayoutParams()).leftMargin;
                        startY = ((android.widget.FrameLayout.LayoutParams) v.getLayoutParams()).topMargin;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        android.widget.FrameLayout.LayoutParams p =
                                (android.widget.FrameLayout.LayoutParams) v.getLayoutParams();
                        int maxX = Math.max(0, decor.getWidth() - v.getWidth());
                        int maxY = Math.max(0, decor.getHeight() - v.getHeight());
                        int nx = startX + Math.round(e.getRawX() - downRawX);
                        int ny = startY + Math.round(e.getRawY() - downRawY);
                        p.leftMargin = Math.max(0, Math.min(nx, maxX));
                        p.topMargin = Math.max(0, Math.min(ny, maxY));
                        v.setLayoutParams(p);
                        return true;
                    }
                    default:
                        break;
                }
                return true;
            }
        });
        updateDevFloatText();
    }

    private void hideDevFloat() {
        if (mDevFloat != null) {
            mDevFloat.setVisibility(android.view.View.GONE);
        }
    }

    /** 横竖屏切换后把悬浮窗夹回屏幕内 */
    private void clampDevFloat() {
        if (mDevFloat == null) {
            return;
        }
        mDevFloat.post(new Runnable() {
            @Override
            public void run() {
                android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
                android.widget.FrameLayout.LayoutParams p =
                        (android.widget.FrameLayout.LayoutParams) mDevFloat.getLayoutParams();
                int maxX = Math.max(0, decor.getWidth() - mDevFloat.getWidth());
                int maxY = Math.max(0, decor.getHeight() - mDevFloat.getHeight());
                p.leftMargin = Math.max(0, Math.min(p.leftMargin, maxX));
                p.topMargin = Math.max(0, Math.min(p.topMargin, maxY));
                mDevFloat.setLayoutParams(p);
            }
        });
    }

    private void updateDevFloatText() {
        if (mDevFloatText == null) {
            return;
        }
        if ("ninebot".equals(mLocationMode)) {
            NinebotBleManager ble = NinebotBleManager.get(this);
            if (mDevFloatTitle != null) {
                mDevFloatTitle.setText("开发者 · 九号蓝牙（可滑动日志）");
            }
            StringBuilder sb = new StringBuilder();
            sb.append("状态 ").append(ble.isAuthenticated() ? "已认证"
                    : (ble.isConnected() ? "连接中" : "未连接"));
            if (ble.getSerial() != null) {
                sb.append("  ").append(ble.getSerial());
            }
            int temp = ble.getMotorTempDeciC();
            sb.append('\n').append(String.format(Locale.US,
                    "速度 %.1f km/h  电量 %s  功率 %s  温度 %s",
                    ble.hasFreshSpeed() ? ble.getSpeedKmh() : 0f,
                    ble.getBatteryPct() < 0 ? "--" : ble.getBatteryPct() + "%",
                    ble.getPowerW() == Integer.MIN_VALUE ? "--" : ble.getPowerW() + "W",
                    temp == Integer.MIN_VALUE ? "--"
                            : String.format(Locale.US, "%.1f℃", temp / 10f)));
            sb.append('\n').append("---- 日志 ----").append('\n').append(AppLog.tail(20));
            String text = sb.toString();
            if (!text.equals(mDevFloatLastText)) {
                int sy = mDevFloatText.getScrollY();
                mDevFloatText.setText(text);
                mDevFloatText.scrollTo(0, sy);
                mDevFloatLastText = text;
            }
            return;
        }
        if (mDevFloatTitle != null) {
            mDevFloatTitle.setText("开发者 · GPS");
        }
        mDevFloatLastText = null;
        long age = mLastFixElapsed > 0
                ? SystemClock.elapsedRealtime() - mLastFixElapsed : -1;
        float snrAvg = mSatVisible > 0 ? mSatSnrSum / mSatVisible : 0f;
        String lat = mLastLocation != null
                ? String.format(Locale.US, "%.6f, %.6f",
                mLastLocation.getLatitude(), mLastLocation.getLongitude())
                : "--";
        StringBuilder sb = new StringBuilder();
        sb.append("卫星 ").append(mSatUsed).append('/').append(mSatVisible)
                .append("   SNR ").append(Math.round(snrAvg)).append('/')
                .append(Math.round(mSatSnrMax));
        sb.append('\n').append("坐标 ").append(lat);
        sb.append('\n').append(String.format(Locale.US, "精度 ±%.0fm  间隔 %dms",
                mLastAccuracy, mRefreshMs));
        sb.append('\n').append(String.format(Locale.US, "速度 %.1f km/h  海拔 %s",
                mSpeedKmh, mHasAltitude ? Math.round(mAltitude) + "m" : "--"));
        sb.append('\n').append(String.format(Locale.US, "加速G %+.2f G", mLiveG));
        if (age >= 0) {
            sb.append('\n').append(String.format(Locale.US, "定位 %.0fms 前", (double) age));
        }
        sb.append('\n').append("机型 ").append(mDevice.brand).append(' ').append(mDevice.model);
        sb.append('\n').append(String.format(Locale.US, "阈值 ±%.0fm  实际 %.0fms",
                goodAccuracyThreshold(), mAvgFixInterval));
        sb.append('\n').append("定位模式 ").append(locationModeText());
        mDevFloatText.setText(sb);
    }

    private void recordAccuracy(float acc) {
        if (acc <= 0f) {
            return;
        }
        mAccHistory[mAccHistPos] = acc;
        mAccHistPos = (mAccHistPos + 1) % mAccHistory.length;
        if (mAccHistCount < mAccHistory.length) {
            mAccHistCount++;
        }
        mAccMedian = medianAccuracy();
        long now = SystemClock.elapsedRealtime();
        if (mLastFixUptime > 0) {
            long iv = now - mLastFixUptime;
            if (iv > 100 && iv < 5000) {
                mAvgFixInterval = mAvgFixInterval <= 0f
                        ? iv : mAvgFixInterval * 0.8f + iv * 0.2f;
            }
        }
        mLastFixUptime = now;
    }

    private float medianAccuracy() {
        int n = mAccHistCount;
        if (n == 0) {
            return 25f;
        }
        float[] tmp = new float[n];
        System.arraycopy(mAccHistory, 0, tmp, 0, n);
        java.util.Arrays.sort(tmp);
        return tmp[n / 2];
    }

    /** 机型基准 + 本机近期 GNSS 实际精度自适应，限制在 12~40 米 */
    private float goodAccuracyThreshold() {
        float base = mDevice == null ? 25f : mDevice.baseAccuracyM;
        float adaptive = mAccMedian * 1.6f;
        float t = Math.max(base, adaptive);
        if (t < 12f) {
            t = 12f;
        }
        if (t > 40f) {
            t = 40f;
        }
        return t;
    }

    private int locationAccuracyMode() {
        try {
            return android.provider.Settings.Secure.getInt(getContentResolver(),
                    android.provider.Settings.Secure.LOCATION_MODE, -1);
        } catch (Throwable t) {
            return -1;
        }
    }

    private String locationModeText() {
        switch (locationAccuracyMode()) {
            case 3:
                return "高精度";
            case 2:
                return "省电";
            case 1:
                return "仅设备";
            case 0:
                return "关闭";
            default:
                return "未知";
        }
    }

    private void startLocationUpdates() {
        mRefreshMs = getSpeedRefreshMs();
        mLocationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (mLocationManager == null) {
            toast("本机没有定位服务");
            return;
        }
        int locMode = locationAccuracyMode();
        if (locMode >= 0 && locMode != 3 && !mWarnedLocMode) {
            mWarnedLocMode = true;
            toast("定位模式不是高精度，建议在系统定位设置里开启");
        }
        if ("ninebot".equals(mLocationMode)) {
            if (mAmapClient != null) {
                try {
                    mAmapClient.stopLocation();
                } catch (Throwable ignored) {
                }
            }
            mAmapReady = false;
            mLocationRequested = true;
            mLocationInterval = mRefreshMs;
            NinebotBleManager.get(this).connectLast();
            return;
        }
        try {
            mSearchStartElapsed = SystemClock.elapsedRealtime();
            mGpsFastMode = true;
            // 触发 AGPS XTRA / 时间注入，加快首次定位（部分老机型有效）
            try {
                mLocationManager.sendExtraCommand(LocationManager.GPS_PROVIDER,
                        "force_xtra_injection", null);
                mLocationManager.sendExtraCommand(LocationManager.GPS_PROVIDER,
                        "force_time_injection", null);
            } catch (Throwable ignored) {
            }
            // 尽量从各 provider 的最近缓存里捞一个最新的位置，先让界面有数据
            Location cached = null;
            for (String prov : new String[]{LocationManager.GPS_PROVIDER, "fused",
                    LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                try {
                    Location l = mLocationManager.getLastKnownLocation(prov);
                    if (l != null && (cached == null || l.getTime() > cached.getTime())) {
                        cached = l;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (cached != null) {
                mLastLocation = cached;
                applyGpsAltitude(cached);
            }
            try {
                mLocationManager.addGpsStatusListener(mGpsStatusListener);
            } catch (Throwable ignored) {
            }
            // 优先用高德定位（高精度 + 传感器 + WiFi 辅助）；初始化失败再用系统定位
            mAmapReady = false;
            if (mUseAmap && initAmapLocation()) {
                try {
                    mAmapClient.startLocation();
                    mAmapReady = true;
                } catch (Throwable t) {
                    mAmapReady = false;
                }
            } else if (mAmapClient != null) {
                try {
                    mAmapClient.stopLocation();
                } catch (Throwable ignored) {
                }
            }
            if (!mAmapReady) {
                requestSystemProviders(200L);
            }
            mLocationRequested = true;
            mLocationInterval = mRefreshMs;
            if (!mLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    && !mLocationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                toast("请打开系统定位开关");
            }
        } catch (SecurityException e) {
            toast("定位权限被拒绝");
        } catch (Throwable t) {
            toast("定位初始化失败：" + t.getClass().getSimpleName());
        }
    }

    @Override
    public void onLocationChanged(Location loc) {
        if (loc == null) {
            return;
        }

        boolean accurate = !loc.hasAccuracy() || loc.getAccuracy() <= MAX_ACCURACY_M;
        float acc = loc.hasAccuracy() ? loc.getAccuracy() : 999f;
        // 拒绝模拟定位（摩托邦高德方案同样关闭 mock）
        boolean mock = false;
        try {
            mock = loc.isFromMockProvider();
        } catch (Throwable ignored) {
        }
        if (loc instanceof com.amap.api.location.AMapLocation) {
            try {
                mock = ((com.amap.api.location.AMapLocation) loc).isMock();
            } catch (Throwable ignored) {
            }
        }
        if (mock) {
            return;
        }
        // 自适应门槛：机型基准与本机近期 GNSS 实际精度取较大者
        float goodThreshold = goodAccuracyThreshold();
        String provider = loc.getProvider();
        boolean isGps = LocationManager.GPS_PROVIDER.equals(provider)
                || "fused".equals(provider);
        boolean isNetwork = LocationManager.NETWORK_PROVIDER.equals(provider);
        if (loc instanceof com.amap.api.location.AMapLocation) {
            com.amap.api.location.AMapLocation am =
                    (com.amap.api.location.AMapLocation) loc;
            int lt = am.getLocationType();
            if (lt == com.amap.api.location.AMapLocation.LOCATION_TYPE_GPS) {
                isGps = true;
                isNetwork = false;
            } else if (acc > 0f && acc <= goodThreshold && acc <= 50f) {
                isGps = true;
                isNetwork = false;
            } else {
                isGps = false;
                isNetwork = true;
            }
        }
        if (isGps) {
            recordAccuracy(acc);
        }
        boolean goodFix = isGps && acc <= goodThreshold;
        // 参考摩托邦「高精度」模式：GPS 丢失超过 5 秒时用网络/基站定位兜底（≤100m），
        // 只参与位置/轨迹，不参与测速/里程
        long sinceFix = mLastFixElapsed > 0
                ? SystemClock.elapsedRealtime() - mLastFixElapsed : Long.MAX_VALUE;
        boolean coarseFix = isNetwork && acc <= 100f && sinceFix > 5000L;
        boolean usableFix = goodFix || coarseFix;

        float dist = 0f;
        double dt = 0.0;
        if (mLastLocation != null) {
            dist = mLastLocation.distanceTo(loc);
            long nanos = loc.getElapsedRealtimeNanos() - mLastLocation.getElapsedRealtimeNanos();
            dt = nanos > 0 ? nanos / 1e9 : (loc.getTime() - mLastLocation.getTime()) / 1000.0;
        }
        if (goodFix) {
            long nowMs = SystemClock.elapsedRealtime();
            if (mGpsFastMode) {
                mGpsFastMode = false;
                if (!mAmapReady) {
                    requestSystemProviders(mRefreshMs);
                }
            }
            if (mDriftHasPrev) {
                long dtMs = nowMs - mDriftPrevElapsed;
                if (dtMs >= 300L) {
                    double driftDist = RouteStore.distance(mDriftPrevLat, mDriftPrevLng,
                            loc.getLatitude(), loc.getLongitude());
                    mLastDriftSpeedKmh = (float) (driftDist / (dtMs / 1000.0) * 3.6);
                    mLastDriftElapsed = nowMs;
                }
            }
            mDriftPrevLat = loc.getLatitude();
            mDriftPrevLng = loc.getLongitude();
            mDriftPrevElapsed = nowMs;
            mDriftHasPrev = true;
            mLastLocation = loc;
            mLastFixElapsed = nowMs;
            mLastAccuracy = acc;
        }

        if (goodFix) {
            applyGpsAltitude(loc);
        }

        // ---- 速度 ----
        float rawKmh = 0f;
        if (goodFix) {
            float doppler = loc.hasSpeed() ? Math.abs(loc.getSpeed()) : -1f;
            if (doppler >= 0f) {
                float sAcc = speedAccuracy(loc);
                if (sAcc > mDevice.speedAccReject) {
                    doppler = -1f;          // 多普勒速度误差过大时不用
                }
            }
            float derived = -1f;
            if (dt > 0.2 && dt < 5.0 && dist > 0.3f && dist < MAX_JUMP_METER) {
                derived = (float) (dist / dt);
            }
            float spdMs;
            if (doppler >= 0f && derived >= 0f) {
                // 按机型权重做多普勒 / 位置差分融合
                float dw = mDevice.dopplerWeight;
                spdMs = doppler * dw + derived * (1f - dw);
                if (Math.abs(spdMs - doppler) > 1.5f) {
                    spdMs = doppler;
                }
            } else if (doppler >= 0f) {
                spdMs = doppler;
            } else if (derived >= 0f) {
                spdMs = derived;
            } else {
                spdMs = 0f;
            }
            rawKmh = spdMs * 3.6f;
        }

        // 静止判定：GPS 优先 —— 速度只由 GPS 决定，陀螺仪/加速度计不再触发速度
        // 静止时要连续 2 帧速度 >= 2.5km/h 才起步；移动时要连续 2 帧速度 < 2km/h 才归零
        if (rawKmh >= 2.5f) {
            mMotionStreak++;
            mSlowStreak = 0;
        } else {
            mSlowStreak++;
            mMotionStreak = 0;
        }
        if (mStill) {
            if (mMotionStreak >= 2) {
                mStill = false;
            } else {
                rawKmh = 0f;    // 单帧 GPS 噪声尖峰不显示
            }
        } else {
            if (mSlowStreak >= 2 && rawKmh < 2f) {
                mStill = true;
                rawKmh = 0f;
            }
        }
        if (rawKmh < SPEED_DEAD_ZONE) {
            rawKmh = 0f;
        }

        // 自适应低通：大变化快跟（减少延迟），小变化平滑
        float deltaK = rawKmh - mSpeedKmh;
        float alphaK = Math.abs(deltaK) > 2.5f ? 0.8f : 0.55f;
        mSpeedKmh += deltaK * alphaK;
        if (mSpeedKmh < 0.3f) {
            mSpeedKmh = 0f;
        }
        if (mRecording && mSpeedKmh > mMaxSpeedKmh) {
            mMaxSpeedKmh = mSpeedKmh;
        }
        if (mRecording && mSpeedKmh > mSessionMaxSpeed) {
            mSessionMaxSpeed = mSpeedKmh;
        }

        // ---- 里程 ----
        boolean moving = (mHasGyro || mHasAccel) ? !mStill : (rawKmh > 0f);
        if (moving && mRecording && !mAutoPaused && goodFix
                && dt > 0.2 && dt < 5.0 && dist > 0.8f && dist < MAX_JUMP_METER) {
            mTripKm += dist / 1000f;
        }

        updateBadge(loc, accurate);
        maybeFetchWeather(loc);
        if (mRecording && usableFix) {
            // 移动不到 1 米的抖动点不记录；网络兜底点要求位移更大（3 米）
            List<double[]> pts = RouteStore.getPoints();
            boolean addPoint = pts.isEmpty();
            if (!pts.isEmpty()) {
                double[] last = pts.get(pts.size() - 1);
                double lastD = RouteStore.distance(last[0], last[1],
                        loc.getLatitude(), loc.getLongitude());
                addPoint = lastD > (coarseFix ? 3.0 : 1.0);
            }
            if (addPoint) {
                RouteStore.add(loc.getLatitude(), loc.getLongitude());
            }
        }
        render();
    }

    // ---------------- 海拔融合（GPS + 气压计） ----------------

    /** Android 13+ 的平均海平面高度（MSL），取不到返回 NaN */
    private float getMslAltitude(Location loc) {
        try {
            java.lang.reflect.Method m = Location.class.getMethod("getMslAltitudeMeters");
            Object v = m.invoke(loc);
            if (v instanceof Double) {
                return (float) ((Double) v).doubleValue();
            }
        } catch (Throwable ignored) {
        }
        return Float.NaN;
    }

    /** 垂直精度（米），未知返回 -1 */
    private float getVerticalAccuracy(Location loc) {
        try {
            java.lang.reflect.Method m = Location.class.getMethod("getVerticalAccuracyMeters");
            Object v = m.invoke(loc);
            if (v instanceof Float) {
                return ((Float) v).floatValue();
            }
        } catch (Throwable ignored) {
        }
        return -1f;
    }

    /** GPS 海拔：优先 MSL，其次椭球高；5 点滑动平均去抖；有气压计时只做缓慢基准校准 */
    private void applyGpsAltitude(Location loc) {
        float alt = Float.NaN;
        float msl = getMslAltitude(loc);
        if (!Float.isNaN(msl)) {
            alt = msl;
        } else if (loc.hasAltitude()) {
            alt = (float) loc.getAltitude();
        }
        if (Float.isNaN(alt)) {
            return;
        }
        float vAcc = getVerticalAccuracy(loc);
        if (vAcc > 25f) {
            return;                       // 垂直误差过大，直接丢弃
        }

        mAltSamples[mAltPos] = alt;
        mAltPos = (mAltPos + 1) % mAltSamples.length;
        if (mAltCount < mAltSamples.length) {
            mAltCount++;
        }
        float sum = 0f;
        for (int i = 0; i < mAltCount; i++) {
            sum += mAltSamples[i];
        }
        float gpsAlt = sum / mAltCount;

        if (!mAltInit) {
            mBaseAltitude = gpsAlt;
            mBasePressure = mCurrentPressure;
            mAltitude = gpsAlt;
            mAltInit = true;
            mHasAltitude = true;
            return;
        }

        if (mHasPressure && mBasePressure > 0f && mCurrentPressure > 0f) {
            // 气压计主导，GPS 只做缓慢基准校准（避免被 GPS 噪声带跑）
            mBaseAltitude += (gpsAlt - mBaseAltitude) * 0.08f;
            mBasePressure += (mCurrentPressure - mBasePressure) * 0.08f;
        } else {
            // 没有气压计：退化为 GPS 低通
            mAltitude += (gpsAlt - mAltitude) * 0.3f;
        }
        mHasAltitude = true;
    }

    /** 气压高度：相对基准压力换算，短时间内的变化量比 GPS 准一个数量级 */
    private void onPressureChanged(float hPa) {
        mCurrentPressure = hPa;
        if (!mHasPressure || !mAltInit) {
            return;
        }
        if (mBasePressure <= 0f) {
            mBasePressure = hPa;
            return;
        }
        float delta = SensorManager.getAltitude(mBasePressure, hPa);   // 相对基准的高度差
        float alt = mBaseAltitude + delta;
        mAltitude += (alt - mAltitude) * 0.15f;
        mHasAltitude = true;
    }

    private Location mLastFix;
    private boolean mLastAccurate = true;

    private void updateBadgeLast() {
        if (mLastFix != null) {
            updateBadge(mLastFix, mLastAccurate);
        }
    }

    private void updateBadge(Location loc, boolean accurate) {
        mLastFix = loc;
        mLastAccurate = accurate;
        if (mGpsBadge != null) {
            mGpsBadge.setVisibility(View.VISIBLE);
        }
        // 信号等级：按定位精度换算成 0~4 格
        int level = 0;
        if (loc.hasAccuracy()) {
            float acc = loc.getAccuracy();
            if (acc <= 10f) {
                level = 4;
            } else if (acc <= 20f) {
                level = 3;
            } else if (acc <= 40f) {
                level = 2;
            } else {
                level = 1;
            }
        }
        if (mGpsSignal != null) {
            mGpsSignal.setLevel(level);
        }

        if (mTvGps != null) {
            StringBuilder sb = new StringBuilder("GPS");
            if (loc.hasAccuracy()) {
                sb.append(" ±").append(Math.round(loc.getAccuracy())).append("m");
            }
            sb.append(" · ");
            if (!mRecording) {
                sb.append("待开始");
            } else if (mAutoPaused) {
                sb.append("自动暂停");
            } else if (!accurate) {
                sb.append("信号弱");
            } else if (mSpeedKmh <= 0.5f) {
                sb.append("静止");
            } else {
                sb.append("运动中");
            }
            if (mDeveloperMode) {
                updateDevFloatText();
            }
            mTvGps.setText(sb.toString());
        }
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(String provider) {
        if (LocationManager.GPS_PROVIDER.equals(provider)) {
            restartLocationSearch(false);
        }
    }

    @Override
    public void onProviderDisabled(String provider) {
        if (LocationManager.GPS_PROVIDER.equals(provider) && mGpsBadge != null) {
            mGpsBadge.setVisibility(View.INVISIBLE);
        }
    }

    // ---------------- 界面 ----------------

    private void updateBleStatsVisibility() {
        if (mBleStatsRow != null) {
            mBleStatsRow.setVisibility("ninebot".equals(mLocationMode)
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void updateBleStatsValues() {
        if (mBleStatsRow == null || mBleStatsRow.getVisibility() != View.VISIBLE) {
            return;
        }
        NinebotBleManager ble = NinebotBleManager.get(this);
        int temp = ble.getMotorTempDeciC();
        if (mTvBleTemp != null) {
            mTvBleTemp.setText(temp == Integer.MIN_VALUE
                    ? "--" : String.format(Locale.US, "%.0f°C", temp / 10f));
        }
        int batt = ble.getBatteryPct();
        if (mTvBleBatt != null) {
            mTvBleBatt.setText(batt < 0 ? "--" : batt + "%");
        }
        int pw = ble.getPowerW();
        if (mTvBlePower != null) {
            mTvBlePower.setText(pw == Integer.MIN_VALUE ? "--" : pw + "W");
        }
    }

    private void updateTime() {
        if (mTvTime != null) {
            mTvTime.setText(String.format(Locale.US, "%02d:%02d:%02d",
                    mSeconds / 3600, (mSeconds / 60) % 60, mSeconds % 60));
        }
    }

    private void render() {
        if (mSpeedometer != null) {
            mSpeedometer.setDelta(mDisplaySpeed);
        }
        if (mTvSpeed != null) {
            mTvSpeed.setText(String.valueOf(Math.round(mDisplaySpeed)));
        }
        if (mTvMaxSpeed != null) {
            mTvMaxSpeed.setText(String.valueOf(Math.round(mMaxSpeedKmh)));
        }
        if (mTvMileage != null) {
            mTvMileage.setText(String.format(Locale.US, "%.1f", mTripKm));
        }
        if (mTvAltitude != null) {
            mTvAltitude.setText(mHasAltitude ? String.valueOf(Math.round(mAltitude)) : "--");
        }
        if (mRecording && mHasAltitude) {
            if (!mSessionHasAltitude) {
                mSessionHasAltitude = true;
                mSessionAltMin = mAltitude;
                mSessionAltMax = mAltitude;
            } else {
                if (mAltitude < mSessionAltMin) {
                    mSessionAltMin = mAltitude;
                }
                if (mAltitude > mSessionAltMax) {
                    mSessionAltMax = mAltitude;
                }
            }
        }
    }

    /** 归零：里程、计时、极速清零（海拔是实时值，不动） */
    private void resetTrip() {
        mTripKm = 0f;
        mMaxSpeedKmh = 0f;
        mSpeedKmh = 0f;
        mSeconds = 0;
        mSlowStreak = 0;
        updateAccelerate(-1f, -1f, -1f);
        updateTime();
        render();
        toast("已归零");
    }

    /** 开关按钮与文字同步 */
    private void syncPlayUi() {
        if (mPlayView != null) {
            mPlayView.setPlaying(mRecording);
            mPlayView.setColor(mRecording ? 0xFFFFCE00 : 0xFFC3C3C3);
        }
        if (mPlayLabel != null) {
            mPlayLabel.setText(mRecording ? "停止记录" : "开始");
        }
    }

    /** 外部数据源入口，单位 km/h */
    public void onSpeed(float kmh) {
        mSpeedKmh = kmh;
        if (kmh > mMaxSpeedKmh) {
            mMaxSpeedKmh = kmh;
        }
        render();
    }

    /** 加速成绩：0-60 km/h 秒、0-100 km/h 秒、0-400m 秒；负数表示无成绩 */
    public void updateAccelerate(float t60, float t100, float t400) {
        if (mBar060 != null) {
            mBar060.setValue(t60);
        }
        if (mBar0100 != null) {
            mBar0100.setValue(t100);
        }
        if (mBar0400 != null) {
            mBar0400.setValue(t400);
        }
    }

    /** 从设置页读取开关（每次回到前台都重新读） */
    private void applySettings() {
        SharedPreferences p = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
        mAutoPauseEnabled = p.getBoolean(SettingsActivity.KEY_AUTO_PAUSE, true);
        mOverSpeedKmh = p.getInt(SettingsActivity.KEY_OVERSPEED, 0);
        mTiltEnabled = p.getBoolean(SettingsActivity.KEY_TILT, false);
        mHideClockG = p.getBoolean(SettingsActivity.KEY_HIDE_CLOCK_G, true);
        mAlwaysBackground = p.getBoolean("always_background", false);
        String locMode = p.getString(SettingsActivity.KEY_LOCATION_MODE, null);
        if (locMode == null) {
            locMode = p.contains("location_use_amap")
                    ? (p.getBoolean("location_use_amap", false) ? "amap" : "system")
                    : "system";
        }
        if (!locMode.equals(mLocationMode)) {
            AppLog.add("MODE", "定位方式切换 -> " + locMode);
            mLocationMode = locMode;
            mUseAmap = "amap".equals(locMode);
            mAmapErrorShown = false;
            if (!"amap".equals(locMode) && mAmapClient != null) {
                try {
                    mAmapClient.stopLocation();
                } catch (Throwable ignored) {
                }
                mAmapReady = false;
            }
            restartLocationSearch(false);
        }
        updateBleStatsVisibility();
        if (mClockGRow != null) {
            mClockGRow.setVisibility(mHideClockG ? View.GONE : View.VISIBLE);
        }
        if (!mRecording) {
            if (mAlwaysBackground) {
                startRideService("bg");
            } else {
                stopRideService();
            }
        }
        mDeveloperMode = p.getBoolean(SettingsActivity.KEY_DEVELOPER, false);
        if (mTvGps != null) {
            mTvGps.setVisibility(mDeveloperMode ? View.VISIBLE : View.GONE);
        }
        if (mDeveloperMode) {
            showDevFloat();
        } else {
            hideDevFloat();
        }
        boolean keepOn = p.getBoolean(SettingsActivity.KEY_KEEP_ON, true);
        if (keepOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /**
     * 各机型挖孔 / 灵动岛 / 刘海安全区适配：
     * 取「系统栏 insets」和「DisplayCutout 安全区」两者的较大值，作为根布局的内边距，
     * 替换掉原来写死的 paddingTop/paddingBottom。
     */
    private void applySystemBarInsets() {
        final View root = findViewById(R.id.root);
        if (root == null) {
            return;
        }
        final float density = getResources().getDisplayMetrics().density;
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View v,
                                                               android.view.WindowInsets insets) {
                int top = insets.getSystemWindowInsetTop();
                int bottom = insets.getSystemWindowInsetBottom();

                // 挖孔/灵动岛：DisplayCutout.getSafeInsetTop/Bottom（API 28+，反射兼容）
                try {
                    Object dc = insets.getClass().getMethod("getDisplayCutout").invoke(insets);
                    if (dc != null) {
                        int cutTop = (Integer) dc.getClass()
                                .getMethod("getSafeInsetTop").invoke(dc);
                        int cutBottom = (Integer) dc.getClass()
                                .getMethod("getSafeInsetBottom").invoke(dc);
                        top = Math.max(top, cutTop);
                        bottom = Math.max(bottom, cutBottom);
                    }
                } catch (Throwable ignored) {
                }

                int base = Math.round(6f * density);
                v.setPadding(v.getPaddingLeft(), top + base, v.getPaddingRight(), bottom + base);
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    /** 横屏用 270° 开口弧，竖屏整圈 */
    private void applyArcForOrientation() {
        if (mSpeedometer == null) {
            return;
        }
        boolean land = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        mSpeedometer.setArc(land ? 135f : -90f, land ? 270f : 360f);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // 声明了 configChanges，旋转时不会重建，这里手动换布局并重新绑定
        setContentView(R.layout.activity_main);
        bindViews();
        applySettings();
        refreshRoutePage();
        applyArcForOrientation();
        refreshOverSpeedLayer();
        clampDevFloat();
        requestHighRefreshRate();
        render();
        updateTime();
    }

    private void exportRoutes() {
        RouteStore.init(this);
        String json = RouteStore.exportJson();
        String name = "ninebot_routes.json";
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put("_display_name", name);
                cv.put("mime_type", "application/json");
                cv.put("relative_path", "Download/");
                android.net.Uri uri = getContentResolver().insert(
                        android.net.Uri.parse("content://media/external/downloads"), cv);
                if (uri != null) {
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                    os.write(json.getBytes("UTF-8"));
                    os.close();
                    toast("已导出到 Download/" + name);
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
            toast("导出失败");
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
            toast("打开文件选择器失败");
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
                refreshRoutePage();
                toast(added > 0 ? ("已导入 " + added + " 条骑行记录") : "没有可导入的新记录");
            } catch (Throwable t) {
                toast("导入失败：文件格式不对");
            }
        } else if (requestCode == REQ_EXPORT_DOC) {
            try {
                java.io.OutputStream os = getContentResolver().openOutputStream(data.getData());
                os.write(RouteStore.exportJson().getBytes("UTF-8"));
                os.close();
                toast("已导出骑行记录");
            } catch (Throwable t) {
                toast("导出失败");
            }
        }
    }

    // ---------------- 车型选择 ----------------

    private void showModelPicker() {
        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_model_picker);
        dialog.setCanceledOnTouchOutside(true);

        final android.widget.LinearLayout grid =
                (android.widget.LinearLayout) dialog.findViewById(R.id.model_grid);
        final android.widget.TextView[] tabs = new android.widget.TextView[]{
                (android.widget.TextView) dialog.findViewById(R.id.brand_tab_ninebot),
                (android.widget.TextView) dialog.findViewById(R.id.brand_tab_niu),
                (android.widget.TextView) dialog.findViewById(R.id.brand_tab_zeeho)};
        for (int b = 0; b < tabs.length; b++) {
            final int brand = b;
            tabs[b].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    renderBrandModels(dialog, grid, tabs, brand);
                }
            });
        }
        renderBrandModels(dialog, grid, tabs, brandIndexOfModel(mModelName));

        dialog.show();
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                    android.graphics.Color.TRANSPARENT));
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
            lp.gravity = android.view.Gravity.BOTTOM;
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            int h = Math.round(getResources().getDisplayMetrics().heightPixels * 0.78f);
            w.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, h);
        }
    }

    private int brandIndexOfModel(String model) {
        for (int i = 0; i < MODELS.length; i++) {
            if (MODELS[i].equals(model)) {
                if (i < 12) return 2;
                if (i < 26) return 1;
                return 0;
            }
        }
        return 0;
    }

    private String nineLabel(int i) {
        for (int g = 2; g < MODEL_GROUP_END.length; g++) {
            if (i < MODEL_GROUP_END[g]) return MODEL_GROUPS[g];
        }
        return "其他";
    }

    private String niuLabel(String model) {
        if (model.startsWith("GOVA")) return "GOVA";
        char c = model.charAt(0);
        if (c == 'N') return "N 系列";
        if (c == 'M') return "M 系列";
        if (c == 'U') return "U 系列";
        if (c == 'R') return "R 系列";
        return "其他";
    }

    private String zeehoLabel(String model) {
        return model.startsWith("MO") ? "MO 系列" : "AE 系列";
    }

    private void renderBrandModels(final android.app.Dialog dialog,
                                   final android.widget.LinearLayout grid,
                                   final android.widget.TextView[] tabs, int brand) {
        grid.removeAllViews();
        for (int t = 0; t < tabs.length; t++) {
            boolean sel = t == brand;
            tabs[t].setBackgroundResource(sel ? R.drawable.bg_brand_tab_sel : 0);
            tabs[t].setTextColor(sel ? 0xFFFFFFFF : 0xFF666666);
        }
        int start;
        int end;
        if (brand == 0) {
            start = 26;
            end = MODELS.length;
        } else if (brand == 1) {
            start = 12;
            end = 26;
        } else {
            start = 0;
            end = 12;
        }

        final float d = getResources().getDisplayMetrics().density;
        java.util.LinkedHashMap<String, java.util.List<Integer>> groups =
                new java.util.LinkedHashMap<>();
        for (int i = start; i < end; i++) {
            String label = brand == 0 ? nineLabel(i)
                    : (brand == 1 ? niuLabel(MODELS[i]) : zeehoLabel(MODELS[i]));
            java.util.List<Integer> bucket = groups.get(label);
            if (bucket == null) {
                bucket = new java.util.ArrayList<>();
                groups.put(label, bucket);
            }
            bucket.add(i);
        }

        for (java.util.Map.Entry<String, java.util.List<Integer>> e : groups.entrySet()) {
            android.widget.TextView header = new android.widget.TextView(this);
            header.setText(e.getKey());
            header.setTextColor(0xFF888888);
            header.setTextSize(14f);
            android.widget.LinearLayout.LayoutParams hp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            hp.topMargin = Math.round(14 * d);
            hp.bottomMargin = Math.round(8 * d);
            grid.addView(header, hp);

            for (final int idx : e.getValue()) {
                final String model = MODELS[idx];
                boolean sel = model.equals(mModelName);
                View card = getLayoutInflater().inflate(R.layout.item_model_card, grid, false);
                android.widget.LinearLayout.LayoutParams cp =
                        new android.widget.LinearLayout.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.bottomMargin = Math.round(12 * d);
                card.setLayoutParams(cp);
                android.widget.TextView name =
                        (android.widget.TextView) card.findViewById(R.id.model_name);
                android.widget.TextView series =
                        (android.widget.TextView) card.findViewById(R.id.model_series);
                android.widget.ImageView icon =
                        (android.widget.ImageView) card.findViewById(R.id.model_icon);
                name.setText(model);
                series.setText(sel ? "当前使用" : e.getKey());
                card.setBackgroundResource(sel ? R.drawable.bg_model_card_sel
                        : R.drawable.bg_model_card);
                name.setTextColor(sel ? 0xFF111111 : 0xFF222222);
                series.setTextColor(sel ? 0xFF111111 : 0xFF888888);
                icon.setImageResource(MODEL_IMAGES[idx]);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mModelName = model;
                        applyModel();
                        getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE)
                                .edit().putString("moto_model", mModelName).apply();
                        dialog.dismiss();
                    }
                });
                grid.addView(card);
            }
        }
    }


    private void applyModel() {
        if (mTvMotoModel != null) {
            mTvMotoModel.setText(mModelName);
        }
        if (mTvMotoBrand != null) {
            mTvMotoBrand.setText("九号");
        }
        if (mTvMotoLand != null) {
            mTvMotoLand.setText("九号 " + mModelName);
        }
    }

    // ---------------- 天气（Open-Meteo，无需 Key） ----------------

    private void restoreWeatherCache() {
        SharedPreferences p = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
        long t = p.getLong("weather_time", 0L);
        if (t > 0L) {
            applyWeather(p.getFloat("weather_temp", 0f), p.getInt("weather_code", 0), false);
        }
    }

    /** 首次定位后拉一次；之后 10 分钟或移动超过 5km 再拉 */
    private void maybeFetchWeather(final Location loc) {
        if (loc == null) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean stale = mWeatherFetchedAt == 0L || now - mWeatherFetchedAt > 10 * 60 * 1000L;
        if (!stale && !Double.isNaN(mWeatherLat)) {
            float[] dist = new float[1];
            Location.distanceBetween(mWeatherLat, mWeatherLon,
                    loc.getLatitude(), loc.getLongitude(), dist);
            if (dist[0] < 5000f) {
                return;
            }
        }
        if (mWeatherRequesting) {
            return;
        }
        mWeatherRequesting = true;
        mWeatherFetchedAt = now;
        mWeatherLat = loc.getLatitude();
        mWeatherLon = loc.getLongitude();
        WeatherClient.fetch(mWeatherLat, mWeatherLon, new WeatherClient.Callback() {
            @Override
            public void onWeather(float tempC, int weatherCode) {
                mWeatherRequesting = false;
                applyWeather(tempC, weatherCode, true);
            }

            @Override
            public void onError(String reason) {
                mWeatherRequesting = false;
                // 失败不要把时间戳顶死，2 分钟后再试
                mWeatherFetchedAt = System.currentTimeMillis() - 8 * 60 * 1000L;
            }
        });
    }

    private void applyWeather(float tempC, int weatherCode, boolean cache) {
        int type = WeatherIconView.fromWmoCode(weatherCode);
        if (mWeatherIcon != null) {
            mWeatherIcon.setWeatherType(type);
        }
        if (mTvWeather != null) {
            mTvWeather.setText(Math.round(tempC) + "\u00B0");
        }
        if (cache) {
            getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE).edit()
                    .putFloat("weather_temp", tempC)
                    .putInt("weather_code", weatherCode)
                    .putLong("weather_time", System.currentTimeMillis())
                    .apply();
        }
    }

    private void refreshRoutePage() {
        int ver = RouteStore.getVersion();
        android.widget.LinearLayout list = (android.widget.LinearLayout) view(R.id.route_list);
        // 横竖屏切换会重新 setContentView，view 实例变了就必须重建，不能只靠版本号
        if (ver == mRouteListVersion && list != null && list == mRouteListBound) {
            return;
        }
        mRouteListVersion = ver;
        mRouteListBound = list;
        if (list == null) {
            return;
        }
        list.removeAllViews();
        java.util.List<RouteStore.Route> routes = RouteStore.getRoutes();
        if (mTvRouteInfo != null) {
            mTvRouteInfo.setVisibility(routes.isEmpty() ? View.VISIBLE : View.GONE);
        }
        final float d = getResources().getDisplayMetrics().density;
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.US);
        for (int i = 0; i < routes.size(); i++) {
            final int index = i;
            final RouteStore.Route r = routes.get(i);
            View item = getLayoutInflater().inflate(R.layout.item_route, list, false);
            ((TextView) item.findViewById(R.id.tv_item_time)).setText(sdf.format(new java.util.Date(r.startTime)));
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
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(12 * d);
            item.setLayoutParams(lp);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, RouteMapActivity.class)
                            .putExtra("route_index", index));
                }
            });
            item.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    UiDialog.confirm(MainActivity.this, "删除路线",
                            "确定删除这条路线吗？删除后无法恢复。", "取消", "删除",
                            new UiDialog.OnConfirm() {
                                @Override
                                public void run() {
                                    RouteStore.remove(index);
                                    refreshRoutePage();
                                }
                            });
                    return true;
                }
            });
            list.addView(item);
        }
    }

    private String formatDuration(long sec) {
        return String.format(Locale.US, "%02d:%02d:%02d",
                sec / 3600, (sec / 60) % 60, sec % 60);
    }

    // ---------------- 液态玻璃底栏的真实背景模糊 ----------------

    private long mLastBackdropAt;

    /**
     * 截取底栏所在区域的界面内容 → 缩小 4 倍 → 盒式模糊（3 遍近似高斯）→
     * 回传给 LiquidGlassTabBar 做折射绘制。1 秒最多刷新一次。
     * 底栏下面若是纯色背景，模糊后仍是纯色，这是正常现象。
     */
    /** 开源库 LiquidGlassView 自己负责 backdrop 捕获，这里不再需要截图 */
    // ---------------- 全屏适配 ----------------

    /** 隐藏状态栏/导航栏并适配刘海屏，尽量覆盖各版本 ROM */
    private void enterFullscreen() {
        Window w = getWindow();
        // 1) 刘海屏：允许内容延伸到挖孔/刘海区域
        try {
            WindowManager.LayoutParams lp = w.getAttributes();
            java.lang.reflect.Field f = lp.getClass().getField("layoutInDisplayCutoutMode");
            f.setInt(lp, 1);                 // SHORT_EDGES
            w.setAttributes(lp);
        } catch (Throwable ignored) {
        }
        // 2) Android 11+ 的新 API（反射，避免编译期依赖 API 30）
        try {
            Class<?> cls = Class.forName("android.view.WindowInsetsController");
            Window.class.getMethod("setDecorFitsSystemWindows", boolean.class).invoke(w, false);
            Object c = Window.class.getMethod("getInsetsController").invoke(w);
            if (c != null) {
                cls.getMethod("hide", int.class).invoke(c, 0x1 | 0x2);   // statusBars|navigationBars
                cls.getMethod("setSystemBarsBehavior", int.class).invoke(c, 2);
            }
        } catch (Throwable ignored) {
        }
        // 3) 老版本兜底（API 16+ 都可用）
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enterFullscreen();       // 下拉通知栏/切后台回来后恢复全屏
        }
    }

    /** 定位稳定性检查：返回不稳定原因；稳定时返回 null */
    private String gpsInstabilityReason() {
        long now = SystemClock.elapsedRealtime();
        if (mLastFixElapsed <= 0) {
            return "还没有收到卫星定位信号";
        }
        long age = now - mLastFixElapsed;
        if (age > 3000L) {
            return "卫星定位已 " + (age / 1000) + " 秒没有更新";
        }
        if (mLastAccuracy > goodAccuracyThreshold()) {
            return String.format(Locale.US, "当前定位精度 ±%.0fm，信号偏弱", mLastAccuracy);
        }
        if (mSatVisible > 0 && mSatUsed < 4) {
            return "可用卫星 " + mSatUsed + " 颗（至少需要 4 颗）";
        }
        if (mLastDriftElapsed > 0 && now - mLastDriftElapsed < 8000L
                && mLastDriftSpeedKmh > 180f) {
            return String.format(Locale.US, "GPS 漂移过大（等效 %.0f km/h 的位置跳动）",
                    mLastDriftSpeedKmh);
        }
        return null;
    }

    private void startRecordingSession() {
        mRecording = true;
        mSecondsAtStart = mSeconds;
        mRecordStartElapsed = SystemClock.elapsedRealtime();
        mRecordStartWall = System.currentTimeMillis();
        mSessionMaxSpeed = 0f;
        mSessionMaxG = 0f;
        mSessionHasAltitude = false;
        mSessionVehicle = "九号 " + (mModelName == null ? "" : mModelName);
        RouteStore.startNewSession();
        startRideService("recording");
        syncPlayUi();
        toast("开始记录");
        updateBadgeLast();
    }

    private void stopRecordingSession() {
        mRecording = false;
        if (mAlwaysBackground) {
            startRideService("bg");
        } else {
            stopRideService();
        }
        mLastSaveOk = RouteStore.finishSession(mRecordStartWall, mSeconds,
                mSessionMaxSpeed, mSessionMaxG,
                mSessionAltMin, mSessionAltMax, mSessionHasAltitude,
                mSessionVehicle) != null;
        refreshRoutePage();
        // 记录结束：主界面会话数据清零（时间 / 极速 / 里程 / 海拔 / 会话统计）
        mSeconds = 0;
        mSecondsAtStart = 0;
        mRecordStartElapsed = 0;
        mMaxSpeedKmh = 0f;
        mTripKm = 0f;
        mSessionMaxSpeed = 0f;
        mSessionMaxG = 0f;
        mSessionHasAltitude = false;
        mAutoPaused = false;
        mStillTicks = 0;
        mHasAltitude = false;
        mAltitude = 0f;
        mBaseAltitude = 0f;
        mAltInit = false;
        updateTime();
        render();
        syncPlayUi();
        toast(mLastSaveOk ? "已停止记录 · 已保存路线" : "已停止记录 · 无定位未保存");
        updateBadgeLast();
    }

    private void startRideService() {
        startRideService("recording");
    }

    private void startRideService(String state) {
        if (state == null) {
            state = "recording";
        }
        if (state.equals(mRideServiceState)) {
            return;
        }
        try {
            Intent intent = new Intent(this, RideService.class);
            intent.putExtra(RideService.EXTRA_STATE, state);
            if (Build.VERSION.SDK_INT >= 26) {
                // API 26+ 前台启动；android.jar 是 23，走反射
                android.content.Context.class
                        .getMethod("startForegroundService", Intent.class)
                        .invoke(this, intent);
            } else {
                startService(intent);
            }
            mRideServiceState = state;
        } catch (Throwable ignored) {
        }
    }

    private void stopRideService() {
        try {
            stopService(new Intent(this, RideService.class));
        } catch (Throwable ignored) {
        }
        mRideServiceState = null;
    }

    /** 底栏只留图标：隐藏文字 + 图标放大居中（库没有公开开关，反射改内部 TabHolder） */
    private void applyIconOnlyTabs(com.example.liquidglass.LiquidGlassTabBar bar) {
        try {
            java.lang.reflect.Field f = com.example.liquidglass.LiquidGlassTabBar.class
                    .getDeclaredField("tabs");
            f.setAccessible(true);
            java.util.List<?> holders = (java.util.List<?>) f.get(bar);
            if (holders == null) {
                return;
            }
            int px = Math.round(26f * getResources().getDisplayMetrics().density);
            for (Object h : holders) {
                android.widget.TextView label = (android.widget.TextView)
                        h.getClass().getMethod("getLabel").invoke(h);
                android.widget.ImageView icon = (android.widget.ImageView)
                        h.getClass().getMethod("getIcon").invoke(h);
                android.view.View root = (android.view.View)
                        h.getClass().getMethod("getRoot").invoke(h);
                if (label != null) {
                    label.setVisibility(android.view.View.GONE);
                }
                if (root instanceof android.widget.LinearLayout) {
                    ((android.widget.LinearLayout) root).setGravity(android.view.Gravity.CENTER);
                }
                if (icon != null) {
                    android.view.ViewGroup.LayoutParams lp = icon.getLayoutParams();
                    if (lp != null) {
                        lp.width = px;
                        lp.height = px;
                        if (lp instanceof android.widget.LinearLayout.LayoutParams) {
                            ((android.widget.LinearLayout.LayoutParams) lp).topMargin = 0;
                            ((android.widget.LinearLayout.LayoutParams) lp).bottomMargin = 0;
                        }
                        icon.setLayoutParams(lp);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }



    /** 三个圆形按钮与底栏用同一套库材质参数 */
    private void styleLiquidGlassButtons() {
        int[] ids = {R.id.port_rl_riding_stop, R.id.port_iv_map, R.id.port_iv_setting,
                R.id.land_iv_map, R.id.land_iv_setting};
        for (int id : ids) {
            View v = findViewById(id);
            if (v instanceof com.example.liquidglass.LiquidGlassView) {
                com.example.liquidglass.LiquidGlassView g =
                        (com.example.liquidglass.LiquidGlassView) v;
                g.setCornerRadius(999f * getResources().getDisplayMetrics().density);
                g.setEnableDynamicBackground(true);
                g.setEnableChromaticDispersion(true);
                g.setEnableChromaticAberration(true);
                g.setEnableEdgeHighlight(true);
            }
        }
    }


    /** 返回键：路线详情 -> 路线列表 -> 主界面；主界面双击返回才退出 */
    @Override
    public void onBackPressed() {
        View detail = view(R.id.route_detail);
        if (detail != null && detail.getVisibility() == View.VISIBLE) {
            detail.setVisibility(View.GONE);
            View list = view(R.id.route_list_scroll);
            if (list != null) {
                list.setVisibility(View.VISIBLE);
            }
            TextView title = text(R.id.route_title);
            if (title != null) {
                title.setText("路线");
            }
            return;
        }
        com.ninebot.speedometer.view.SwipePager pager =
                (com.ninebot.speedometer.view.SwipePager) view(R.id.pager);
        if (pager != null && pager.getPageCount() > 1 && pager.getCurrentPage() != 0) {
            pager.setCurrentPage(0, true);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - mLastBackTime < 2000) {
            super.onBackPressed();
        } else {
            mLastBackTime = now;
            toast("再按一次退出应用");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mRefreshMs = getSpeedRefreshMs();
        mForeground = true;
        applySettings();
        refreshRoutePage();
        registerSensors();
        if (mLocationManager != null
                && (!mLocationRequested || mLocationInterval != mRefreshMs)) {
            restartLocationSearch(false);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mForeground = false;
        // 传感器不在 onPause 注销：后台记录时仍需加速度计做静止判定
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mHandler.removeCallbacksAndMessages(null);
        mSpeedHandler.removeCallbacksAndMessages(null);
        stopOverSpeedFlash();
        if (mAmapClient != null) {
            try {
                mAmapClient.stopLocation();
                mAmapClient.onDestroy();
            } catch (Throwable ignored) {
            }
            mAmapClient = null;
        }
        if (!mAlwaysBackground) {
            stopRideService();
        }
        if (mSensorManager != null) {
            try {
                mSensorManager.unregisterListener(this);
            } catch (Throwable ignored) {
            }
        }
        if (mLocationManager != null) {
            try {
                mLocationManager.removeUpdates(this);
                mLocationManager.removeGpsStatusListener(mGpsStatusListener);
            } catch (Throwable ignored) {
            }
        }
    }
}
