package com.ninebot.speedometer;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 九号车辆 BLE：扫描 → Encryption2 配对/认证 → 轮询速度等寄存器。
 * 配对与加密流程参考 EVWD1337/NinebotDebug（MIT）。
 */
public final class NinebotBleManager {

    public interface Listener {
        void onBleStatus(String status);
        void onBleDevices(List<DeviceItem> devices);
    }

    public static final class DeviceItem {
        public final BluetoothDevice device;
        public final String name;
        public final int rssi;

        DeviceItem(BluetoothDevice device, String name, int rssi) {
            this.device = device;
            this.name = name;
            this.rssi = rssi;
        }

        public String label() {
            return (name == null ? "未知设备" : name) + "   " + rssi + " dBm";
        }
    }

    private static final UUID SERVICE_NORDIC = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID TX_NORDIC = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID RX_NORDIC = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID SERVICE_NINEBOT = UUID.fromString("6e400001-0000-0000-006e-696e65626f74");
    private static final UUID TX_NINEBOT = UUID.fromString("6e400002-0000-0000-006e-696e65626f74");
    private static final UUID RX_NINEBOT = UUID.fromString("6e400003-0000-0000-006e-696e65626f74");
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    private static final int DIS_BOARD = 0x01;
    private static final int CMD_READ = 1;
    private static final int CMD_READ_ACK = 4;

    public static final int REG_SPEED = 0x26;      // DIS 速度，2B，0.1km/h
    public static final int REG_BATTERY = 0xB5;    // DIS 电量 %
    public static final int REG_TRIP = 0xB9;       // DIS 单次里程 4B，0.001km
    public static final int REG_POWER = 0xBD;      // DIS 当前功率 W（int16）
    public static final int REG_CTRL_TEMP = 0x3E;  // 控制器/电机温度（ESC 0x20 或 DIS，int16 0.1℃）

    private static NinebotBleManager sInstance;

    public static synchronized NinebotBleManager get(Context ctx) {
        if (sInstance == null) {
            sInstance = new NinebotBleManager(ctx.getApplicationContext());
        }
        return sInstance;
    }

    private interface FrameCheck {
        boolean matches(byte[] plain);
    }

    private static final class Pending {
        final FrameCheck check;
        final boolean initial;
        final long timeoutMs;
        byte[] result;
        Throwable error;
        boolean done;
        ScheduledFuture<?> timeout;

        Pending(FrameCheck check, boolean initial, long timeoutMs) {
            this.check = check;
            this.initial = initial;
            this.timeoutMs = timeoutMs;
        }
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final EncryptedNotificationBuffer receiveBuffer = new EncryptedNotificationBuffer();
    private final Object writeLock = new Object();
    private final SharedPreferences prefs;

    private volatile Listener listener;
    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private volatile boolean scanning;
    private final Map<String, DeviceItem> scanHits = new LinkedHashMap<String, DeviceItem>();

    private volatile BluetoothGatt gatt;
    private volatile BluetoothGattCharacteristic tx;
    private volatile BluetoothGattCharacteristic rx;
    private NinebotEncryption2 encryption;
    private String deviceName;
    private volatile String connectedName;
    private volatile boolean authenticated;
    private volatile boolean polling;
    private volatile boolean writeInProgress;
    private int counter = 2;
    private int highestReceived = -1;
    private byte[] authParameter;
    private byte[] serialBytes;
    private String serial;
    private volatile Pending pending;
    private volatile float speedKmh = -1f;
    private volatile long speedTime = 0L;
    private volatile int batteryPct = -1;
    private volatile float vehicleTripKm = -1f;
    private volatile int powerW = Integer.MIN_VALUE;
    private volatile int motorTempDeciC = Integer.MIN_VALUE;
    private int powerFails;
    private int tempFails;

