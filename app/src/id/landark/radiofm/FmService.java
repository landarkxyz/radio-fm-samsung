package id.landark.radiofm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.content.ContentValues;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

public class FmService extends Service {
    public static final String ACTION_POWER = "id.landark.radiofm.POWER";
    public static final String ACTION_TUNE = "id.landark.radiofm.TUNE";
    public static final String ACTION_SEEK_UP = "id.landark.radiofm.SEEK_UP";
    public static final String ACTION_SEEK_DOWN = "id.landark.radiofm.SEEK_DOWN";
    public static final String ACTION_SCAN = "id.landark.radiofm.SCAN";
    public static final String ACTION_SPEAKER = "id.landark.radiofm.SPEAKER";
    public static final String ACTION_RECORD = "id.landark.radiofm.RECORD";
    public static final String ACTION_TIMER = "id.landark.radiofm.TIMER";
    public static final String ACTION_STATE = "id.landark.radiofm.STATE";

    public static boolean enabled = false;
    public static boolean speaker = false;
    public static boolean scanning = false;
    public static long freqKhz = 87500;
    public static String status = "";
    public static String rds = "";
    public static long rssi = Long.MIN_VALUE;
    public static boolean recording = false;
    public static long timerEndMs = 0;
    public static final List<Long> scanResults = new ArrayList<Long>();
    public static final List<String> eventLog = new ArrayList<String>();
    private volatile boolean manualScan = false;

    public static void log(String line) {
        synchronized (eventLog) {
            eventLog.add(line);
            while (eventLog.size() > 30) eventLog.remove(0);
        }
    }

