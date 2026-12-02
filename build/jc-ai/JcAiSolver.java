package com.jcomdroid_universal.jh;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * JCOM v1 - AI auto solver.
 *
 * Secret entry: type "11" in the "Keluar ujian" dialog (BrowserApp.showExitDialog).
 * The exam page itself is the school's CBT web page inside BrowserApp's WebView, so the
 * question/options/next button are read and clicked through evaluateJavascript.
 * No MotionEvent is ever injected and no touch is blocked: the user keeps the screen.
 */
public final class JcAiSolver {

    private static final String PREF = "jc_ai";
    private static final String PREF_KEYS = "keys";
    private static final String PREF_POIN = "poin";
    private static final String PREF_TARGET = "target";

    private static final String ENDPOINT = "https://openrouter.ai/api/v1/chat/completions";
    private static final String REFERER = "https://jcom-v1.local";
    private static final String TITLE = "JCOM v1";
    private static final String SISTEM = "You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: A, B, C, D, or E. No punctuation, no explanation.";

    /**
     * Free-tier models that still answer a single letter fast. Probed 2026-12-02 with
     * reasoning disabled: super-vl 7/10 @ 0.4 s, ultra 7/10 @ 1.1 s, lightning 4/10 @ 0.6 s.
     * All three accept {"reasoning":{"enabled":false}}; models that reject it return HTTP 400,
     * so do not add non-NVIDIA entries to this fallback array.
     */
    private static final String[] MODEL = {
            "nvidia/nemotron-3.5-super-vl:free",
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            "nvidia/nemotron-3.5-lightning:free"
    };

    /**
     * Default keys. The runtime dialog (prefs "jc_ai"/"keys") overrides these.
     * Placeholder only: never commit a live key (GitHub push protection rejects it).
     * Replace before building, or enter a key at runtime when the solver asks.
     */
    private static final String[] KUNCI = {
            "sk-or-v1-ISI_KEY_OPENROUTER_KAMU"
    };

    private static final int HIJAU = 0xFF4ADE80;
    private static final int BIRU = 0xFF60A5FA;
    private static final int MERAH = 0xFFF87171;
    private static final int KUNING = 0xFFFBBF24;
    private static final int ABU = 0xFF9CA3AF;

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Random ACAK = new Random();

    private static Activity akt;
    private static WebView web;
    private static View pill;
    private static TextView tvStatus;
    private static TextView tvPlay;
    private static View titik;

    private static volatile boolean jalan;
    private static volatile int gen;
    private static volatile HttpURLConnection koneksi;
    private static Thread pekerja;
    private static int idxKunci;
    private static boolean terbuka;

    private static int nomor;
    private static int total;
    private static int dijawab;
    private static int poin = 2;
    private static int targetPoin;
    private static int targetSoal;
    private static int langkah;
    private static int tungguAwal;
    private static int tungguCoba;
    private static int macet;

    private static String soal = "";
    private static String[] opsi = new String[0];

    private JcAiSolver() {
    }

    // ---------------------------------------------------------------- entry

    /** Toggles the pill. Called from BrowserApp.kode("11"). */
    public static void buka(Activity a, WebView w) {
        try {
            if (terbuka) {
                tutup();
                return;
            }
            if (a == null) {
                return;
            }
            akt = a;
            web = w != null ? w : cari(a.findViewById(android.R.id.content));
            pasang(a);
            terbuka = true;
            atur("Ready", HIJAU);
        } catch (Throwable t) {
            tutup();
        }
    }

    /** Called from BrowserApp.onDestroy - never leaves a thread or a view behind. */
    public static void lepas() {
        tutup();
    }

    // ------------------------------------------------------------- pill UI

