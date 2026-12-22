package id.landark.radiofm;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#101418");
    private static final int CARD = Color.parseColor("#1B222B");
    private static final int TEXT = Color.parseColor("#F2F5F7");
    private static final int MUTED = Color.parseColor("#9AA7B4");
    private static final int ACCENT = Color.parseColor("#FF7A1A");

    // Preset stasiun yang mungkin terjangkau dari Kampung Laut, Cilacap.
    // {kota, nama, frekuensi kHz} — data daftar radio Jateng 2022 + direktori stasiun.
    private static final String[][] PRESETS = {
            {"Cilacap", "Bercahaya FM", "94300"},
            {"Cilacap", "POP FM", "95900"},
            {"Cilacap", "Thomson", "97500"},
            {"Cilacap", "Utari", "101000"},
            {"Cilacap", "Yasika FM", "102600"},
            {"Cilacap", "YES FM", "104200"},
            {"Purwokerto", "Yasika FM", "91500"},
            {"Purwokerto", "POP FM", "91900"},
            {"Purwokerto", "Suara Purwokerto", "92300"},
            {"Purwokerto", "RRI Pro 1", "93100"},
            {"Purwokerto", "AKSI FM", "93900"},
            {"Purwokerto", "Dian Swara", "98200"},
            {"Purwokerto", "RRI Pro 2", "99000"},
            {"Purwokerto", "Sonora", "99800"},
            {"Purwokerto", "Paduka FM", "100600"},
            {"Purwokerto", "Idola FM", "103800"},
            {"Purwokerto", "Mitra FM", "104900"},
            {"Purwokerto", "Radenmas FM", "105300"},
            {"Purwokerto", "Tara FM", "106500"},
            {"Purwokerto", "RRI Pro 1 Banyumas Raya", "98600"},
            {"Purwokerto", "RRI Pro 1 Kebumen", "102800"},
            {"Purwokerto", "RRI Pro 1", "107300"},
            {"Pangandaran", "RJM FM", "91500"},
            {"Pangandaran", "Prima FM", "106400"},
            {"Kebumen", "Hits FM", "88300"},
            {"Kebumen", "Madu FM Gombong", "89400"},
            {"Kebumen", "Thomson", "89900"},
            {"Kebumen", "Wahyu FM", "91700"},
            {"Kebumen", "IN FM", "95000"},
            {"Kebumen", "Bravo FM", "96100"},
            {"Kebumen", "Bimasakti FM", "96600"},
            {"Kebumen", "Gong FM Gombong", "97300"},
            {"Kebumen", "Stara FM", "98400"},
            {"Kebumen", "POP FM Gombong", "98800"},
            {"Kebumen", "MAS FM", "101700"},
            {"Kebumen", "Swadesi FM", "103300"},
            {"Kebumen", "Purbowangi FM", "104000"},
            {"Banjar · Ciamis", "Thomson Banjar", "90700"},
            {"Banjar · Ciamis", "Gaya FM Banjar", "97400"},
            {"Banjar · Ciamis", "RGP FM Cisaga", "98500"},
            {"Banjar · Ciamis", "Kartika FM Ciamis", "101700"},
            {"Banjar · Ciamis", "RCA FM Banjar", "102100"},
            {"Banjar · Ciamis", "PiSS FM Ciamis", "102400"},
    };

    private String presetNames(long freq) {
        StringBuilder sb = new StringBuilder();
        for (String[] p : PRESETS) {
            if (Long.parseLong(p[2]) == freq) {
                if (sb.length() > 0) sb.append(" / ");
                sb.append(p[1]).append(" · ").append(p[0]);
            }
        }
        return sb.toString();
    }

    private TextView freqText, rdsText, statusText, signalText;
    private Button powerButton, speakerButton, scanButton, starButton;
    private Button recordButton, timerButton;
    private int timerMinutes = 0;
    private SeekBar dial;
    private LinearLayout stationList;
    private BroadcastReceiver receiver;
    private boolean dialFromUser = false;

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private String fmt(long khz) {
        return String.format(Locale.US, "%.1f", khz / 1000.0);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(18), dp(16), dp(18), dp(14));

        TextView title = new TextView(this);
        title.setText("Radio FM");
        title.setTextColor(TEXT);
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Offline, tanpa data · earphone kabel jadi antena");
        sub.setTextColor(MUTED);
        sub.setTextSize(13);
        root.addView(sub);

        // Frekuensi besar
        LinearLayout freqCard = new LinearLayout(this);
        freqCard.setOrientation(LinearLayout.VERTICAL);
        freqCard.setGravity(Gravity.CENTER_HORIZONTAL);
        freqCard.setBackground(rounded(CARD, 18));
        freqCard.setPadding(dp(16), dp(18), dp(16), dp(14));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(16);

        freqText = new TextView(this);
        freqText.setTextColor(ACCENT);
        freqText.setTextSize(56);
        freqText.setTypeface(Typeface.DEFAULT_BOLD);
        freqCard.addView(freqText);

        rdsText = new TextView(this);
        rdsText.setTextColor(TEXT);
        rdsText.setTextSize(16);
        freqCard.addView(rdsText);

        statusText = new TextView(this);
        statusText.setTextColor(MUTED);
        statusText.setTextSize(14);
        freqCard.addView(statusText);

        signalText = new TextView(this);
        signalText.setTextColor(ACCENT);
        signalText.setTextSize(15);
        freqCard.addView(signalText);

        dial = new SeekBar(this);
        dial.setMax(205); // 87.5 .. 108.0, langkah 0.1
        LinearLayout.LayoutParams dialLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialLp.topMargin = dp(10);
        freqCard.addView(dial, dialLp);
        dial.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    dialFromUser = true;
                    freqText.setText(fmt(87500 + progress * 100L));
                }
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {
                if (dialFromUser) {
                    dialFromUser = false;
                    long freq = 87500 + bar.getProgress() * 100L;
                    send(FmService.ACTION_TUNE, freq);
                }
            }
        });

        LinearLayout scale = new LinearLayout(this);
        scale.setOrientation(LinearLayout.HORIZONTAL);
        TextView lo = new TextView(this);
        lo.setText("87.5");
        lo.setTextColor(MUTED);
        lo.setTextSize(12);
        scale.addView(lo);
        View sp = new View(this);
        scale.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        TextView hi = new TextView(this);
        hi.setText("108.0 MHz");
        hi.setTextColor(MUTED);
        hi.setTextSize(12);
        scale.addView(hi);
        freqCard.addView(scale);

        root.addView(freqCard, cardLp);

        // Kontrol utama
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(16), 0, dp(4));

        Button seekDown = controlButton("◁◁", 22);
        seekDown.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(FmService.ACTION_SEEK_DOWN, 0); }
        });
        controls.addView(seekDown);

        powerButton = controlButton("▶", 28);
        powerButton.setTextColor(Color.WHITE);
        powerButton.setBackground(rounded(ACCENT, 36));
        LinearLayout.LayoutParams powerLp = new LinearLayout.LayoutParams(dp(72), dp(72));
        powerLp.leftMargin = dp(22);
        powerLp.rightMargin = dp(22);
        powerButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{
                            "android.permission.POST_NOTIFICATIONS",
                            "android.permission.RECORD_AUDIO"}, 1);
                }
                send(FmService.ACTION_POWER, lastFreq());
            }
        });
        controls.addView(powerButton, powerLp);

        Button seekUp = controlButton("▷▷", 22);
        seekUp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(FmService.ACTION_SEEK_UP, 0); }
        });
        controls.addView(seekUp);
        root.addView(controls);

        // Baris kedua: pindai, speaker, favorit
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER);
        row2.setPadding(0, dp(8), 0, dp(4));

        scanButton = chipButton("Pindai stasiun");
        scanButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(FmService.ACTION_SCAN, 0); }
        });
        row2.addView(scanButton);

        speakerButton = chipButton("Speaker");
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.leftMargin = dp(10);
        speakerButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(FmService.ACTION_SPEAKER, 0); }
        });
        row2.addView(speakerButton, spLp);

        starButton = chipButton("☆ Favorit");
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.leftMargin = dp(10);
        starButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleFavorite(FmService.freqKhz); }
        });
        row2.addView(starButton, stLp);
        root.addView(row2);

        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        row3.setGravity(Gravity.CENTER);
        row3.setPadding(0, dp(8), 0, dp(4));
        recordButton = chipButton("● Rekam");
        recordButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 23) {
                    requestPermissions(new String[]{
                            "android.permission.RECORD_AUDIO"}, 2);
                }
                send(FmService.ACTION_RECORD, 0);
            }
        });
        row3.addView(recordButton);
        timerButton = chipButton("Timer tidur");
        LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tmLp.leftMargin = dp(10);
        timerButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int[] choices = {0, 15, 30, 60};
                int idx = 0;
                for (int i = 0; i < choices.length; i++) {
                    if (choices[i] == timerMinutes) idx = i;
                }
                timerMinutes = choices[(idx + 1) % choices.length];
                Intent intent = new Intent(MainActivity.this, FmService.class);
                intent.setAction(FmService.ACTION_TIMER);
                intent.putExtra("minutes", timerMinutes);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
                else startService(intent);
                sync();
            }
        });
        row3.addView(timerButton, tmLp);
        root.addView(row3);

        // Daftar favorit + hasil pindai
        ScrollView scroll = new ScrollView(this);
        stationList = new LinearLayout(this);
        stationList.setOrientation(LinearLayout.VERTICAL);
        stationList.setPadding(0, dp(10), 0, 0);
        scroll.addView(stationList);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);

        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { sync(); }
        };
        IntentFilter filter = new IntentFilter(FmService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
        sync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        sync();
    }

    @Override
    protected void onDestroy() {
        if (receiver != null) {
            try { unregisterReceiver(receiver); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    private Button controlButton(String text, int sizeSp) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(sizeSp);
        b.setTextColor(TEXT);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        return b;
    }

    private Button chipButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(TEXT);
        b.setBackground(rounded(CARD, 20));
        b.setPadding(dp(18), dp(8), dp(18), dp(8));
        return b;
    }

    private long lastFreq() {
        long saved = getSharedPreferences("radiofm", MODE_PRIVATE).getLong("freq", 0);
        return saved > 0 ? saved : FmService.freqKhz;
    }

    private void send(String action, long freq) {
        Intent i = new Intent(this, FmService.class);
        i.setAction(action);
        if (freq > 0) i.putExtra("freq", freq);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
    }

    private Set<String> favorites() {
        return new HashSet<String>(getSharedPreferences("radiofm", MODE_PRIVATE)
                .getStringSet("favorites", new HashSet<String>()));
    }

    private void toggleFavorite(long freq) {
        Set<String> favs = favorites();
        String key = String.valueOf(freq);
        if (favs.contains(key)) favs.remove(key);
        else favs.add(key);
        getSharedPreferences("radiofm", MODE_PRIVATE).edit()
                .putStringSet("favorites", favs).apply();
        sync();
    }

    private String signalLabel() {
        if (!FmService.enabled || FmService.rssi == Long.MIN_VALUE) return "";
        long v = FmService.rssi;
        // RSSI bisa berupa dBuV positif atau dBm negatif, tergantung chip
        double pct = v >= 0 ? Math.min(100, v) : (v + 120) * 100.0 / 80.0;
        if (pct < 0) pct = 0;
        if (pct > 100) pct = 100;
        int bars = (int) Math.round(pct / 20.0);
        StringBuilder sb = new StringBuilder("Sinyal ");
        String[] glyphs = {"▂", "▄", "▅", "▆", "█"};
        for (int i = 0; i < 5; i++) sb.append(i < bars ? glyphs[i] : "·");
        sb.append("  ").append(v);
        return sb.toString();
    }

    private boolean fmSupported() {
        try {
            return getSystemService("FMPlayer") != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean headsetPlugged() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        return am != null && am.isWiredHeadsetOn();
    }

    private void sync() {
        freqText.setText(fmt(FmService.freqKhz));
        rdsText.setText(FmService.rds.length() > 0
                ? FmService.rds : presetNames(FmService.freqKhz));
        String status = FmService.status;
        if (!fmSupported()) {
            status = "HP ini tidak punya radio FM bawaan";
        } else if (!FmService.enabled && status.length() == 0) {
            status = headsetPlugged() ? "Ketuk ▶ untuk menyalakan"
                    : "Colok earphone kabel dulu";
        }
        statusText.setText(status);
        signalText.setText(signalLabel());
        powerButton.setText(FmService.enabled ? "❚❚" : "▶");
        speakerButton.setText(FmService.speaker ? "Earphone" : "Speaker");
        scanButton.setText(FmService.scanning ? "Berhenti pindai" : "Pindai stasiun");
        recordButton.setText(FmService.recording ? "■ Berhenti rekam" : "● Rekam");
        if (FmService.timerEndMs > System.currentTimeMillis()) {
            long leftMin = (FmService.timerEndMs - System.currentTimeMillis() + 59999) / 60000;
            timerButton.setText("Timer " + leftMin + " mnt");
        } else {
            timerMinutes = 0;
            timerButton.setText("Timer tidur");
        }
        boolean fav = favorites().contains(String.valueOf(FmService.freqKhz));
        starButton.setText(fav ? "★ Favorit" : "☆ Favorit");
        if (!dialFromUser) {
            int progress = (int) ((FmService.freqKhz - 87500) / 100);
            if (progress < 0) progress = 0;
            if (progress > 205) progress = 205;
            dial.setProgress(progress);
        }
        if (FmService.enabled) {
            getSharedPreferences("radiofm", MODE_PRIVATE).edit()
                    .putLong("freq", FmService.freqKhz).apply();
        }
        rebuildStationList();
    }

    private void rebuildStationList() {
        stationList.removeAllViews();
        List<Long> favFreqs = new ArrayList<Long>();
        for (String s : favorites()) {
            try { favFreqs.add(Long.parseLong(s)); } catch (Exception ignored) {}
        }
        Collections.sort(favFreqs);
        if (!favFreqs.isEmpty()) {
            stationList.addView(sectionLabel("Favorit"));
            for (long freq : favFreqs) stationList.addView(stationRow(freq, true));
        }
        List<Long> scanned;
        synchronized (FmService.scanResults) {
            scanned = new ArrayList<Long>(FmService.scanResults);
        }
        Collections.sort(scanned);
        if (!scanned.isEmpty()) {
            stationList.addView(sectionLabel("Hasil pindai · " + scanned.size() + " stasiun"));
            for (long freq : scanned) stationList.addView(stationRow(freq, false));
        }
        String city = "";
        for (String[] p : PRESETS) {
            if (!p[0].equals(city)) {
                city = p[0];
                stationList.addView(sectionLabel(city));
            }
            stationList.addView(presetRow(p[1], Long.parseLong(p[2])));
        }
    }

    private View presetRow(String name, final long freq) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean current = freq == FmService.freqKhz && FmService.enabled;
        row.setBackground(rounded(current ? Color.parseColor("#2A2118") : CARD, 12));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);

        TextView label = new TextView(this);
        label.setText((current ? "▶ " : "") + name);
        label.setTextColor(current ? ACCENT : TEXT);
        label.setTextSize(17);
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView freqLabel = new TextView(this);
        freqLabel.setText(fmt(freq));
        freqLabel.setTextColor(MUTED);
        freqLabel.setTextSize(15);
        row.addView(freqLabel);

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(FmService.ACTION_TUNE, freq); }
        });
        return row;
    }

    private TextView sectionLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(MUTED);
        t.setTextSize(13);
        t.setPadding(0, dp(8), 0, dp(6));
        return t;
    }

    private View stationRow(final long freq, boolean favorite) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean current = freq == FmService.freqKhz && FmService.enabled;
        row.setBackground(rounded(current ? Color.parseColor("#2A2118") : CARD, 12));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);

        TextView name = new TextView(this);
        String preset = presetNames(freq);
        name.setText((current ? "▶ " : "") + fmt(freq) + " MHz"
                + (preset.length() > 0 ? " · " + preset : ""));
        name.setTextColor(current ? ACCENT : TEXT);
        name.setTextSize(17);
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        if (favorite) {
            TextView star = new TextView(this);
            star.setText("★");
            star.setTextColor(ACCENT);
            star.setTextSize(18);
            row.addView(star);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(FmService.ACTION_TUNE, freq); }
        });
        return row;
    }
}