    private Object fm;
    private MediaRecorder recorder;
    private ParcelFileDescriptor recordFd;
    private String recordName = "";
    private Runnable timerRunnable;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable poller;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    "radiofm", "Radio FM", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        try {
            fm = getSystemService("FMPlayer");
        } catch (Throwable t) {
            fm = null;
        }
        if (fm != null) attachListener();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (fm == null) {
            status = "HP ini tidak punya radio FM bawaan";
            broadcast();
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            if (ACTION_POWER.equals(action)) {
                if (enabled) powerOff();
                else powerOn(intent.getLongExtra("freq", 0));
            } else if (ACTION_TUNE.equals(action)) {
                long freq = intent.getLongExtra("freq", freqKhz);
                if (!enabled) powerOn(freq);
                else tune(freq);
            } else if (ACTION_SEEK_UP.equals(action)) {
                if (!enabled) powerOn(0);
                seek(true);
            } else if (ACTION_SEEK_DOWN.equals(action)) {
                if (!enabled) powerOn(0);
                seek(false);
            } else if (ACTION_SCAN.equals(action)) {
                if (!enabled) powerOn(0);
                if (scanning) cancelScan();
                else startScan();
            } else if (ACTION_RECORD.equals(action)) {
                if (recording) stopRecording();
                else {
                    if (!enabled) powerOn(0);
                    startRecording();
                }
            } else if (ACTION_TIMER.equals(action)) {
                setTimer(intent.getIntExtra("minutes", 0));
            } else if (ACTION_SPEAKER.equals(action)) {
                speaker = !speaker;
                call("setSpeakerEnabled", new Class<?>[]{boolean.class}, speaker);
                status = speaker ? "Suara dari speaker" : "Suara dari earphone";
                updateNotification();
                broadcast();
            }
        } catch (Throwable t) {
            status = friendlyError(t);
            broadcast();
        }
        return START_NOT_STICKY;
    }

    private void powerOn(long freq) throws Exception {
        Object result = call("enableRadio", new Class<?>[0]);
        enabled = Boolean.TRUE.equals(result) || isEnabled();
        if (!enabled) {
            status = "Radio gagal dinyalakan";
            broadcast();
            return;
        }
        try { call("setRadioDataSystemEnabled", new Class<?>[]{boolean.class}, true); }
        catch (Throwable ignored) {}
        try { call("setSpeakerEnabled", new Class<?>[]{boolean.class}, speaker); }
        catch (Throwable ignored) {}
        if (freq > 0) tune(freq);
        else refreshFreq();
        status = "Memutar";
        startForeground(1, buildNotification());
        startPolling();
        broadcast();
    }

    private void setTimer(int minutes) {
        if (timerRunnable != null) handler.removeCallbacks(timerRunnable);
        timerRunnable = null;
        if (minutes <= 0) {
            timerEndMs = 0;
            status = "Timer mati";
        } else {
            timerEndMs = System.currentTimeMillis() + minutes * 60000L;
            status = "Timer " + minutes + " menit";
            timerRunnable = new Runnable() {
                @Override public void run() {
                    timerEndMs = 0;
                    if (recording) stopRecording();
                    if (enabled) powerOff();
                }
            };
            handler.postDelayed(timerRunnable, minutes * 60000L);
        }
        broadcast();
    }

    private void startRecording() {
        try {
            try { call("setRecordMode", new Class<?>[]{boolean.class}, true); }
            catch (Throwable ignored) {}
            int source = 7;
            try {
                Object v = MediaRecorder.class
                        .getMethod("semGetInputSource", int.class).invoke(null, 2);
                if (v instanceof Number) source = ((Number) v).intValue();
            } catch (Throwable ignored) {}
            log("sumber rekam " + source);
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",
                    java.util.Locale.US).format(new java.util.Date());
            recordName = "RadioFM-" + String.format(java.util.Locale.US, "%.1f",
                    freqKhz / 1000.0) + "-" + stamp + ".m4a";
            ContentValues values = new ContentValues();
            values.put(MediaStore.Audio.Media.DISPLAY_NAME, recordName);
            values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4");
            values.put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/RadioFM");
            Uri uri = getContentResolver().insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new Exception("gagal buat file");
            recordFd = getContentResolver().openFileDescriptor(uri, "w");
            recorder = new MediaRecorder();
            recorder.setAudioSource(source);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(2);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(128000);
            recorder.setOutputFile(recordFd.getFileDescriptor());
            recorder.prepare();
            recorder.start();
            recording = true;
            status = "Merekam… " + recordName;
        } catch (Throwable t) {
            recording = false;
            status = "Rekam gagal: " + friendlyError(t);
            log("rekam gagal " + t);
            releaseRecorder();
        }
        broadcast();
    }

    private void stopRecording() {
        try {
            if (recorder != null) recorder.stop();
            status = "Rekaman tersimpan: Music/RadioFM/" + recordName;
        } catch (Throwable t) {
            status = "Rekaman berhenti: " + friendlyError(t);
        }
        recording = false;
        releaseRecorder();
        try { call("setRecordMode", new Class<?>[]{boolean.class}, false); }
        catch (Throwable ignored) {}
        broadcast();
    }

    private void releaseRecorder() {
        try { if (recorder != null) recorder.release(); } catch (Throwable ignored) {}
        recorder = null;
        try { if (recordFd != null) recordFd.close(); } catch (Throwable ignored) {}
        recordFd = null;
    }

    private void powerOff() {
        stopPolling();
        scanning = false;
        try { call("disableRadio", new Class<?>[0]); } catch (Throwable ignored) {}
        enabled = false;
        status = "Mati";
        broadcast();
        stopForeground(true);
        stopSelf();
    }

    private void tune(long freq) throws Exception {
        call("tune", new Class<?>[]{long.class}, freq);
        freqKhz = freq;
        rds = "";
        status = "Memutar";
        updateNotification();
        broadcast();
    }

    private void seek(boolean up) {
        status = up ? "Mencari ke atas…" : "Mencari ke bawah…";
        broadcast();
        final boolean direction = up;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Object result = call(direction ? "seekUp" : "seekDown", new Class<?>[0]);
                    if (result instanceof Number) {
                        long found = ((Number) result).longValue();
                        if (found > 0) freqKhz = found;
                    }
                    refreshFreq();
                    status = "Memutar";
                } catch (Throwable t) {
                    status = friendlyError(t);
                }
                handler.post(new Runnable() {
                    @Override public void run() {
                        updateNotification();
                        broadcast();
                    }
                });
            }
        }).start();
    }

    private void startScan() {
        synchronized (scanResults) { scanResults.clear(); }
        scanning = true;
        manualScan = true;
        status = "Memindai… 0 stasiun ketemu";
        broadcast();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    call("tune", new Class<?>[]{long.class}, 87500L);
                    Thread.sleep(400);
                    long last = 87500;
                    for (int i = 0; i < 100 && manualScan && enabled; i++) {
                        Object result = call("seekUp", new Class<?>[0]);
                        long found = (result instanceof Number)
                                ? ((Number) result).longValue() : 0;
                        if (found <= 0) {
                            refreshFreq();
                            found = freqKhz;
                        }
                        log("seekUp -> " + found);
                        if (found <= last) break;
                        last = found;
                        freqKhz = found;
                        addScanFreq(found);
                        status = "Memindai… " + scanCount() + " stasiun ketemu";
                        handler.post(new Runnable() {
                            @Override public void run() {
                                updateNotification();
                                broadcast();
                            }
                        });
                        Thread.sleep(250);
                    }
                } catch (Throwable t) {
                    log("pindai error: " + friendlyError(t));
                }
                manualScan = false;
                scanning = false;
                status = "Pindai selesai · " + scanCount() + " stasiun";
                handler.post(new Runnable() {
                    @Override public void run() {
                        updateNotification();
                        broadcast();
                    }
                });
            }
        }).start();
    }

    private void cancelScan() {
        manualScan = false;
        try { call("cancelSeek", new Class<?>[0]); } catch (Throwable ignored) {}
        try { call("cancelScan", new Class<?>[0]); } catch (Throwable ignored) {}
        scanning = false;
        refreshFreq();
        status = "Pindai selesai · " + scanCount() + " stasiun";
        broadcast();
    }

    private void addScanFreq(long v) {
        if (v >= 87500 && v <= 108000) {
            synchronized (scanResults) {
                if (!scanResults.contains(v)) scanResults.add(v);
            }
        }
    }

    private int scanCount() {
        synchronized (scanResults) { return scanResults.size(); }
    }

    private boolean isEnabled() {
        try {
            Object v = call("isRadioEnabled", new Class<?>[0]);
            return Boolean.TRUE.equals(v);
        } catch (Throwable t) {
            return false;
        }
    }

    private void refreshFreq() {
        try {
            Object v = call("getCurrentChannel", new Class<?>[0]);
            if (v instanceof Number && ((Number) v).longValue() > 0) {
                freqKhz = ((Number) v).longValue();
            }
        } catch (Throwable ignored) {}
    }

    private Object call(String method, Class<?>[] types, Object... args) throws Exception {
        Method m = fm.getClass().getMethod(method, types);
        return m.invoke(fm, args);
    }

    private String friendlyError(Throwable t) {
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        String name = cause.getClass().getSimpleName();
        if (name.contains("HeadsetNotConnected")) return "Colok earphone kabel dulu";
        if (name.contains("AirPlaneMode")) return "Matikan mode pesawat dulu";
        if (name.contains("LowBattery")) return "Baterai terlalu lemah";
        if (name.contains("NotEnabled")) return "Radio belum menyala";
        return "Error: " + name
                + (cause.getMessage() != null ? " " + cause.getMessage() : "");
    }

    private void attachListener() {
        try {
            Class<?> listenerClass =
                    Class.forName("com.samsung.android.media.fmradio.SemFmEventListener");
            Object listener = Proxy.newProxyInstance(
                    FmService.class.getClassLoader(),
                    new Class<?>[]{listenerClass},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            onFmEvent(method.getName(), args);
                            Class<?> rt = method.getReturnType();
                            if (rt == boolean.class) return false;
                            if (rt == int.class || rt == long.class
                                    || rt == short.class || rt == byte.class) return 0;
                            if (rt == float.class || rt == double.class) return 0.0;
                            return null;
                        }
                    });
            call("addListener", new Class<?>[]{listenerClass}, listener);
            log("listener terpasang");
        } catch (Throwable t) {
            log("listener gagal: " + t);
        }
    }

    private void onFmEvent(final String name, final Object[] args) {
        StringBuilder lb = new StringBuilder(name);
        if (args != null) {
            for (Object arg : args) {
                lb.append(" ");
                if (arg instanceof long[]) {
                    lb.append("[");
                    for (long v : (long[]) arg) lb.append(v).append(",");
                    lb.append("]");
                } else {
                    lb.append(arg);
                }
            }
        }
        log(lb.toString());
        handler.post(new Runnable() {
            @Override public void run() {
                StringBuilder sb = new StringBuilder();
                if (args != null) {
                    for (Object arg : args) {
                        if (arg == null) continue;
                        if (sb.length() > 0) sb.append(" ");
                        sb.append(arg.toString());
                        // Frekuensi hasil pindai: angka tunggal (onChannelFound)
                        // atau daftar sekaligus (onScanFinished/onScanStopped [J)
                        if (arg instanceof Number) {
                            addScanFreq(((Number) arg).longValue());
                        } else if (arg instanceof long[]) {
                            for (long v : (long[]) arg) addScanFreq(v);
                        } else if (arg instanceof int[]) {
                            for (int v : (int[]) arg) addScanFreq(v);
                        }
                    }
                }
                String lower = name.toLowerCase();
                if (lower.contains("radiodatasystemreceived")
                        || lower.contains("rds") || lower.contains("program")
                        || lower.contains("station")) {
                    StringBuilder text = new StringBuilder();
                    if (args != null) {
                        for (Object arg : args) {
                            if (arg instanceof String
                                    && ((String) arg).trim().length() > 0) {
                                if (text.length() > 0) text.append(" · ");
                                text.append(((String) arg).trim());
                            }
                        }
                    }
                    if (text.length() > 0) rds = text.toString();
                }
                if (scanning) {
                    status = "Memindai… " + scanCount() + " stasiun ketemu";
                }
                if (lower.contains("scan") && (lower.contains("finish")
                        || lower.contains("complete") || lower.contains("end"))) {
                    scanning = false;
                    status = "Pindai selesai · " + scanCount() + " stasiun";
                }
                refreshFreq();
                updateNotification();
                broadcast();
            }
        });
    }

    private void startPolling() {
        stopPolling();
        poller = new Runnable() {
            @Override public void run() {
                if (!enabled) return;
                long before = freqKhz;
                refreshFreq();
                boolean wasScanning = scanning;
                if (!manualScan) {
                    try {
                        Object v = call("isScanning", new Class<?>[0]);
                        scanning = Boolean.TRUE.equals(v);
                    } catch (Throwable ignored) {}
                }
                if (wasScanning && !scanning) {
                    status = "Pindai selesai · " + scanCount() + " stasiun";
                    broadcast();
                } else if (scanning) {
                    status = "Memindai… " + scanCount() + " stasiun ketemu";
                    broadcast();
                }
                long oldRssi = rssi;
                try {
                    Object v = call("getTunningParameter",
                            new Class<?>[]{String.class, long.class},
                            "CurrentRSSI", -1L);
                    if (v instanceof Number) rssi = ((Number) v).longValue();
                } catch (Throwable ignored) {}
                if (freqKhz != before || rssi != oldRssi) {
                    updateNotification();
                    broadcast();
                }
                handler.postDelayed(this, 1000);
            }
        };
        handler.postDelayed(poller, 1000);
    }

    private void stopPolling() {
        if (poller != null) handler.removeCallbacks(poller);
        poller = null;
    }

    private PendingIntent serviceIntent(String action, int code) {
        Intent i = new Intent(this, FmService.class);
        i.setAction(action);
        return PendingIntent.getService(this, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String freq = String.format(java.util.Locale.US, "%.1f MHz", freqKhz / 1000.0);
        Notification.Builder b = new Notification.Builder(this, "radiofm");
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Radio FM " + freq)
                .setContentText(rds.length() > 0 ? rds : status)
                .setContentIntent(openPi)
                .setOngoing(enabled)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(android.R.drawable.ic_media_previous, "Sebelumnya",
                        serviceIntent(ACTION_SEEK_DOWN, 1))
                .addAction(android.R.drawable.ic_media_next, "Berikutnya",
                        serviceIntent(ACTION_SEEK_UP, 2))
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Mati",
                        serviceIntent(ACTION_POWER, 3));
        return b.build();
    }

    private void updateNotification() {
        if (!enabled) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(1, buildNotification());
    }

    private void broadcast() {
        Intent i = new Intent(ACTION_STATE);
        i.setPackage(getPackageName());
        sendBroadcast(i);
    }

    @Override
    public void onDestroy() {
        stopPolling();
        super.onDestroy();
    }
}