    private static void pasang(Activity a) {
        float d = a.getResources().getDisplayMetrics().density;
        final LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(px(d, 12), 0, px(d, 4), 0);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(0xE6151A21);
        bg.setCornerRadius(px(d, 22));
        bg.setStroke(Math.max(1, (int) (d * 0.8f)), 0x40FFFFFF);
        root.setBackground(bg);
        root.setElevation(px(d, 10));

        titik = new View(a);
        LinearLayout.LayoutParams lpDot = new LinearLayout.LayoutParams(px(d, 9), px(d, 9));
        lpDot.rightMargin = px(d, 8);
        titik.setLayoutParams(lpDot);
        root.addView(titik);

        tvStatus = new TextView(a);
        tvStatus.setTextColor(0xFFE8EAED);
        tvStatus.setTextSize(11.0f);
        tvStatus.setSingleLine(true);
        tvStatus.setEllipsize(TextUtils.TruncateAt.END);
        tvStatus.setText("Ready");
        tvStatus.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        root.addView(tvStatus);

        tvPlay = new TextView(a);
        tvPlay.setText("\u25B6");
        tvPlay.setTextColor(0xFFF8FAFC);
        tvPlay.setTextSize(13.0f);
        tvPlay.setGravity(Gravity.CENTER);
        tvPlay.setLayoutParams(new LinearLayout.LayoutParams(px(d, 34), px(d, 34)));
        root.addView(tvPlay);

        TextView kill = new TextView(a);
        kill.setText("\u2715");
        kill.setTextColor(0xFFFF8A80);
        kill.setTextSize(14.0f);
        kill.setGravity(Gravity.CENTER);
        kill.setLayoutParams(new LinearLayout.LayoutParams(px(d, 32), px(d, 32)));
        root.addView(kill);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(d, 190), px(d, 44));
        root.setLayoutParams(lp);

        tvPlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                alih();
            }
        });
        kill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                tutup();
            }
        });
        root.setOnTouchListener(new View.OnTouchListener() {
            float dx;
            float dy;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = v.getX() - e.getRawX();
                        dy = v.getY() - e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float x = e.getRawX() + dx;
                        float y = e.getRawY() + dy;
                        ViewParent p = v.getParent();
                        if (p instanceof ViewGroup) {
                            ViewGroup g = (ViewGroup) p;
                            if (g.getWidth() > v.getWidth()) {
                                x = Math.max(0, Math.min(x, g.getWidth() - v.getWidth()));
                            }
                            if (g.getHeight() > v.getHeight()) {
                                y = Math.max(0, Math.min(y, g.getHeight() - v.getHeight()));
                            }
                        }
                        v.setX(x);
                        v.setY(y);
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.performClick();
                        return true;
                    default:
                        return false;
                }
            }
        });

        ViewGroup host = (ViewGroup) a.getWindow().getDecorView();
        host.addView(root);
        pill = root;

        root.post(new Runnable() {
            public void run() {
                int w = ((View) root.getParent()).getWidth();
                if (w <= 0) {
                    w = root.getResources().getDisplayMetrics().widthPixels;
                }
                root.setX(Math.max(0, w - root.getWidth() - px(root.getResources()
                        .getDisplayMetrics().density, 12)));
                root.setY(px(root.getResources().getDisplayMetrics().density, 92));
            }
        });
    }

    private static void setDot(int warna) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(warna);
        if (titik != null) {
            titik.setBackground(g);
        }
    }

    private static void atur(final String s, final int warna) {
        UI.post(new Runnable() {
            public void run() {
                if (tvStatus != null) {
                    tvStatus.setText(s);
                }
                setDot(warna);
            }
        });
    }

    private static void tutup() {
        jalan = false;
        gen++;
        batal();
        UI.removeCallbacksAndMessages(null);
        try {
            if (pill != null) {
                ViewParent p = pill.getParent();
                if (p instanceof ViewGroup) {
                    ((ViewGroup) p).removeView(pill);
                }
            }
        } catch (Throwable t) {
            // ignore
        }
        pill = null;
        tvStatus = null;
        tvPlay = null;
        titik = null;
        terbuka = false;
        nomor = 0;
        total = 0;
        dijawab = 0;
        langkah = 0;
        soal = "";
        opsi = new String[0];
        web = null;
        akt = null;
    }

    private static void batal() {
        try {
            if (koneksi != null) {
                koneksi.disconnect();
            }
        } catch (Throwable t) {
            // ignore
        }
        koneksi = null;
        try {
            if (pekerja != null) {
                pekerja.interrupt();
            }
        } catch (Throwable t) {
            // ignore
        }
        pekerja = null;
    }

    // ------------------------------------------------------------- controls

    private static void alih() {
        if (jalan) {
            jeda();
        } else {
            mulai();
        }
    }

    private static void jeda() {
        jalan = false;
        gen++;
        batal();
        UI.removeCallbacksAndMessages(null);
        if (tvPlay != null) {
            tvPlay.setText("\u25B6");
        }
        atur("Paused", KUNING);
    }

    private static void mulai() {
        if (akt == null || web == null) {
            atur("Error", MERAH);
            return;
        }
        if (kunci().isEmpty()) {
            mintaKunci();
            return;
        }
        mintaTarget();
    }

    private static void jalanMulai() {
        jalan = true;
        langkah = 0;
        macet = 0;
        if (tvPlay != null) {
            tvPlay.setText("\u2016");
        }
        final int g = ++gen;
        UI.post(new Runnable() {
            public void run() {
                langkah(g);
            }
        });
    }

    private static void mintaKunci() {
        final EditText e = new EditText(akt);
        e.setHint("sk-or-v1-... (pisah koma untuk banyak kunci)");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        new AlertDialog.Builder(akt)
                .setTitle("OpenRouter API key")
                .setView(e)
                .setCancelable(true)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        String s = e.getText().toString().trim();
                        if (s.length() > 20) {
                            akt.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                                    .edit().putString(PREF_KEYS, s).apply();
                        }
                        mulai();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Asks how many points the run should collect; empty target = every question. */
    private static void mintaTarget() {
        if (akt == null) {
            return;
        }
        SharedPreferences p = akt.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        poin = p.getInt(PREF_POIN, 2);
        targetPoin = p.getInt(PREF_TARGET, 0);

        LinearLayout box = new LinearLayout(akt);
        box.setOrientation(LinearLayout.VERTICAL);
        float d = akt.getResources().getDisplayMetrics().density;
        box.setPadding(px(d, 20), px(d, 8), px(d, 20), 0);

        TextView info = new TextView(akt);
        info.setText(total > 0
                ? ("Total soal terdeteksi: " + total + " (maks " + (total * poin) + " poin)")
                : "Total soal belum terdeteksi - akan dihitung saat soal pertama terbaca.");
        info.setTextSize(12.0f);
        info.setTextColor(0xFF444444);
        box.addView(info);

        TextView l1 = new TextView(akt);
        l1.setText("Poin per soal");
        l1.setTextSize(12.0f);
        l1.setPadding(0, px(d, 10), 0, 0);
        box.addView(l1);
        final EditText ePoin = new EditText(akt);
        ePoin.setInputType(InputType.TYPE_CLASS_NUMBER);
        ePoin.setText(String.valueOf(poin));
        box.addView(ePoin);

        TextView l2 = new TextView(akt);
        l2.setText("Target poin (kosong = semua soal)");
        l2.setTextSize(12.0f);
        l2.setPadding(0, px(d, 6), 0, 0);
        box.addView(l2);
        final EditText eTarget = new EditText(akt);
        eTarget.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (targetPoin > 0) {
            eTarget.setText(String.valueOf(targetPoin));
        }
        box.addView(eTarget);

        new AlertDialog.Builder(akt)
                .setTitle("Target auto-solve")
                .setView(box)
                .setCancelable(true)
                .setPositiveButton("Mulai", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        poin = angka(ePoin.getText().toString(), 2, 1, 1000);
                        targetPoin = angka(eTarget.getText().toString(), 0, 0, 1000000);
                        targetSoal = targetPoin > 0 ? (targetPoin + poin - 1) / poin : 0;
                        if (targetSoal > 0 && total > 0 && targetSoal > total) {
                            targetSoal = total;
                        }
                        try {
                            akt.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                                    .putInt(PREF_POIN, poin)
                                    .putInt(PREF_TARGET, targetPoin)
                                    .apply();
                        } catch (Throwable t) {
                            // ignore
                        }
                        jalanMulai();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------------------------------------------------------------- loop

    private static void langkah(final int g) {
        if (!jalan || g != gen) {
            return;
        }
        if (web == null) {
            henti("Error", MERAH);
            return;
        }
        if (langkah > 200) {
            henti("Done", HIJAU);
            return;
        }
        langkah++;
        atur(nomor > 0 ? ("Q" + nomor + "...") : "...", BIRU);
        web.evaluateJavascript(JS_BACA, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (jalan && g == gen) {
                    baca(v, g);
                }
            }
        });
    }

    private static void baca(String raw, int g) {
        try {
            Object o = new JSONTokener(raw).nextValue();
            if (!(o instanceof String)) {
                henti("Error", MERAH);
                return;
            }
            JSONObject j = new JSONObject((String) o);
            int n = j.optInt("n", 0);
            int t = j.optInt("t", 0);
            if (n > 0) {
                nomor = n;
            }
            if (t > 0) {
                total = t;
            }
            soal = j.optString("q", "");
            JSONArray arr = j.optJSONArray("o");
            if (arr != null) {
                String[] tmp = new String[arr.length()];
                for (int i = 0; i < arr.length(); i++) {
                    tmp[i] = arr.optString(i, "");
                }
                opsi = tmp;
            } else {
                opsi = new String[0];
            }
        } catch (Throwable t) {
            henti("Error", MERAH);
            return;
        }

        if (opsi.length < 2 || soal.length() < 3) {
            henti("Done", HIJAU);
            return;
        }
        if (targetSoal > 0 && dijawab >= targetSoal) {
            henti("Done " + dijawab + " soal", HIJAU);
            return;
        }
        atur(posisi(), BIRU);
        tanya(g);
    }

    private static String posisi() {
        String s = nomor > 0 ? ("Q" + nomor) : "Q?";
        if (total > 0) {
            s = s + "/" + total;
        }
        if (dijawab > 0) {
            s = s + " " + (dijawab * poin) + "pt";
        }
        return s;
    }

    private static void tanya(final int g) {
        final String prompt = susun(soal, opsi);
        pekerja = new Thread(new Runnable() {
            public void run() {
                String hasil;
                try {
                    hasil = kirimAi(prompt);
                } catch (Throwable t) {
                    hasil = null;
                }
                final String h = hasil;
                UI.post(new Runnable() {
                    public void run() {
                        if (!jalan || g != gen) {
                            return;
                        }
                        if (h == null) {
                            henti("Error", MERAH);
                            return;
                        }
                        pilih(h, g);
                    }
                });
            }
        });
        pekerja.start();
    }

    private static void pilih(String huruf, int g) {
        int idx = "ABCDE".indexOf(huruf.charAt(0));
        if (idx < 0 || idx >= opsi.length) {
            henti("Error", MERAH);
            return;
        }
        if (web == null) {
            henti("Error", MERAH);
            return;
        }
        web.evaluateJavascript(jsPilih(idx), null);
        dijawab++;
        atur(posisi() + " " + huruf, HIJAU);
        final int tunda = 400 + ACAK.nextInt(250);
        UI.postDelayed(new Runnable() {
            public void run() {
                if (jalan && g == gen) {
                    lanjut(g);
                }
            }
        }, tunda);
    }

    private static void lanjut(final int g) {
        if (targetSoal > 0 && dijawab >= targetSoal) {
            henti("Done " + dijawab + " soal", HIJAU);
            return;
        }
        if (web == null) {
            henti("Done", HIJAU);
            return;
        }
        web.evaluateJavascript(JS_NEXT, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (!jalan || g != gen) {
                    return;
                }
                boolean ok = v != null && v.indexOf("ok") >= 0;
                if (!ok || (targetSoal > 0 && dijawab >= targetSoal)) {
                    henti(targetSoal > 0 && dijawab >= targetSoal
                            ? ("Done " + dijawab + " soal") : "Done", HIJAU);
                    return;
                }
                atur("Next", BIRU);
                UI.postDelayed(new Runnable() {
                    public void run() {
                        if (jalan && g == gen) {
                            tunggu(g);
                        }
                    }
                }, 120);
            }
        });
    }

    private static void tunggu(final int g) {
        tungguAwal = nomor;
        tungguCoba = 0;
        tungguLagi(g);
    }

    private static void tungguLagi(final int g) {
        if (!jalan || g != gen) {
            return;
        }
        UI.postDelayed(new Runnable() {
            public void run() {
                if (!jalan || g != gen || web == null) {
                    return;
                }
                web.evaluateJavascript(JS_NOMOR, new ValueCallback<String>() {
                    public void onReceiveValue(String v) {
                        if (!jalan || g != gen) {
                            return;
                        }
                        int n = angkaJson(v);
                        if (n > 0 && n != tungguAwal) {
                            nomor = n;
                            macet = 0;
                            langkah(g);
                            return;
                        }
                        if (++tungguCoba >= 10) {
                            if (++macet >= 2) {
                                henti("Done", HIJAU);
                            } else {
                                langkah(g);
                            }
                            return;
                        }
                        tungguLagi(g);
                    }
                });
            }
        }, 160);
    }

    private static void henti(String s, int warna) {
        jalan = false;
        gen++;
        batal();
        if (tvPlay != null) {
            tvPlay.setText("\u25B6");
        }
        atur(s, warna);
    }

    // ------------------------------------------------------------- AI client

    private static final class Pindah extends Exception {
        Pindah(String m) {
            super(m);
        }
    }

    private static String kirimAi(String prompt) throws Exception {
        List<String> kk = kunci();
        if (kk.isEmpty()) {
            return null;
        }
        String badan = badan(prompt);
        int mulai = idxKunci % kk.size();
        Exception terakhir = null;
        for (int i = 0; i < kk.size(); i++) {
            int ki = (mulai + i) % kk.size();
            try {
                String h = sekali(kk.get(ki), badan);
                idxKunci = ki;
                return h;
            } catch (Pindah p) {
                terakhir = p;
            }
        }
        if (terakhir != null) {
            throw terakhir;
        }
        return null;
    }

    private static String sekali(String key, String badan) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        koneksi = c;
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(22000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("HTTP-Referer", REFERER);
            c.setRequestProperty("X-Title", TITLE);

            byte[] b = badan.getBytes("UTF-8");
            c.setFixedLengthStreamingMode(b.length);
            OutputStream out = c.getOutputStream();
            out.write(b);
            out.flush();
            out.close();

            int code = c.getResponseCode();
            if (code == 429 || code == 401 || code == 402 || code == 403) {
                drain(c);
                throw new Pindah("HTTP " + code);
            }
            String txt;
            if (code >= 400) {
                txt = baca(c.getErrorStream());
                throw new Exception("HTTP " + code + " " + kecil(txt));
            }
            txt = baca(c.getInputStream());
            String h = huruf(txt);
            if (h == null) {
                throw new Pindah("no letter");
            }
            return h;
        } finally {
            koneksi = null;
            try {
                c.disconnect();
            } catch (Throwable t) {
                // ignore
            }
        }
    }

    private static String badan(String prompt) throws Exception {
        JSONObject o = new JSONObject();
        JSONArray ms = new JSONArray();
        for (int i = 0; i < MODEL.length; i++) {
            ms.put(MODEL[i]);
        }
        o.put("models", ms);
        o.put("model", MODEL[0]);
        o.put("route", "fallback");
        o.put("temperature", 0);
        o.put("seed", 7);
        o.put("max_tokens", 8);
        // Free models are reasoning models by default: their thinking eats the token budget and
        // content comes back empty with finish_reason=length. Disabling it gives a direct letter.
        o.put("reasoning", new JSONObject().put("enabled", false));

        JSONArray msg = new JSONArray();
        msg.put(new JSONObject().put("role", "system").put("content", SISTEM));
        msg.put(new JSONObject().put("role", "user").put("content", prompt));
        o.put("messages", msg);
        return o.toString();
    }

    private static String huruf(String txt) throws Exception {
        JSONObject o = new JSONObject(txt);
        JSONArray ch = o.optJSONArray("choices");
        if (ch == null || ch.length() == 0) {
            return null;
        }
        JSONObject msg = ch.optJSONObject(0);
        if (msg == null) {
            return null;
        }
        JSONObject m = msg.optJSONObject("message");
        String c = m == null ? "" : m.optString("content", "");
        for (int i = 0; i < c.length(); i++) {
            char x = Character.toUpperCase(c.charAt(i));
            if (x < 'A' || x > 'E') {
                continue;
            }
            boolean kiri = i == 0 || !Character.isLetter(c.charAt(i - 1));
            boolean kanan = i + 1 >= c.length() || !Character.isLetter(c.charAt(i + 1));
            if (kiri && kanan) {
                return String.valueOf(x);
            }
        }
        for (int i = 0; i < c.length(); i++) {
            char x = Character.toUpperCase(c.charAt(i));
            if (x >= 'A' && x <= 'E') {
                return String.valueOf(x);
            }
        }
        return null;
    }

    private static String susun(String q, String[] o) {
        StringBuilder b = new StringBuilder(1200);
        b.append("Soal: ").append(potong(q, 900)).append('\n');
        for (int i = 0; i < o.length && i < 5; i++) {
            b.append((char) ('A' + i)).append(". ").append(potong(o[i], 200)).append('\n');
        }
        return b.toString();
    }

    private static String potong(String s, int n) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\n', ' ').trim();
        return t.length() <= n ? t : t.substring(0, n);
    }

    /** A usable key: long enough and not the placeholder left in the public source. */
    private static boolean nyata(String k) {
        return k.length() > 20 && k.indexOf("ISI_KEY_OPENROUTER") < 0;
    }

    private static List<String> kunci() {
        List<String> l = new ArrayList<String>();
        try {
            if (akt != null) {
                SharedPreferences p = akt.getSharedPreferences(PREF, Context.MODE_PRIVATE);
                String s = p.getString(PREF_KEYS, "");
                if (s != null && s.length() > 0) {
                    String[] arr = s.split(",");
                    for (int i = 0; i < arr.length; i++) {
                        String k = arr[i].trim();
                        if (nyata(k)) {
                            l.add(k);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            // ignore
        }
        if (l.isEmpty()) {
            for (int i = 0; i < KUNCI.length; i++) {
                String k = KUNCI[i].trim();
                if (nyata(k)) {
                    l.add(k);
                }
            }
        }
        return l;
    }

    private static String baca(InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
        }
        in.close();
        return new String(bos.toByteArray(), "UTF-8");
    }

    private static void drain(HttpURLConnection c) {
        try {
            InputStream in = c.getErrorStream();
            if (in != null) {
                baca(in);
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    private static String kecil(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\n', ' ').trim();
        return t.length() <= 160 ? t : t.substring(0, 160);
    }

    // ------------------------------------------------------------- utilities

    private static int px(float d, int dp) {
        return Math.max(1, (int) (d * dp));
    }

    private static int angka(String s, int def, int min, int max) {
        try {
            int v = Integer.parseInt(s.trim());
            if (v < min) {
                return def;
            }
            return Math.min(v, max);
        } catch (Throwable t) {
            return def;
        }
    }

    private static int angkaJson(String raw) {
        try {
            Object o = new JSONTokener(raw).nextValue();
            if (o instanceof Number) {
                return ((Number) o).intValue();
            }
            if (o instanceof String) {
                return Integer.parseInt(((String) o).trim());
            }
        } catch (Throwable t) {
            // ignore
        }
        return 0;
    }

    private static WebView cari(View v) {
        if (v instanceof WebView) {
            return (WebView) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                WebView w = cari(g.getChildAt(i));
                if (w != null) {
                    return w;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------- JS

    private static final String JS_VIS =
            "function vis(e){try{if(!e)return false;var r=e.getBoundingClientRect();"
                    + "if(r.width<3||r.height<3)return false;var s=window.getComputedStyle(e);"
                    + "return !(s.visibility==='hidden'||s.display==='none'||s.opacity==='0');}"
                    + "catch(x){return false;}}"
                    + "function tx(e){if(!e)return '';var t=e.innerText||e.textContent||'';"
                    + "return t.replace(/\\s+/g,' ').trim();}";

    private static final String JS_NOMOR =
            "(function(){try{var b=document.body?document.body.innerText:'';"
                    + "var i=b.indexOf('Soal nomor');if(i<0)i=b.toLowerCase().indexOf('soal nomor');"
                    + "if(i<0)return 0;var s=b.substring(i+10,i+34);var d='';"
                    + "for(var j=0;j<s.length;j++){var c=s.charAt(j);"
                    + "if(c>='0'&&c<='9'){d+=c;}else if(d.length>0){break;}}"
                    + "var n=parseInt(d,10);return isNaN(n)?0:n;}catch(e){return 0;}})()";

    private static final String JS_BACA =
            "(function(){try{" + JS_VIS
                    + "var b=document.body?document.body.innerText:'';"
                    + "var n=0;var i=b.indexOf('Soal nomor');"
                    + "if(i<0)i=b.toLowerCase().indexOf('soal nomor');"
                    + "if(i>=0){var s=b.substring(i+10,i+34);var d='';"
                    + "for(var j=0;j<s.length;j++){var c=s.charAt(j);"
                    + "if(c>='0'&&c<='9'){d+=c;}else if(d.length>0){break;}}"
                    + "var pn=parseInt(d,10);if(!isNaN(pn))n=pn;}"
                    // total question count: "dari N", "N soal", or the highest sidebar number
                    + "var t=0;var md=b.match(/dari\\s+([0-9]{1,3})/i);"
                    + "if(md){t=parseInt(md[1],10);}"
                    + "if(!t){var m2=b.match(/([0-9]{1,3})\\s*soal/i);if(m2){t=parseInt(m2[1],10);}}"
                    + "if(!t){var els=document.querySelectorAll('a,button,li,td');"
                    + "for(var z=0;z<els.length;z++){var zt=tx(els[z]);"
                    + "if(zt.length>0&&zt.length<4){var v=parseInt(zt,10);"
                    + "if(!isNaN(v)&&v>t&&v<=300)t=v;}}}"
                    // options: radio/checkbox inputs first
                    + "var ins=[].slice.call(document.querySelectorAll('input[type=radio],input[type=checkbox]'))"
                    + ".filter(function(x){return !x.disabled;});"
                    + "var vi=ins.filter(function(x){return vis(x)||vis(x.parentElement);});"
                    + "if(vi.length>1)ins=vi;"
                    + "var ops=[];"
                    + "function bersih(t){t=t.replace(/\\s+/g,' ').trim();"
                    + "if(t.length>1&&'ABCDEabcde'.indexOf(t.charAt(0))>=0"
                    + "&&(t.charAt(1)==='.'||t.charAt(1)===')'||t.charAt(1)===' ')){"
                    + "t=t.substring(t.charAt(1)===' '?1:2).trim();}return t;}"
                    + "if(ins.length>=2){for(var k=0;k<ins.length&&k<5;k++){var x=ins[k];"
                    + "var lab=null;if(x.id){try{lab=document.querySelector('label[for='+JSON.stringify(x.id)+']');}catch(e){}}"
                    + "if(!lab&&x.closest)lab=x.closest('label');"
                    + "var ot=lab?tx(lab):'';"
                    + "if(!ot&&x.parentElement){ot=tx(x.parentElement);}"
                    + "if(!ot){ot=tx(x.nextSibling&&x.nextSibling.nodeType===3?x.nextSibling.parentElement:null);}"
                    + "ops.push(bersih(ot));}}"
                    // fallback: text lines "A. ..." up to "RAGU"
                    + "if(ops.length<2){var lines=(b.indexOf('Soal nomor')>=0?b.substring(b.indexOf('Soal nomor')):b).split('\\n');"
                    + "var mulai=-1;for(var j2=0;j2<lines.length;j2++){var t2=lines[j2].replace(/\\s+/g,' ').trim();"
                    + "if(t2.length<=3&&t2.charAt(0)==='A'&&(t2.charAt(1)==='.'||t2.charAt(1)===')')){mulai=j2;break;}}"
                    + "if(mulai>=0){var cur='';for(var j3=mulai;j3<lines.length;j3++){"
                    + "var t3=lines[j3].replace(/\\s+/g,' ').trim();if(!t3)continue;"
                    + "var c0=t3.charAt(0);"
                    + "if(t3.length<=3&&'ABCDE'.indexOf(c0)>=0&&(t3.charAt(1)==='.'||t3.charAt(1)===')')){"
                    + "if(cur)ops.push(bersih(cur));cur='';continue;}"
                    + "var low=t3.toLowerCase();"
                    + "if(low.indexOf('ragu')===0||low.indexOf('sebelumnya')===0)break;"
                    + "cur=cur?(cur+' '+t3):t3;}"
                    + "if(cur)ops.push(bersih(cur));}}"
                    + "ops=ops.filter(function(o){return o&&o.length>0;});"
                    + "if(ops.length>5)ops=ops.slice(0,5);"
                    // question text: after the font-size row, before option A
                    + "var q='';var src=b.indexOf('Soal nomor')>=0?b.substring(b.indexOf('Soal nomor')):b;"
                    + "var f=src.indexOf('Ukuran font soal');"
                    + "if(f>=0){src=src.substring(f);var nl=src.indexOf('\\n');if(nl>0)src=src.substring(nl);}"
                    + "var ql=src.split('\\n');var out=[];"
                    + "for(var j4=0;j4<ql.length;j4++){var t4=ql[j4].replace(/\\s+/g,' ').trim();if(!t4)continue;"
                    + "var c4=t4.charAt(0);"
                    + "if('ABCDE'.indexOf(c4)>=0&&(t4.charAt(1)==='.'||t4.charAt(1)===')')&&(t4.length<=3||t4.charAt(2)===' '||t4.charAt(2)==='\\t'))break;"
                    + "var lo4=t4.toLowerCase();"
                    + "if(lo4.indexOf('ragu')===0||lo4.indexOf('sebelumnya')===0)break;"
                    + "out.push(t4);}"
                    + "q=out.join(' ').trim();"
                    + "return JSON.stringify({n:n,t:t,q:q,o:ops});"
                    + "}catch(e){return JSON.stringify({n:0,t:0,q:'',o:[],e:''+e});}})()";

    private static String jsPilih(int idx) {
        return "(function(i){try{" + JS_VIS
                + "var ins=[].slice.call(document.querySelectorAll('input[type=radio],input[type=checkbox]'))"
                + ".filter(function(x){return !x.disabled;});"
                + "var vi=ins.filter(function(x){return vis(x)||vis(x.parentElement);});"
                + "if(vi.length>1)ins=vi;"
                + "var x=ins[i];"
                + "if(x){var lab=null;"
                + "if(x.id){try{lab=document.querySelector('label[for='+JSON.stringify(x.id)+']');}catch(e){}}"
                + "if(!lab&&x.closest)lab=x.closest('label');"
                + "var t=lab||x.parentElement||x;"
                + "try{t.click();}catch(e){}"
                + "if(!x.checked){try{x.checked=true;}catch(e){}"
                + "try{x.dispatchEvent(new Event('input',{bubbles:true}));}catch(e){}"
                + "try{x.dispatchEvent(new Event('change',{bubbles:true}));}catch(e){}}"
                + "return 'ok';}"
                + "var ch='ABCDE'.charAt(i);var all=[].slice.call(document.querySelectorAll('div,li,tr,td,label,span,p,a'));"
                + "var best=null;var bestLen=99999;"
                + "for(var j=0;j<all.length;j++){var e=all[j];if(!vis(e))continue;"
                + "var t2=tx(e);if(t2.length<2||t2.length>600)continue;"
                + "if(t2.charAt(0)!==ch)continue;var c2=t2.charAt(1);"
                + "if(c2!=='.'&&c2!==')'&&c2!==' ')continue;"
                + "if(t2.length<bestLen){bestLen=t2.length;best=e;}}"
                + "if(!best)return 'x';"
                + "try{best.click();}catch(e){}"
                + "return 'ok';"
                + "}catch(e){return 'x';}})( "
                + idx + " )";
    }

    private static final String JS_NEXT =
            "(function(){try{" + JS_VIS
                    + "function rgb(s){if(!s)return null;var c=s.indexOf('(');if(c<0)return null;"
                    + "var p=s.substring(c+1,s.indexOf(')',c)).split(',');if(p.length<3)return null;"
                    + "var r=parseInt(p[0],10),g=parseInt(p[1],10),b=parseInt(p[2],10);"
                    + "if(isNaN(r)||isNaN(g)||isNaN(b))return null;return [r,g,b];}"
                    + "var all=[].slice.call(document.querySelectorAll('button,a,[role=button],input[type=button],input[type=submit],[onclick],div,span'));"
                    + "var ragu=null,raguA=1e9,next=null,nextA=1e9,best=null,bestL=-1,bestD=9999;"
                    + "for(var i=0;i<all.length;i++){var e=all[i];if(!vis(e))continue;"
                    + "var t=tx(e).toLowerCase();if(t.length>40)continue;"
                    // a parent row also contains the word "ragu": keep the smallest match so the
                    // anchor is the button itself, not the container (container -> left>=right fails)
                    + "if(t.indexOf('ragu')>=0){var rq=e.getBoundingClientRect();var aq=rq.width*rq.height;"
                    + "if(aq<raguA){raguA=aq;ragu=e;}continue;}"
                    + "if(t.indexOf('selesai')>=0||t.indexOf('akhiri')>=0||t.indexOf('kumpul')>=0"
                    + "||t.indexOf('submit')>=0||t.indexOf('keluar')>=0||t.indexOf('logout')>=0)continue;"
                    + "if(t.indexOf('selanjutnya')>=0||t.indexOf('berikutnya')>=0"
                    + "||t.indexOf('lanjut')>=0||t.indexOf('next')>=0){var rc=e.getBoundingClientRect();"
                    + "var ac=rc.width*rc.height;if(ac<nextA){nextA=ac;next=e;}}}"
                    + "var rr=ragu?ragu.getBoundingClientRect():null;"
                    + "for(var j=0;j<all.length;j++){var e2=all[j];if(!vis(e2))continue;"
                    + "var r2=e2.getBoundingClientRect();"
                    + "if(r2.width<24||r2.width>240||r2.height<20||r2.height>150)continue;"
                    + "var bg=rgb(window.getComputedStyle(e2).backgroundColor);if(!bg)continue;"
                    + "if(!(bg[2]>110&&bg[2]>bg[0]+25&&bg[2]>=bg[1]))continue;"
                    + "if(rr){var dy=Math.abs((r2.top+r2.height/2)-(rr.top+rr.height/2));"
                    + "if(dy>70||r2.left<rr.right)continue;"
                    + "if(dy<bestD||(dy===bestD&&r2.left>bestL)){best=e2;bestL=r2.left;bestD=dy;}}"
                    + "else{if(r2.top>window.innerHeight*0.35&&r2.left>bestL){best=e2;bestL=r2.left;}}}"
                    + "var tgt=next||best;if(!tgt)return 'x';"
                    + "try{tgt.click();}catch(e){}return 'ok';"
                    + "}catch(e){return 'x';}})()";
}