    private NinebotBleManager(Context context) {
        this.context = context;
        this.prefs = context.getSharedPreferences("ninebot_ble_keys", Context.MODE_PRIVATE);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isAuthenticated() {
        return authenticated;
    }

    public boolean isConnected() {
        return gatt != null;
    }

    public String getConnectedName() {
        return connectedName;
    }

    public String getSerial() {
        return serial;
    }

    public boolean hasFreshSpeed() {
        return authenticated && speedTime > 0L
                && SystemClock.elapsedRealtime() - speedTime < 2000L;
    }

    public float getSpeedKmh() {
        return speedKmh;
    }

    public int getBatteryPct() {
        return batteryPct;
    }

    public float getVehicleTripKm() {
        return vehicleTripKm;
    }

    public int getPowerW() {
        return powerW;
    }

    /** 电机/控制器温度，单位 0.1℃；未知时返回 Integer.MIN_VALUE */
    public int getMotorTempDeciC() {
        return motorTempDeciC;
    }

    private void status(final String message) {
        AppLog.add("BLE", message);
        final Listener l = listener;
        if (l != null) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    l.onBleStatus(message);
                }
            });
        }
    }

    // ---------------- 扫描 ----------------

    public void startScan() {
        if (adapter == null) {
            adapter = BluetoothAdapter.getDefaultAdapter();
        }
        if (adapter == null) {
            status("此设备不支持蓝牙");
            return;
        }
        if (!adapter.isEnabled()) {
            status("请先打开蓝牙");
            return;
        }
        try {
            stopScanInternal();
            scanHits.clear();
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                status("BLE 扫描不可用");
                return;
            }
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();
            scanner.startScan(null, settings, scanCallback);
            scanning = true;
            status("正在扫描周围的九号车辆…");
            main.postDelayed(finishScan, 8000L);
        } catch (Throwable t) {
            status("扫描失败：" + t.getClass().getSimpleName());
        }
    }

    private final Runnable finishScan = new Runnable() {
        @Override
        public void run() {
            if (!scanning) {
                return;
            }
            stopScanInternal();
            final List<DeviceItem> list = sortedHits();
            final Listener l = listener;
            if (l != null) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onBleDevices(list);
                    }
                });
            }
        }
    };

    private void stopScanInternal() {
        scanning = false;
        main.removeCallbacks(finishScan);
        try {
            if (scanner != null && adapter != null) {
                scanner.stopScan(scanCallback);
            }
        } catch (Throwable ignored) {
        }
    }

    private List<DeviceItem> sortedHits() {
        List<DeviceItem> list = new ArrayList<DeviceItem>(scanHits.values());
        java.util.Collections.sort(list, new java.util.Comparator<DeviceItem>() {
            @Override
            public int compare(DeviceItem a, DeviceItem b) {
                boolean na = isNinebotName(a.name);
                boolean nb = isNinebotName(b.name);
                if (na != nb) {
                    return na ? -1 : 1;
                }
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        return list;
    }

    private static boolean isNinebotName(String name) {
        if (name == null) {
            return false;
        }
        String n = name.trim();
        if (n.length() == 14) {
            for (int i = 0; i < n.length(); i++) {
                char c = n.charAt(i);
                if (!((c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z'))) {
                    return false;
                }
            }
            return true;
        }
        String lower = n.toLowerCase(Locale.US);
        return lower.contains("ninebot") || n.contains("九号");
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            try {
                BluetoothDevice d = result.getDevice();
                String name = result.getScanRecord() != null
                        ? result.getScanRecord().getDeviceName() : null;
                if (name == null || name.trim().isEmpty()) {
                    name = d.getName();
                }
                if (name == null || name.trim().isEmpty()) {
                    return;
                }
                String nm = name.trim();
                DeviceItem old = scanHits.get(d.getAddress());
                if (old != null && !isNinebotName(nm)) {
                    nm = old.name;
                }
                scanHits.put(d.getAddress(), new DeviceItem(d, nm, result.getRssi()));
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void onScanFailed(int errorCode) {
            status("扫描失败，错误码 " + errorCode);
        }
    };

    // ---------------- 连接 ----------------

    public void connect(BluetoothDevice device, String name) {
        disconnectInternal();
        String n = name;
        if (n == null || n.trim().isEmpty()) {
            try {
                n = device.getName();
            } catch (Throwable ignored) {
            }
        }
        deviceName = n == null ? "" : n.trim();
        if (deviceName.isEmpty()) {
            status("设备名称为空，无法进行 Encryption2 配对");
            return;
        }
        connectedName = deviceName;
        try {
            prefs.edit().putString("last_addr", device.getAddress())
                    .putString("last_name", deviceName).apply();
        } catch (Throwable ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                gatt = device.connectGatt(context, false, gattCallback,
                        BluetoothDevice.TRANSPORT_LE);
            } else {
                gatt = device.connectGatt(context, false, gattCallback);
            }
            status("正在连接 " + deviceName + " …");
        } catch (Throwable t) {
            status("连接失败：" + t.getClass().getSimpleName());
        }
    }

    /** 自动重连上次配对的车辆；没有保存记录返回 false */
    public boolean connectLast() {
        if (gatt != null || authenticated) {
            return true;
        }
        try {
            String addr = prefs.getString("last_addr", null);
            String name = prefs.getString("last_name", null);
            if (addr == null || addr.isEmpty()) {
                return false;
            }
            if (adapter == null) {
                adapter = BluetoothAdapter.getDefaultAdapter();
            }
            if (adapter == null || !adapter.isEnabled()) {
                return false;
            }
            BluetoothDevice d = adapter.getRemoteDevice(addr);
            connect(d, name);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public void disconnect() {
        disconnectInternal();
        status("已断开蓝牙");
    }

    private void disconnectInternal() {
        polling = false;
        authenticated = false;
        speedTime = 0L;
        batteryPct = -1;
        powerW = Integer.MIN_VALUE;
        motorTempDeciC = Integer.MIN_VALUE;
        powerFails = 0;
        tempFails = 0;
        pending = null;
        receiveBuffer.reset();
        BluetoothGatt g = gatt;
        gatt = null;
        tx = null;
        rx = null;
        encryption = null;
        if (g != null) {
            try {
                g.disconnect();
            } catch (Throwable ignored) {
            }
            try {
                g.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if (g != gatt) {
                return;
            }
            if (newState == BluetoothProfile.STATE_CONNECTED
                    && status == BluetoothGatt.GATT_SUCCESS) {
                status("蓝牙已连接，协商 MTU…");
                try {
                    if (!g.requestMtu(517)) {
                        g.discoverServices();
                    }
                } catch (Throwable t) {
                    try {
                        g.discoverServices();
                    } catch (Throwable ignored) {
                    }
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                polling = false;
                authenticated = false;
                speedTime = 0L;
                status("车辆蓝牙已断开");
            } else if (status != BluetoothGatt.GATT_SUCCESS) {
                status("连接失败 status=" + status);
            }
        }

        @Override
        public void onMtuChanged(BluetoothGatt g, int mtu, int status) {
            if (g != gatt) {
                return;
            }
            try {
                g.discoverServices();
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            if (g != gatt) {
                return;
            }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                status("服务发现失败 status=" + status);
                return;
            }
            BluetoothGattService service = g.getService(SERVICE_NORDIC);
            UUID txUuid = TX_NORDIC;
            UUID rxUuid = RX_NORDIC;
            if (service == null) {
                service = g.getService(SERVICE_NINEBOT);
                txUuid = TX_NINEBOT;
                rxUuid = RX_NINEBOT;
            }
            if (service == null) {
                status("该设备没有九号 BLE 服务，请选择车辆而不是其它蓝牙设备");
                return;
            }
            tx = service.getCharacteristic(txUuid);
            rx = service.getCharacteristic(rxUuid);
            if (tx == null || rx == null) {
                status("九号 BLE 特征不完整");
                return;
            }
            try {
                boolean ok = g.setCharacteristicNotification(rx, true);
                BluetoothGattDescriptor d = rx.getDescriptor(CCCD);
                if (!ok || d == null) {
                    status("启用车辆通知失败");
                    return;
                }
                boolean indicateOnly =
                        (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
                                && (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0;
                d.setValue(indicateOnly
                        ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                        : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                writeInProgress = true;
                if (!g.writeDescriptor(d)) {
                    writeInProgress = false;
                    status("写入通知描述符失败");
                }
            } catch (Throwable t) {
                writeInProgress = false;
                status("配置车辆通知失败");
            }
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            if (g != gatt) {
                return;
            }
            writeInProgress = false;
            if (status == BluetoothGatt.GATT_SUCCESS) {
                startHandshake();
            } else {
                status("启用车辆通知失败 status=" + status);
            }
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            if (g != gatt) {
                return;
            }
            writeInProgress = false;
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (g != gatt) {
                return;
            }
            writeInProgress = false;
            try {
                handleNotification(c.getValue());
            } catch (Throwable ignored) {
            }
        }

        // Android 13+ 新回调（compileSdk 23 不能用 @Override）
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            if (g != gatt) {
                return;
            }
            writeInProgress = false;
            try {
                handleNotification(value);
            } catch (Throwable ignored) {
            }
        }
    };

    // ---------------- 握手 / 配对 ----------------

    private void startHandshake() {
        status("通道已建立，正在读取车辆身份…");
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    encryption = new NinebotEncryption2(deviceName);
                    receiveBuffer.reset();
                    counter = 2;
                    highestReceived = -1;
                    Pending pre = newPending(new FrameCheck() {
                        @Override
                        public boolean matches(byte[] f) {
                            return f.length >= 37 && f[3] == 0x04 && f[5] == 0x5B;
                        }
                    }, 6000, true);
                    sendInitial(hex("5AA5003E045B00"));
                    byte[] frame = waitFor(pre);
                    boolean savedKey = frame[6] != 0;
                    authParameter = Arrays.copyOfRange(frame, 7, 23);
                    serialBytes = Arrays.copyOfRange(frame, 23, 37);
                    serial = new String(serialBytes, StandardCharsets.US_ASCII)
                            .replace("\0", "").trim().toUpperCase(Locale.US);
                    if (serial.length() != 14) {
                        throw new IllegalStateException("车辆序列号无效");
                    }
                    AppLog.add("BLE", "身份读取成功 SN=" + serial + " savedKey=" + savedKey);
                    byte[] storedKey = loadKey(serial);
                    if (savedKey && storedKey != null && storedKey.length == 16) {
                        status("正在使用已保存密钥认证…");
                        encryption.establish(storedKey, authParameter);
                        counter = 2;
                        highestReceived = -1;
                        authenticate();
                    } else {
                        pairAndAuthenticate();
                    }
                } catch (Throwable t) {
                    status("握手失败：" + t.getMessage());
                }
            }
        });
    }

    private void pairAndAuthenticate() throws Exception {
        byte[] secret = NinebotEncryption2.randomBytes(32);
        encryption.establish(Arrays.copyOfRange(secret, 0, 16), authParameter);
        counter = 2;
        highestReceived = -1;
        byte[] authPlain = concat(hex("5AA50E3E045D00"), serialBytes);
        for (int i = 0; i < 3; i++) {
            sendEncryptedNoWait(authPlain);
            Thread.sleep(510L);
        }
        encryption.establishPairing(authParameter);
        receiveBuffer.reset();
        highestReceived = -1;
        Pending req = newPending(new FrameCheck() {
            @Override
            public boolean matches(byte[] f) {
                return f.length >= 7 && f[3] == 0x04 && f[5] == 0x5C && f[6] != 0;
            }
        }, 60000, false);
        sendEncryptedRequest(concat(hex("5AA5203E045C00"), secret), req);
        status("请在车辆按键上确认配对（最多 60 秒）…");
        byte[] reply = waitFor(req);
        if (reply[6] != 1) {
            throw new IllegalStateException("车辆拒绝配对");
        }
        saveKey(serial, Arrays.copyOfRange(secret, 0, 16));
        encryption.establish(Arrays.copyOfRange(secret, 0, 16), authParameter);
        receiveBuffer.reset();
        highestReceived = -1;
        authenticate();
    }

    private void authenticate() throws Exception {
        Pending req = newPending(new FrameCheck() {
            @Override
            public boolean matches(byte[] f) {
                return f.length >= 7 && f[3] == 0x04 && f[5] == 0x5D;
            }
        }, 6000, false);
        sendEncryptedRequest(concat(hex("5AA50E3E045D00"), serialBytes), req);
        byte[] reply = waitFor(req);
        if (reply[6] != 1) {
            throw new IllegalStateException("车辆拒绝认证");
        }
        authenticated = true;
        AppLog.add("BLE", "认证成功，开始轮询速度/电量/功率/温度");
        status("已认证 " + serial + "，开始读取车辆速度");
        startPolling();
    }

    private Pending newPending(FrameCheck check, long timeoutMs, boolean initial) {
        final Pending p = new Pending(check, initial, timeoutMs);
        pending = p;
        p.timeout = scheduler.schedule(new Runnable() {
            @Override
            public void run() {
                synchronized (p) {
                    if (!p.done) {
                        p.error = new IllegalStateException("车辆响应超时");
                        p.done = true;
                        p.notifyAll();
                    }
                }
                if (pending == p) {
                    pending = null;
                }
            }
        }, timeoutMs, TimeUnit.MILLISECONDS);
        return p;
    }

    private byte[] waitFor(Pending p) throws Exception {
        synchronized (p) {
            long deadline = SystemClock.uptimeMillis() + p.timeoutMs + 3000L;
            while (!p.done) {
                long remain = deadline - SystemClock.uptimeMillis();
                if (remain <= 0L) {
                    throw new IllegalStateException("车辆响应超时");
                }
                try {
                    p.wait(remain);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("等待被中断");
                }
            }
            if (p.error != null) {
                throw new IllegalStateException(p.error.getMessage());
            }
            return p.result;
        }
    }

    private void writeWire(byte[] wire) throws Exception {
        BluetoothGatt g = gatt;
        BluetoothGattCharacteristic c = tx;
        if (g == null || c == null) {
            throw new IllegalStateException("蓝牙未连接");
        }
        long deadline = SystemClock.uptimeMillis() + 1500L;
        while (writeInProgress && SystemClock.uptimeMillis() < deadline) {
            try {
                Thread.sleep(5L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        int props = c.getProperties();
        int type = (props & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        writeInProgress = true;
        c.setWriteType(type);
        c.setValue(wire);
        boolean ok = g.writeCharacteristic(c);
        if (!ok) {
            writeInProgress = false;
            throw new IllegalStateException("蓝牙写入失败");
        }
        if (type == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) {
            try {
                Thread.sleep(40L);
            } catch (InterruptedException ignored) {
            }
            writeInProgress = false;
        }
    }

    private void sendInitial(byte[] plain) throws Exception {
        writeWire(encryption.encryptInitial(plain));
    }

    private void sendEncryptedNoWait(byte[] plain) throws Exception {
        int c = counter++;
        writeWire(encryption.encryptFrame(c, plain));
    }

    private void sendEncryptedRequest(byte[] plain, Pending p) throws Exception {
        int c = counter++;
        writeWire(encryption.encryptFrame(c, plain));
    }

    private void handleNotification(byte[] value) throws Exception {
        if (value == null) {
            return;
        }
        for (byte[] wire : receiveBuffer.append(value)) {
            dispatchFrame(wire);
        }
    }

    private void dispatchFrame(byte[] wire) throws Exception {
        Pending p = pending;
        NinebotEncryption2 enc = encryption;
        if (p == null || enc == null) {
            return;
        }
        byte[] plain;
        if (p.initial) {
            plain = enc.decryptInitial(wire);
        } else {
            NinebotEncryption2.DecryptedFrame d = enc.decryptFrame(wire);
            if (!d.valid) {
                return;
            }
            if (d.counter <= highestReceived) {
                return;
            }
            highestReceived = d.counter;
            counter = Math.max(counter, d.counter + 1);
            plain = d.plain;
        }
        if (plain.length < 7 || plain.length != (plain[2] & 0xFF) + 7) {
            return;
        }
        if (p.check.matches(plain)) {
            pending = null;
            if (p.timeout != null) {
                p.timeout.cancel(false);
            }
            synchronized (p) {
                p.result = plain;
                p.done = true;
                p.notifyAll();
            }
        }
    }

    // ---------------- 速度轮询 ----------------

    private void startPolling() {
        polling = false;
        try {
            Thread old = pollThread;
            pollThread = null;
            if (old != null) {
                old.interrupt();
            }
        } catch (Throwable ignored) {
        }
        polling = true;
        final Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                int count = 0;
                int failCount = 0;
                while (polling && authenticated && gatt != null
                        && !Thread.currentThread().isInterrupted()) {
                    try {
                        byte[] r = readRegister(0x01, REG_SPEED, 2, 3000);
                        if (r != null && r.length >= 9) {
                            int raw = readU16Le(r, 7);
                            speedKmh = raw / 10f;
                            speedTime = SystemClock.elapsedRealtime();
                        }
                        if (count % 6 == 0) {
                            try {
                                byte[] b = readRegister(0x01, REG_BATTERY, 2, 1500);
                                if (b != null && b.length >= 9) {
                                    int pct = readU16Le(b, 7);
                                    if (pct <= 100) {
                                        batteryPct = pct;
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            try {
                                byte[] tr = readRegister(0x01, REG_TRIP, 4, 1500);
                                if (tr != null && tr.length >= 11) {
                                    long raw = (tr[7] & 0xFFL)
                                            | ((tr[8] & 0xFFL) << 8)
                                            | ((tr[9] & 0xFFL) << 16)
                                            | ((tr[10] & 0xFFL) << 24);
                                    vehicleTripKm = raw / 1000f;
                                }
                            } catch (Throwable ignored) {
                            }
                            // 功率（DIS 0xBD，int16 瓦）
                            if (powerFails < 2) {
                                try {
                                    byte[] pw = readRegister(0x01, REG_POWER, 2, 1200);
                                    if (pw != null && pw.length >= 9) {
                                        powerW = (short) readU16Le(pw, 7);
                                        powerFails = 0;
                                    }
                                } catch (Throwable t) {
                                    powerFails++;
                                }
                            }
                            // 电机/控制器温度：先试 ESC(0x20)，再试 DIS(0x01)，0.1℃
                            if (tempFails < 3) {
                                boolean ok = false;
                                for (int bi = 0; bi < 2 && !ok; bi++) {
                                    int board = bi == 0 ? 0x20 : 0x01;
                                    try {
                                        byte[] tm = readRegister(board, REG_CTRL_TEMP, 2, 1200);
                                        if (tm != null && tm.length >= 9) {
                                            int val = (short) readU16Le(tm, 7);
                                            if (val >= -400 && val <= 1500) {
                                                motorTempDeciC = val;
                                                tempFails = 0;
                                                ok = true;
                                            }
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                }
                                if (!ok) {
                                    tempFails++;
                                }
                            }
                        }
                        failCount = 0;
                        count++;
                    } catch (Throwable t) {
                        failCount++;
                        if (failCount == 1 || failCount % 10 == 0) {
                            AppLog.add("BLE", "轮询失败(" + failCount + "): " + t.getMessage());
                        }
                    }
                    try {
                        Thread.sleep(500L);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }, "ninebot-ble-poll");
        t.setDaemon(true);
        pollThread = t;
        t.start();
    }

    private volatile Thread pollThread;

    private byte[] readRegister(final int board, final int reg, final int len,
                                long timeoutMs) throws Exception {
        Pending p = newPending(new FrameCheck() {
            @Override
            public boolean matches(byte[] f) {
                return f.length >= 7 + len
                        && (f[3] & 0xFF) == board
                        && (f[4] & 0xFF) == 0x3E
                        && (f[5] & 0xFF) == CMD_READ_ACK
                        && (f[6] & 0xFF) == reg;
            }
        }, timeoutMs, false);
        sendEncryptedRequest(new byte[]{0x5A, (byte) 0xA5, 0x01, 0x3E,
                (byte) board, (byte) CMD_READ, (byte) reg, (byte) len}, p);
        return waitFor(p);
    }

    private static int readU16Le(byte[] data, int off) {
        return (data[off] & 0xFF) | ((data[off + 1] & 0xFF) << 8);
    }

    // ---------------- 密钥存取 ----------------

    private byte[] loadKey(String sn) {
        try {
            String s = prefs.getString("key_" + sn, null);
            return s == null ? null : Base64.decode(s, Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    private void saveKey(String sn, byte[] key16) {
        try {
            prefs.edit().putString("key_" + sn,
                    Base64.encodeToString(key16, Base64.NO_WRAP)).apply();
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 工具 ----------------

    private static byte[] hex(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }

    private static byte[] concat(byte[]... values) {
        int length = 0;
        for (byte[] v : values) {
            length += v.length;
        }
        byte[] result = new byte[length];
        int off = 0;
        for (byte[] v : values) {
            System.arraycopy(v, 0, result, off, v.length);
            off += v.length;
        }
        return result;
    }
}
