package com.jcomdroid_universal.jh;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private static final String PREF_VERIF = "verif";

    private static final String ENDPOINT = "https://openrouter.ai/api/v1/chat/completions";
    private static final String GEMINI = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String REFERER = "https://jcom-v1.local";
    private static final String TITLE = "JCOM v1";

    /**
     * One correct option only: the exam is pilihan ganda biasa, A-E. The model must answer with
     * a single letter and nothing else, so no explanation text can leak into the parser.
     */
    private static final String SISTEM = "You are an Indonesian SMA exam solver. The question has "
            + "exactly ONE correct option. Reply with exactly one uppercase letter A, B, C, D or E "
            + "and nothing else: no second letter, no punctuation, no explanation, no restating "
            + "the question.";

    /** Second pass: re-read the question and audit the proposed answer. */
    private static final String SISTEM_VERIF = "You are a meticulous Indonesian exam checker. "
            + "Read the question, the options and a proposed answer. Check every proposed letter "
            + "against the question and add any correct option that was missed, remove any that "
            + "are wrong. Reply ONLY with the final correct letters, comma separated, ascending, "
            + "for example A,C,D. If exactly one option is correct, reply with one letter.";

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
     * Gemini model fallback ladder, cheapest first. Google retires model ids and new API keys
     * cannot call the older ones ("no longer available to new users"), so this list is only a
     * fallback: {@link #modelList(String)} asks the API which models the key may actually use.
     */
    private static final String[] GMODEL = {
            "gemini-flash-lite-latest",
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.0-flash-lite",
            "gemini-2.0-flash"
    };

    /** Models per key, discovered once from GET /v1beta/models and reused. */
    private static final Map<String, String[]> MODEL_CACHE = new HashMap<String, String[]>();

    /**
     * The models this key can really call. Asking the API is what makes the app survive a model
     * being retired or withheld from new accounts; the static ladder is used only if listing
     * fails (offline, 429, blocked).
     */
    private static String[] modelList(String key) {
        String[] ada;
        synchronized (MODEL_CACHE) {
            ada = MODEL_CACHE.get(key);
        }
        if (ada != null) {
            return ada;
        }
        String[] hasil = GMODEL;
        try {
            JSONObject o = new JSONObject(ambilModel(GEMINI + "?key=" + key));
            JSONArray arr = o.optJSONArray("models");
            final List<String> urut = new ArrayList<String>();
            for (int i = 0; arr != null && i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m == null) {
                    continue;
                }
                String nama = m.optString("name", "");
                if (nama.startsWith("models/")) {
                    nama = nama.substring(7);
                }
                if (!nama.startsWith("gemini") || !bisaTeks(m)) {
                    continue;
                }
                if (nama.indexOf("embedding") >= 0 || nama.indexOf("-tts") >= 0
                        || nama.indexOf("image") >= 0 || nama.indexOf("aqa") >= 0
                        || nama.indexOf("-live") >= 0 || nama.indexOf("transcribe") >= 0
                        || nama.indexOf("computer-use") >= 0 || nama.indexOf("robotics") >= 0
                        || nama.indexOf("nano-banana") >= 0 || nama.indexOf("omni") >= 0
                        || nama.indexOf("customtools") >= 0) {
                    continue;
                }
                urut.add(nama);
            }
            if (urut.size() > 0) {
                urutModel(urut);
                hasil = urut.toArray(new String[urut.size()]);
            }
        } catch (Throwable t) {
            hasil = GMODEL;
        }
        if (hasil != GMODEL) {
            // only remember a real answer: a temporary 429 must not freeze the fallback list
            synchronized (MODEL_CACHE) {
                MODEL_CACHE.put(key, hasil);
            }
        }
        return hasil;
    }

    private static boolean bisaTeks(JSONObject m) {
        JSONArray met = m.optJSONArray("supportedGenerationMethods");
        for (int i = 0; met != null && i < met.length(); i++) {
            if ("generateContent".equals(met.optString(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Cheap and current first: the rolling `-latest` lite alias, then lite, then flash, then the
     * rest; newer versions before older; stable before preview.
     */
    private static void urutModel(List<String> l) {
        Collections.sort(l, new Comparator<String>() {
            public int compare(String a, String b) {
                int ka = kelasModel(a);
                int kb = kelasModel(b);
                if (ka != kb) {
                    return ka - kb;
                }
                int va = versiModel(a);
                int vb = versiModel(b);
                if (va != vb) {
                    return vb - va;
                }
                boolean pa = pratilik(a);
                boolean pb = pratilik(b);
                if (pa != pb) {
                    return pa ? 1 : -1;
                }
                return a.compareTo(b);
            }
        });
    }

    private static int kelasModel(String m) {
        if ("gemini-flash-lite-latest".equals(m)) {
            return 0;
        }
        if (m.indexOf("lite") >= 0) {
            return 1;
        }
        if (m.indexOf("flash") >= 0) {
            return 2;
        }
        return 3;
    }

    private static boolean pratilik(String m) {
        return m.indexOf("preview") >= 0 || m.indexOf("experimental") >= 0;
    }

    /** "gemini-3.5-flash" -> 35, "gemini-flash-lite-latest" -> 999, unknown -> 0. */
    private static int versiModel(String m) {
        if (m.indexOf("latest") >= 0) {
            return 999;
        }
        int i = m.indexOf("gemini-");
        if (i < 0) {
            return 0;
        }
        int mulai = i + 7;
        int akhir = m.indexOf('-', mulai);
        String v = akhir > mulai ? m.substring(mulai, akhir) : m.substring(mulai);
        int titik = v.indexOf('.');
        try {
            if (titik > 0) {
                return Integer.parseInt(v.substring(0, titik)) * 10
                        + Integer.parseInt(v.substring(titik + 1));
            }
            return Integer.parseInt(v) * 10;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Plain GET, not tracked by `koneksi` so it cannot be aborted by tutup(). */
    private static String ambilModel(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestMethod("GET");
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code >= 400) {
                drain(c);
                throw new Exception("HTTP " + code);
            }
            return baca(c.getInputStream());
        } finally {
            try {
                c.disconnect();
            } catch (Throwable t) {
                // ignore
            }
        }
    }

    /**
     * Default keys. The runtime dialog (prefs "jc_ai"/"keys") overrides these.
     * Placeholder only: never commit a live key (GitHub push protection rejects it).
     * Replace before building, or enter a key at runtime when the solver asks.
     */
    private static final String[] KUNCI = {
            "sk-or-v1-ISI_KEY_OPENROUTER_KAMU"
    };

    private static final int HIJAU = 0xCC30D158;
    private static final int BIRU = 0xFF0A84FF;
    private static final int MERAH = 0xFFFF453A;
    private static final int KUNING = 0xFFFFD60A;
    private static final int ABU = 0xFF8E8E93;

    // ---- Apple dark vibrancy glass: stealthy, crisp at low brightness ----
    private static final int KACA = 0x82161618;       // iOS dark glass @51%
    private static final int RIM_ATAS = 0x16FFFFFF;   // hairline rim top @9%
    private static final int RIM_BAWAH = 0x05FFFFFF;  // hairline rim bottom @2%
    private static final int GARIS = 0x0CFFFFFF;      // inner specular @5%
    private static final int T_UTAMA = 0xFFF2F2F7;
    private static final int T_BADAN = 0xFFE5E5EA;
    private static final int T_REDUP = 0xFF8E8E93;
    private static final int T_SUB = 0xFFD1D1D6;
    private static final int AKSI = 0xE6FFFFFF;       // primary action @90%
    private static final int AKSI_TEKS = 0xFF0A0A0C;
    private static final int SEKUNDER = 0x14FFFFFF;   // secondary @8%
    private static final int SEKUNDER_RIM = 0x1FFFFFFF;
    private static final int KOLOM = 0x4D000000;      // recessed input @30%
    private static final int BAHAYA = 0x2EFF453A;     // danger fill @18%
    private static final int BAHAYA_RIM = 0x59FF453A;
    private static final int BAHAYA_TEKS = 0xFFFF6961;

    private static final String PREF_BALL = "ball";
    private static final String PREF_BALL_X = "ball_x";
    private static final String PREF_BALL_Y = "ball_y";

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Random ACAK = new Random();
    private static final String LOGFILE = "jc_answers.txt";

    private static Activity akt;
    private static WebView web;
    private static View pill;
    private static TextView tvStatus;
    private static TextView tvPlay;
    private static View titik;
    private static TextView tvSub;
    private static TextView tombolStop;
    private static View bola;
    private static ValueAnimator denyut;
    private static float[] chatAsal;
    private static Bitmap kacaBm;

    private static volatile boolean jalan;
    private static volatile int gen;
    private static volatile HttpURLConnection koneksi;
    private static Thread pekerja;
    private static int idxKunci;
    private static boolean terbuka;

    private static int nomor;
    private static long mulaiTanya;
    private static StringBuilder kumpul;
    private static String kumpulLalu = "";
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

    // ------------------------------------------------------------- glass kit

    /**
     * Rounded liquid-glass layer: translucent fill, a vertical rim gradient (GradientDrawable
     * cannot do a gradient stroke), a 0.5dp inner hairline and a soft specular sheen clipped to
     * the upper 22%. One drawable is reused by the chat panel, the setup dialog, the running pill
     * and the quick-ask ball.
     */
    static final class LiquidGlass extends Drawable {
        private final float d;
        private final Paint isi = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tepi = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint garis = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint kilau = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final RectF tmp = new RectF();
        private int warnaIsi = KACA;
        private int warnaAtas = RIM_ATAS;
        private int warnaBawah = RIM_BAWAH;
        private float radius;
        private float alpha = 1f;
        private int lebar;
        private int tinggi;

        LiquidGlass(float density, int radiusPx) {
            d = density;
            radius = radiusPx;
            tepi.setStyle(Paint.Style.STROKE);
            tepi.setStrokeWidth(Math.max(1f, d));
            garis.setStyle(Paint.Style.STROKE);
            garis.setStrokeWidth(Math.max(0.5f, d * 0.5f));
            kilau.setStyle(Paint.Style.FILL);
        }

        void setRadius(float radiusPx) {
            radius = radiusPx;
            lebar = 0;
            invalidateSelf();
        }

        void setFill(int warna) {
            warnaIsi = warna;
            lebar = 0;
            invalidateSelf();
        }

        void setRim(int atas, int bawah) {
            warnaAtas = atas;
            warnaBawah = bawah;
            lebar = 0;
            invalidateSelf();
        }

        private int a(int warna) {
            int al = Math.round(((warna >>> 24) & 0xff) * alpha);
            return (al << 24) | (warna & 0xffffff);
        }

        public void setAlpha(int nilai) {
            alpha = Math.max(0f, Math.min(1f, nilai / 255f));
            lebar = 0;
            invalidateSelf();
        }

        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }

        public void setColorFilter(android.graphics.ColorFilter cf) {
            isi.setColorFilter(cf);
            tepi.setColorFilter(cf);
            garis.setColorFilter(cf);
            kilau.setColorFilter(cf);
            invalidateSelf();
        }

        public void draw(Canvas c) {
            r.set(getBounds());
            float w = r.width();
            float h = r.height();
            if (w <= 1f || h <= 1f) {
                return;
            }
            if (lebar != (int) w || tinggi != (int) h) {
                lebar = (int) w;
                tinggi = (int) h;
                float sheen = r.top + h * 0.22f;
                tepi.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                        a(warnaAtas), a(warnaBawah), Shader.TileMode.CLAMP));
                kilau.setShader(new LinearGradient(0, r.top, 0, sheen,
                        a(0x2EFFFFFF), 0x00FFFFFF, Shader.TileMode.CLAMP));
            }
            isi.setStyle(Paint.Style.FILL);
            isi.setColor(a(warnaIsi));
            c.drawRoundRect(r, radius, radius, isi);

            float sw = Math.max(1f, d);
            tmp.set(r);
            tmp.inset(sw / 2f, sw / 2f);
            float rr = Math.max(0f, radius - sw / 2f);
            c.drawRoundRect(tmp, rr, rr, tepi);

            float inset = d * 1.5f;
            tmp.set(r);
            tmp.inset(inset, inset);
            garis.setColor(a(GARIS));
            float rg = Math.max(0f, radius - inset);
            c.drawRoundRect(tmp, rg, rg, garis);

            c.save();
            c.clipRect(r.left, r.top, r.right, r.top + h * 0.22f);
            c.drawRoundRect(r, radius, radius, kilau);
            c.restore();
        }
    }

    /** Recessed numeric input used by the target dialog. */
    private static EditText kolom(Activity a, float d, String isi) {
        EditText e = new EditText(a);
        GradientDrawable g = new GradientDrawable();
        g.setColor(KOLOM);
        g.setCornerRadius(px(d, 12));
        g.setStroke(Math.max(1, (int) (d * 0.5f)), SEKUNDER_RIM);
        e.setBackground(g);
        e.setTextSize(14.0f);
        e.setTextColor(T_UTAMA);
        e.setHintTextColor(T_REDUP);
        e.setPadding(px(d, 12), px(d, 10), px(d, 12), px(d, 10));
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setSingleLine(true);
        if (isi != null && isi.length() > 0) {
            e.setText(isi);
        }
        return e;
    }

    /** Pill button, >= 44dp tall, names its outcome. */
    private static TextView tombol(Activity a, float d, String teks, boolean utama) {
        TextView t = new TextView(a);
        t.setText(teks);
        t.setTextSize(13.0f);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT, utama ? Typeface.BOLD : Typeface.NORMAL);
        t.setTextColor(utama ? AKSI_TEKS : T_SUB);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(d, 22));
        g.setColor(utama ? AKSI : SEKUNDER);
        if (!utama) {
            g.setStroke(Math.max(1, (int) (d * 0.5f)), SEKUNDER_RIM);
        }
        t.setBackground(g);
        t.setPadding(px(d, 18), 0, px(d, 18), 0);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, px(d, 44)));
        return t;
    }

    /** Existing state strings, mapped onto the running HUD copy. */
    private static String hud(String s) {
        if (s == null) {
            return "";
        }
        if (s.startsWith("Q")) {
            int n = nomor > 0 ? nomor : 1;
            return "Solving... (" + n + "/" + (total > 0 ? String.valueOf(total) : "?") + ")";
        }
        if (s.startsWith("Done")) {
            return "Selesai " + dijawab + " soal";
        }
        if ("Ready".equals(s)) {
            return "Siap";
        }
        if ("Paused".equals(s)) {
            return "Jeda";
        }
        return s;
    }

    private static String subTarget() {
        return targetPoin > 0 ? ("Target: " + targetPoin + " pts") : "Target: Semua soal";
    }

    private static float bagi(float f) {
        return f < 0f ? 0f : (f > 1f ? 1f : f);
    }

    private static boolean animasiMati(Activity a) {
        try {
            return Settings.Global.getFloat(a.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------- pulse / morph

    /** 10dp dot breath: alpha 1 -> 0.45 -> 1, 1400ms, REVERSE. Stopped in henti(). */
    private static void mulaiDenyut() {
        hentikanDenyut();
        if (titik == null) {
            return;
        }
        denyut = ValueAnimator.ofFloat(1f, 0.45f);
        denyut.setDuration(1400);
        denyut.setRepeatMode(ValueAnimator.REVERSE);
        denyut.setRepeatCount(ValueAnimator.INFINITE);
        denyut.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator v) {
                if (titik != null) {
                    titik.setAlpha(((Float) v.getAnimatedValue()).floatValue());
                }
            }
        });
        denyut.start();
    }

    private static void hentikanDenyut() {
        if (denyut != null) {
            try {
                denyut.cancel();
            } catch (Throwable t) {
                // ignore
            }
            denyut = null;
        }
        if (titik != null) {
            titik.setAlpha(1f);
        }
    }

    /** Setup -> running: 320ms scale/alpha morph, overshoot on the scale only. */
    private static void morphPil() {
        if (pill == null || akt == null || animasiMati(akt)) {
            return;
        }
        final View p = pill;
        p.setPivotX(p.getWidth() / 2f);
        p.setPivotY(p.getHeight() / 2f);
        p.setScaleX(0.9f);
        p.setScaleY(0.9f);
        p.setAlpha(0.5f);
        ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(320);
        an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            private final OvershootInterpolator lentur = new OvershootInterpolator(1.1f);

            public void onAnimationUpdate(ValueAnimator v) {
                float f = ((Float) v.getAnimatedValue()).floatValue();
                float skala = 0.9f + 0.1f * lentur.getInterpolation(f);
                p.setScaleX(skala);
                p.setScaleY(skala);
                p.setAlpha(0.5f + 0.5f * f);
            }
        });
        an.start();
    }

    // -------------------------------------------------------- blurred backdrop

    /**
     * Honest backdrop: a PixelCopy snapshot of the window, downscaled 1/6 and drawn centre-crop
     * under the panel fill. API 31+ blurs the snapshot with a RenderEffect; 26-30 box-blurs the
     * bitmap in Java. Never per frame, never the live WebView.
     */
    private static void isiKaca(final Activity a, final ImageView kaca, final float d) {
        if (a == null || kaca == null) {
            return;
        }
        try {
            ActivityManager am = (ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null && am.isLowRamDevice()) {
                return;
            }
        } catch (Throwable t) {
            // no ActivityManager: still try the snapshot
        }
        try {
            final View akar = a.getWindow().getDecorView();
            final int w = akar.getWidth();
            final int h = akar.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            final Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            PixelCopy.request(a.getWindow(), bm, new PixelCopy.OnPixelCopyFinishedListener() {
                public void onPixelCopyFinished(int hasil) {
                    if (hasil != PixelCopy.SUCCESS) {
                        bm.recycle();
                        return;
                    }
                    Bitmap kecil;
                    try {
                        int nw = Math.max(1, w / 6);
                        int nh = Math.max(1, h * nw / w);
                        kecil = Bitmap.createScaledBitmap(bm, nw, nh, true);
                    } catch (Throwable t) {
                        kecil = bm;
                    }
                    if (kecil != bm) {
                        bm.recycle();
                    }
                    Bitmap tampil;
                    if (Build.VERSION.SDK_INT >= 31) {
                        tampil = kecil;
                    } else {
                        tampil = kotakBlur(kecil, 3);
                    }
                    if (kacaBm != null && kacaBm != tampil) {
                        kacaBm.recycle();
                    }
                    kacaBm = tampil;
                    kaca.setImageBitmap(tampil);
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            kaca.setRenderEffect(RenderEffect.createBlurEffect(
                                    24f, 24f, Shader.TileMode.CLAMP));
                        } catch (Throwable t) {
                            // the upscaled snapshot alone already reads as frosted
                        }
                    }
                }
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            // PixelCopy refused: plain fill + rim, which still looks intentional
        }
    }

    /** Three-pass box blur for API 26-30, where RenderEffect does not exist. */
    private static Bitmap kotakBlur(Bitmap src, int radius) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] a = new int[w * h];
        int[] b = new int[w * h];
        src.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) {
            blurBaris(a, b, w, h, radius);
            blurKolom(b, a, w, h, radius);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(a, 0, w, 0, 0, w, h);
        src.recycle();
        return out;
    }

    private static void blurBaris(int[] in, int[] out, int w, int h, int r) {
        for (int y = 0; y < h; y++) {
            int baris = y * w;
            for (int x = 0; x < w; x++) {
                int sr = 0;
                int sg = 0;
                int sb = 0;
                int n = 0;
                int dari = Math.max(0, x - r);
                int sampai = Math.min(w - 1, x + r);
                for (int i = dari; i <= sampai; i++) {
                    int c = in[baris + i];
                    sr += (c >> 16) & 0xff;
                    sg += (c >> 8) & 0xff;
                    sb += c & 0xff;
                    n++;
                }
                out[baris + x] = 0xFF000000 | ((sr / n) << 16) | ((sg / n) << 8) | (sb / n);
            }
        }
    }

    private static void blurKolom(int[] in, int[] out, int w, int h, int r) {
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int sr = 0;
                int sg = 0;
                int sb = 0;
                int n = 0;
                int dari = Math.max(0, y - r);
                int sampai = Math.min(h - 1, y + r);
                for (int i = dari; i <= sampai; i++) {
                    int c = in[i * w + x];
                    sr += (c >> 16) & 0xff;
                    sg += (c >> 8) & 0xff;
                    sb += c & 0xff;
                    n++;
                }
                out[y * w + x] = 0xFF000000 | ((sr / n) << 16) | ((sg / n) << 8) | (sb / n);
            }
        }
    }

    // ------------------------------------------------------------- quick-ask ball

    /** Code 16: show the ball again and remember that it is wanted. */
    public static void bola(Activity a, WebView w) {
        if (a == null) {
            return;
        }
        siap(a, w);
        try {
            a.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putBoolean(PREF_BALL, true).apply();
        } catch (Throwable t) {
            // ignore
        }
        pasangBola(a);
    }

    /** 44dp glass ball: tap = code 13, drag = move + persist, long-press = hide. */
    private static void pasangBola(final Activity a) {
        if (bola != null || a == null) {
            return;
        }
        final float d = a.getResources().getDisplayMetrics().density;
        final TextView b = new TextView(a);
        b.setText("\u2726");
        b.setTextSize(18.0f);
        b.setTextColor(T_UTAMA);
        b.setGravity(Gravity.CENTER);
        b.setBackground(new LiquidGlass(d, px(d, 22)));
        b.setElevation(px(d, 10));
        b.setLayoutParams(new FrameLayout.LayoutParams(px(d, 44), px(d, 44)));

        b.setOnTouchListener(new View.OnTouchListener() {
            float dx;
            float dy;
            float x0;
            float y0;
            boolean geser;
            boolean tahan;
            final Runnable lama = new Runnable() {
                public void run() {
                    tahan = true;
                    sembunyiBola();
                }
            };

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = v.getX() - e.getRawX();
                        dy = v.getY() - e.getRawY();
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        geser = false;
                        tahan = false;
                        UI.postDelayed(lama, 550);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        if (!geser && Math.abs(e.getRawX() - x0) + Math.abs(e.getRawY() - y0)
                                > px(d, 6)) {
                            geser = true;
                            UI.removeCallbacks(lama);
                        }
                        if (geser) {
                            letakBola(v, e.getRawX() + dx, e.getRawY() + dy);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        UI.removeCallbacks(lama);
                        if (geser) {
                            simpanBola(a, v);
                        } else if (!tahan) {
                            salinKeAi(a, web);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        ViewGroup host = (ViewGroup) a.getWindow().getDecorView();
        host.addView(b);
        bola = b;

        b.post(new Runnable() {
            public void run() {
                ViewParent p = b.getParent();
                int gw = b.getResources().getDisplayMetrics().widthPixels;
                int gh = b.getResources().getDisplayMetrics().heightPixels;
                if (p instanceof ViewGroup) {
                    gw = ((ViewGroup) p).getWidth();
                    gh = ((ViewGroup) p).getHeight();
                }
                SharedPreferences sp = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
                int sx = sp.getInt(PREF_BALL_X, -1);
                int sy = sp.getInt(PREF_BALL_Y, -1);
                if (sx < 0 || sy < 0) {
                    b.setX(Math.max(0, gw - b.getWidth() - px(d, 12)));
                    b.setY(Math.max(0, gh * 0.40f));
                } else {
                    b.setX(Math.max(0, Math.min(sx, gw - b.getWidth())));
                    b.setY(Math.max(0, Math.min(sy, gh - b.getHeight())));
                }
            }
        });
    }

    private static void letakBola(View v, float x, float y) {
        ViewParent p = v.getParent();
        int gw = 0;
        int gh = 0;
        if (p instanceof ViewGroup) {
            gw = ((ViewGroup) p).getWidth();
            gh = ((ViewGroup) p).getHeight();
        }
        if (gw > 0) {
            x = Math.max(0, Math.min(x, gw - v.getWidth()));
        }
        if (gh > 0) {
            y = Math.max(0, Math.min(y, gh - v.getHeight()));
        }
        v.setX(x);
        v.setY(y);
    }

    private static void simpanBola(Activity a, View v) {
        try {
            a.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putInt(PREF_BALL_X, Math.round(v.getX()))
                    .putInt(PREF_BALL_Y, Math.round(v.getY()))
                    .apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    /** Long-press: hide and remember, code 16 brings it back. */
    private static void sembunyiBola() {
        if (bola == null) {
            return;
        }
        try {
            if (akt != null) {
                akt.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                        .putBoolean(PREF_BALL, false).apply();
                Toast.makeText(akt, "Tombol \u2726 disembunyikan. Kode 16 menampilkan lagi.",
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            // ignore
        }
        hapusBola();
    }

    private static void hapusBola() {
        try {
            if (bola != null) {
                ViewParent p = bola.getParent();
                if (p instanceof ViewGroup) {
                    ((ViewGroup) p).removeView(bola);
                }
            }
        } catch (Throwable t) {
            // ignore
        }
        bola = null;
    }

    // ------------------------------------------------------------- pill UI

    private static void pasang(final Activity a) {
        final float d = a.getResources().getDisplayMetrics().density;
        final LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(px(d, 10), 0, px(d, 4), 0);
        root.setBackground(new LiquidGlass(d, px(d, 22)));
        root.setElevation(px(d, 10));
        root.setMinimumWidth(px(d, 200));

        titik = new View(a);
        GradientDrawable bulat = new GradientDrawable();
        bulat.setShape(GradientDrawable.OVAL);
        bulat.setColor(HIJAU);
        titik.setBackground(bulat);
        LinearLayout.LayoutParams lpDot = new LinearLayout.LayoutParams(px(d, 10), px(d, 10));
        lpDot.rightMargin = px(d, 9);
        titik.setLayoutParams(lpDot);
        titik.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                lihatLog();
                return true;
            }
        });
        root.addView(titik);

        LinearLayout kolomTeks = new LinearLayout(a);
        kolomTeks.setOrientation(LinearLayout.VERTICAL);
        kolomTeks.setGravity(Gravity.CENTER_VERTICAL);
        kolomTeks.setPadding(0, 0, px(d, 6), 0);
        kolomTeks.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        tvStatus = new TextView(a);
        tvStatus.setTextColor(T_UTAMA);
        tvStatus.setTextSize(13.0f);
        tvStatus.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatus.setSingleLine(true);
        tvStatus.setEllipsize(TextUtils.TruncateAt.END);
        tvStatus.setText("Siap");
        tvSub = new TextView(a);
        tvSub.setTextColor(T_REDUP);
        tvSub.setTextSize(11.0f);
        tvSub.setSingleLine(true);
        tvSub.setEllipsize(TextUtils.TruncateAt.END);
        tvSub.setText("Target: Semua soal");
        kolomTeks.addView(tvStatus);
        kolomTeks.addView(tvSub);
        root.addView(kolomTeks);

        TextView chatBtn = new TextView(a);
        chatBtn.setText("\uD83D\uDCAC");
        chatBtn.setTextSize(13.0f);
        chatBtn.setTextColor(T_SUB);
        chatBtn.setGravity(Gravity.CENTER);
        chatBtn.setLayoutParams(new LinearLayout.LayoutParams(px(d, 30), px(d, 44)));
        root.addView(chatBtn);

        tvPlay = new TextView(a);
        tvPlay.setText("\u25B6");
        tvPlay.setTextColor(T_SUB);
        tvPlay.setTextSize(13.0f);
        tvPlay.setGravity(Gravity.CENTER);
        tvPlay.setLayoutParams(new LinearLayout.LayoutParams(px(d, 28), px(d, 44)));
        root.addView(tvPlay);

        tombolStop = new TextView(a);
        tombolStop.setText("\u25A0 STOP");
        tombolStop.setTextSize(11.0f);
        tombolStop.setTextColor(0xFFFFFFFF);
        tombolStop.setGravity(Gravity.CENTER);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setCornerRadius(px(d, 15));
        sbg.setColor(SEKUNDER);
        sbg.setStroke(Math.max(1, (int) (d * 0.5f)), 0x29FFFFFF);
        tombolStop.setBackground(sbg);
        tombolStop.setPadding(px(d, 9), 0, px(d, 9), 0);
        LinearLayout.LayoutParams lpStop = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, px(d, 30));
        lpStop.leftMargin = px(d, 4);
        tombolStop.setLayoutParams(lpStop);
        tombolStop.setVisibility(View.GONE);
        root.addView(tombolStop);

        TextView kill = new TextView(a);
        kill.setText("\u2715 KILL");
        kill.setTextSize(11.0f);
        kill.setTextColor(BAHAYA_TEKS);
        kill.setGravity(Gravity.CENTER);
        GradientDrawable kbg = new GradientDrawable();
        kbg.setCornerRadius(px(d, 15));
        kbg.setColor(BAHAYA);
        kbg.setStroke(Math.max(1, (int) (d * 0.5f)), BAHAYA_RIM);
        kill.setBackground(kbg);
        kill.setPadding(px(d, 9), 0, px(d, 9), 0);
        LinearLayout.LayoutParams lpKill = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, px(d, 30));
        lpKill.leftMargin = px(d, 6);
        kill.setLayoutParams(lpKill);
        root.addView(kill);

        int scr = a.getResources().getDisplayMetrics().widthPixels;
        int lebarPil = Math.max(px(d, 200), Math.min(px(d, 340), (int) (scr * 0.92f)));
        root.setLayoutParams(new FrameLayout.LayoutParams(lebarPil, px(d, 44)));

        chatBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                chatAsal = new float[]{loc[0] + v.getWidth() / 2f,
                        loc[1] + v.getHeight() / 2f};
                chat();
            }
        });
        chatBtn.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                mintaKunci(false);
                return true;
            }
        });

        tvPlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                alih();
            }
        });
        tombolStop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (jalan) {
                    jeda();
                }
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

        boolean tampilBola = true;
        try {
            tampilBola = a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getBoolean(PREF_BALL, true);
        } catch (Throwable t) {
            // show it by default
        }
        if (tampilBola) {
            pasangBola(a);
        }

        cekUpdate();
    }

    // ---------------------------------------------------------------- update

    /**
     * Asks GitHub for the latest release and offers to install it when its tag is a higher
     * versionNumber than this build. Silent on any failure (offline, rate limit, no assets).
     * The APK is downloaded by DownloadManager into the app's external files dir, so no storage
     * permission is needed, and the system installer is handed a content:// URI.
     */
    private static final String API_RILIS =
            "https://api.github.com/repos/nyx-dev-officials/jcom-re/releases/latest";

    private static void cekUpdate() {
        cekUpdate(false);
    }

    /**
     * Exit-dialog code `15`: check GitHub now, without needing the pill to be open first.
     * Unlike the quiet automatic check, this one always reports something.
     */
    public static void cekPembaruan(Activity a, WebView w) {
        siap(a, w);
        cekUpdate(true);
    }

    private static void cekUpdate(final boolean manual) {
        if (akt == null) {
            return;
        }
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    String txt = ambil(API_RILIS);
                    if (txt == null || txt.length() == 0) {
                        laporUpdate(manual, "Tidak bisa cek update");
                        return;
                    }
                    JSONObject o = new JSONObject(txt);
                    if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) {
                        laporUpdate(manual, "Belum ada rilis stabil");
                        return;
                    }
                    final String tag = o.optString("tag_name", "");
                    if (angkaVersi(tag) <= versiTerpasang()) {
                        laporUpdate(manual, "Sudah versi terbaru (" + tag + ")");
                        return;
                    }
                    final String url = pilihAset(o.optJSONArray("assets"));
                    if (url == null) {
                        laporUpdate(manual, "Rilis tanpa APK");
                        return;
                    }
                    UI.post(new Runnable() {
                        public void run() {
                            tanyaUpdate(tag, url);
                        }
                    });
                } catch (Throwable t) {
                    // offline, 403 rate limit, malformed JSON
                    laporUpdate(manual, "Tidak bisa cek update");
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    /** Only the manual (`15`) check talks back; the automatic one stays silent. */
    private static void laporUpdate(boolean manual, String pesan) {
        if (!manual) {
            return;
        }
        final String p = pesan;
        UI.post(new Runnable() {
            public void run() {
                if (akt != null) {
                    Toast.makeText(akt, p, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    /** "v31.0-r1" -> 31, "v32" -> 32, junk -> 0. */
    private static int angkaVersi(String tag) {
        if (tag == null) {
            return 0;
        }
        int i = 0;
        while (i < tag.length() && !Character.isDigit(tag.charAt(i))) {
            i++;
        }
        int d = 0;
        while (i < tag.length() && Character.isDigit(tag.charAt(i)) && d < 100000) {
            d = d * 10 + (tag.charAt(i) - '0');
            i++;
        }
        return d;
    }

    private static int versiTerpasang() {
        try {
            return akt.getPackageManager()
                    .getPackageInfo(akt.getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Asset for this variant: the clone ends in ".ai", everything else is the normal AI build. */
    private static String pilihAset(JSONArray as) {
        if (as == null) {
            return null;
        }
        String mau = akt.getPackageName().endsWith(".ai")
                ? "jcom-v1-ai-clone-signed.apk" : "jcom-v1-ai-signed.apk";
        String cadangan = null;
        for (int i = 0; i < as.length(); i++) {
            JSONObject a = as.optJSONObject(i);
            if (a == null) {
                continue;
            }
            String nama = a.optString("name", "");
            String url = a.optString("browser_download_url", "");
            if (url.length() == 0) {
                continue;
            }
            if (nama.equals(mau)) {
                return url;
            }
            if (cadangan == null && nama.endsWith(".apk")) {
                cadangan = url;
            }
        }
        return cadangan;
    }

    private static void tanyaUpdate(String tag, final String url) {
        if (akt == null) {
            return;
        }
        new AlertDialog.Builder(akt)
                .setTitle("Update tersedia")
                .setMessage("Versi baru " + tag + " sudah dirilis.\n\nDownload sekarang? "
                        + "Setelah selesai, Android akan menanyakan izin pasang aplikasi.")
                .setPositiveButton("Download", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        unduh(url);
                    }
                })
                .setNegativeButton("Nanti", null)
                .show();
    }

    private static void unduh(String url) {
        try {
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setTitle("JCOM update");
            r.setDescription("Mengunduh pembaruan…");
            r.setMimeType("application/vnd.android.package-archive");
            r.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalFilesDir(akt, Environment.DIRECTORY_DOWNLOADS,
                    "jcom-update.apk");
            final DownloadManager dm = (DownloadManager) akt
                    .getSystemService(Context.DOWNLOAD_SERVICE);
            final long id = dm.enqueue(r);
            atur("Mengunduh…", BIRU);

            BroadcastReceiver selesai = new BroadcastReceiver() {
                public void onReceive(Context c, Intent i) {
                    long dapat = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                    if (dapat != id) {
                        return;
                    }
                    try {
                        akt.unregisterReceiver(this);
                    } catch (Throwable t) {
                        // already gone
                    }
                    Uri apk = null;
                    try {
                        apk = dm.getUriForDownloadedFile(id);
                    } catch (Throwable t) {
                        // fall through to the error below
                    }
                    pasangApk(apk);
                }
            };
            IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= 33) {
                akt.registerReceiver(selesai, f, Context.RECEIVER_EXPORTED);
            } else {
                akt.registerReceiver(selesai, f);
            }
        } catch (Throwable t) {
            atur("Gagal unduh", MERAH);
        }
    }

    private static void pasangApk(Uri apk) {
        if (apk == null) {
            atur("Gagal unduh", MERAH);
            return;
        }
        if (!tandaTanganSama()) {
            atur("File update tidak valid", MERAH);
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(apk, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            akt.startActivity(i);
        } catch (Throwable t) {
            // Android blocks the installer until this app is allowed to install packages.
            try {
                Intent s = new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES",
                        Uri.parse("package:" + akt.getPackageName()));
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                akt.startActivity(s);
                atur("Izinkan pasang aplikasi", KUNING);
            } catch (Throwable t2) {
                atur("Buka pengaturan manual", MERAH);
            }
        }
    }

    /**
     * Only install an update signed with the same certificate as this build. The downloaded file
     * is written to the app's own downloads directory, so it can be read directly. Any mismatch
     * (wrong file, tampered asset, different keystore) is refused.
     */
    private static boolean tandaTanganSama() {
        try {
            java.io.File f = new java.io.File(
                    akt.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "jcom-update.apk");
            if (!f.isFile() || f.length() < 1024) {
                return false;
            }
            int flag = Build.VERSION.SDK_INT >= 28
                    ? 0x08000000 /* GET_SIGNING_CERTIFICATES */
                    : 0x00000040 /* GET_SIGNATURES */;
            PackageManager pm = akt.getPackageManager();
            byte[] kita = tanda(pm.getPackageInfo(akt.getPackageName(), flag));
            byte[] baru = tanda(pm.getPackageArchiveInfo(f.getAbsolutePath(), flag));
            if (kita == null || baru == null || kita.length != baru.length) {
                return false;
            }
            for (int i = 0; i < kita.length; i++) {
                if (kita[i] != baru[i]) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** SHA-256 of the first signer certificate. */
    private static byte[] tanda(android.content.pm.PackageInfo pi) throws Exception {
        if (pi == null) {
            return null;
        }
        byte[] cert = null;
        if (Build.VERSION.SDK_INT >= 28) {
            android.content.pm.SigningInfo si = pi.signingInfo;
            if (si != null) {
                android.content.pm.Signature[] arr = si.hasMultipleSigners()
                        ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
                if (arr != null && arr.length > 0) {
                    cert = arr[0].toByteArray();
                }
            }
        }
        if (cert == null && pi.signatures != null && pi.signatures.length > 0) {
            cert = pi.signatures[0].toByteArray();
        }
        if (cert == null) {
            return null;
        }
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        return md.digest(cert);
    }

    /** Plain GET, used only by the update check. */
    private static String ambil(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestMethod("GET");
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "jcom-re-updater");
            int code = c.getResponseCode();
            if (code >= 400) {
                return null;
            }
            return baca(c.getInputStream());
        } finally {
            try {
                c.disconnect();
            } catch (Throwable t) {
                // ignore
            }
        }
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
                    tvStatus.setText(hud(s));
                }
                if (tvSub != null) {
                    tvSub.setText(subTarget());
                }
                setDot(warna);
            }
        });
    }

    private static void tutup() {
        jalan = false;
        gen++;
        batal();
        hentikanDenyut();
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
        hapusBola();
        try {
            if (chatDlg != null && chatDlg.isShowing()) {
                chatDlg.dismiss();
            }
        } catch (Throwable t) {
            // ignore
        }
        chatDlg = null;
        chatIsi = null;
        chatGulir = null;
        pill = null;
        tvStatus = null;
        tvSub = null;
        tvPlay = null;
        titik = null;
        tombolStop = null;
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
        hentikanDenyut();
        UI.removeCallbacksAndMessages(null);
        if (tvPlay != null) {
            tvPlay.setText("\u25B6");
        }
        if (tombolStop != null) {
            tombolStop.setVisibility(View.GONE);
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
        if (tombolStop != null) {
            tombolStop.setVisibility(View.VISIBLE);
        }
        if (tvSub != null) {
            tvSub.setText(subTarget());
        }
        mulaiDenyut();
        morphPil();
        final int g = ++gen;
        UI.post(new Runnable() {
            public void run() {
                langkah(g);
            }
        });
    }

    private static void mintaKunci() {
        mintaKunci(true);
    }

    /** @param lanjut continue into the target dialog after saving (false for the long-press entry) */
    private static void mintaKunci(final boolean lanjut) {
        final EditText e = new EditText(akt);
        e.setHint("AIza... (Gemini) atau sk-or-v1-... (OpenRouter), pisah koma");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        new AlertDialog.Builder(akt)
                .setTitle("API key")
                .setMessage("Gemini: bikin gratis di aistudio.google.com (tanpa kartu). "
                        + "OpenRouter: openrouter.ai/keys.")
                .setView(e)
                .setCancelable(true)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        String s = e.getText().toString().trim();
                        if (s.length() > 20) {
                            akt.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                                    .edit().putString(PREF_KEYS, s).apply();
                        }
                        if (lanjut) {
                            mulai();
                        } else {
                            atur("Key disimpan", HIJAU);
                        }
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
        final Activity a = akt;
        final float d = a.getResources().getDisplayMetrics().density;
        SharedPreferences p = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        poin = p.getInt(PREF_POIN, 2);
        targetPoin = p.getInt(PREF_TARGET, 0);

        final Dialog dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(d, 20), px(d, 20), px(d, 20), px(d, 18));
        box.setBackground(new LiquidGlass(d, px(d, 24)));

        TextView judul = new TextView(a);
        judul.setText("Target auto-solve");
        judul.setTextSize(18.0f);
        judul.setTextColor(T_UTAMA);
        judul.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(judul);

        LinearLayout pil = new LinearLayout(a);
        pil.setOrientation(LinearLayout.HORIZONTAL);
        pil.setGravity(Gravity.CENTER_VERTICAL);
        pil.setPadding(px(d, 10), 0, px(d, 12), 0);
        GradientDrawable pbg = new GradientDrawable();
        pbg.setColor(SEKUNDER);
        pbg.setCornerRadius(px(d, 15));
        pbg.setStroke(Math.max(1, (int) (d * 0.5f)), SEKUNDER_RIM);
        pil.setBackground(pbg);
        LinearLayout.LayoutParams lpPil = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, px(d, 30));
        lpPil.topMargin = px(d, 12);
        pil.setLayoutParams(lpPil);
        View dot = new View(a);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(HIJAU);
        dot.setBackground(dg);
        LinearLayout.LayoutParams lpDot = new LinearLayout.LayoutParams(px(d, 8), px(d, 8));
        lpDot.rightMargin = px(d, 8);
        dot.setLayoutParams(lpDot);
        pil.addView(dot);
        TextView lblSoal = new TextView(a);
        lblSoal.setText("Soal: Auto-detect");
        lblSoal.setTextSize(12.0f);
        lblSoal.setTextColor(T_SUB);
        pil.addView(lblSoal);
        box.addView(pil);

        TextView l1 = new TextView(a);
        l1.setText("Target poin (kosong = semua soal)");
        l1.setTextSize(12.0f);
        l1.setTextColor(T_REDUP);
        l1.setPadding(0, px(d, 16), 0, px(d, 6));
        box.addView(l1);
        final EditText eTarget = kolom(a, d,
                targetPoin > 0 ? String.valueOf(targetPoin) : "95");
        box.addView(eTarget);

        LinearLayout barisPoin = new LinearLayout(a);
        barisPoin.setOrientation(LinearLayout.HORIZONTAL);
        barisPoin.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpBaris = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpBaris.topMargin = px(d, 10);
        barisPoin.setLayoutParams(lpBaris);
        TextView l2 = new TextView(a);
        l2.setText("Poin per soal");
        l2.setTextSize(12.0f);
        l2.setTextColor(T_REDUP);
        l2.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        barisPoin.addView(l2);
        final EditText ePoin = kolom(a, d, String.valueOf(poin));
        ePoin.setLayoutParams(new LinearLayout.LayoutParams(px(d, 92),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        barisPoin.addView(ePoin);
        box.addView(barisPoin);

        LinearLayout aksi = new LinearLayout(a);
        aksi.setOrientation(LinearLayout.HORIZONTAL);
        aksi.setGravity(Gravity.END);
        LinearLayout.LayoutParams lpAksi = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpAksi.topMargin = px(d, 20);
        aksi.setLayoutParams(lpAksi);
        TextView batal = tombol(a, d, "BATAL", false);
        aksi.addView(batal);
        TextView mulai = tombol(a, d, "MULAI", true);
        LinearLayout.LayoutParams lpMulai = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, px(d, 44));
        lpMulai.leftMargin = px(d, 10);
        mulai.setLayoutParams(lpMulai);
        aksi.addView(mulai);
        box.addView(aksi);

        dlg.setContentView(box);
        dlg.setCancelable(true);
        dlg.show();
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(0x00000000));
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.45f;
            lp.gravity = Gravity.CENTER;
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setAttributes(lp);
            int sw = a.getResources().getDisplayMetrics().widthPixels;
            win.setLayout(Math.min(px(d, 320), (int) (sw * 0.88f)),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }

        batal.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        mulai.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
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
                dlg.dismiss();
                jalanMulai();
            }
        });
    }

    // ----------------------------------------------------------------- chat

    private static final String SISTEM_CHAT = "Jawab langsung dan singkat, bahasa Indonesia. "
            + "Kalau yang dikirim soal pilihan ganda, tulis satu huruf jawaban dulu (A-E), baru "
            + "paling banyak satu kalimat alasan. Tanpa basa-basi, tanpa mengulang soal.";

    /** Last few turns, "Siswa: ..." / "AI: ...". Kept in memory only. */
    private static final List<String> RIWAYAT = new ArrayList<String>();
    private static Dialog chatDlg;
    private static boolean nunggu;
    private static int chatTok = 220;
    private static LinearLayout chatIsi;
    private static ScrollView chatGulir;

    private static void chat() {
        chatTok = 220;
        chat(null, false);
    }

    /**
     * @param awal  text to put in the input box (code 13/14 pre-fill the current soal)
     * @param auto  send immediately once the dialog is up
     */
    private static void chat(final String awal, final boolean auto) {
        if (akt == null) {
            return;
        }
        if (chatDlg != null && chatDlg.isShowing()) {
            try {
                chatDlg.dismiss();
            } catch (Throwable t) {
                // replace the old panel
            }
        }
        final Activity a = akt;
        final float d = a.getResources().getDisplayMetrics().density;
        final float[] asal = chatAsal;
        chatAsal = null;

        final Dialog dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final FrameLayout panel = new FrameLayout(a);

        final ImageView kaca = new ImageView(a);
        kaca.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable klip = new GradientDrawable();
        klip.setCornerRadius(px(d, 24));
        klip.setColor(0xFF14161A);
        kaca.setBackground(klip);
        kaca.setClipToOutline(true);
        panel.addView(kaca, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        final View lapis = new View(a);
        lapis.setBackground(new LiquidGlass(d, px(d, 24)));
        panel.addView(lapis, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        final LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        final int padKiri = px(d, 16);
        final int padAtas = px(d, 6);
        final int padKanan = px(d, 16);
        final int padBawah = px(d, 12);
        box.setPadding(padKiri, padAtas, padKanan, padBawah);
        panel.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        final LinearLayout kepala = new LinearLayout(a);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        kepala.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, px(d, 44)));
        TextView bintang = new TextView(a);
        bintang.setText("\u2726");
        bintang.setTextSize(15.0f);
        bintang.setTextColor(T_UTAMA);
        bintang.setPadding(0, 0, px(d, 8), 0);
        kepala.addView(bintang);
        TextView judul = new TextView(a);
        judul.setText("Tanya AI");
        judul.setTextSize(17.0f);
        judul.setTextColor(T_UTAMA);
        judul.setTypeface(Typeface.DEFAULT_BOLD);
        kepala.addView(judul);
        kepala.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1.0f));
        final TextView lebar = new TextView(a);
        lebar.setText("\u2922");
        lebar.setTextSize(16.0f);
        lebar.setTextColor(T_SUB);
        lebar.setGravity(Gravity.CENTER);
        lebar.setLayoutParams(new LinearLayout.LayoutParams(px(d, 44), px(d, 44)));
        kepala.addView(lebar);
        TextView tutupX = new TextView(a);
        tutupX.setText("\u2715");
        tutupX.setTextSize(16.0f);
        tutupX.setTextColor(T_SUB);
        tutupX.setGravity(Gravity.CENTER);
        tutupX.setLayoutParams(new LinearLayout.LayoutParams(px(d, 44), px(d, 44)));
        kepala.addView(tutupX);
        box.addView(kepala);

        final LinearLayout isi = new LinearLayout(a);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(0, px(d, 4), 0, px(d, 8));
        final ScrollView gulir = new ScrollView(a);
        gulir.setFillViewport(true);
        gulir.addView(isi);
        box.addView(gulir, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));
        chatIsi = isi;
        chatGulir = gulir;

        final LinearLayout baris = new LinearLayout(a);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);

        final EditText masuk = new EditText(a);
        masuk.setHint("Ketik pesan Anda...");
        masuk.setTextSize(13.0f);
        masuk.setMaxLines(5);
        masuk.setHintTextColor(T_REDUP);
        masuk.setTextColor(T_UTAMA);
        masuk.setGravity(Gravity.CENTER_VERTICAL);
        masuk.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        GradientDrawable kbg = new GradientDrawable();
        kbg.setCornerRadius(px(d, 12));
        kbg.setColor(KOLOM);
        kbg.setStroke(Math.max(1, (int) (d * 0.5f)), SEKUNDER_RIM);
        masuk.setBackground(kbg);
        masuk.setPadding(px(d, 12), px(d, 9), px(d, 12), px(d, 9));
        baris.addView(masuk, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        final TextView kamera = new TextView(a);
        kamera.setText("\uD83D\uDCF7");
        kamera.setTextSize(20.0f);
        kamera.setGravity(Gravity.CENTER);
        kamera.setLayoutParams(new LinearLayout.LayoutParams(px(d, 44), px(d, 44)));
        baris.addView(kamera);

        final TextView kirim = new TextView(a);
        kirim.setText("\u27A4");
        kirim.setTextSize(15.0f);
        kirim.setTextColor(AKSI_TEKS);
        kirim.setGravity(Gravity.CENTER);
        GradientDrawable kg = new GradientDrawable();
        kg.setShape(GradientDrawable.OVAL);
        kg.setColor(AKSI);
        kirim.setBackground(kg);
        LinearLayout.LayoutParams lpKirim = new LinearLayout.LayoutParams(px(d, 36), px(d, 36));
        lpKirim.leftMargin = px(d, 6);
        kirim.setLayoutParams(lpKirim);
        baris.addView(kirim);
        box.addView(baris);

        for (int i = 0; i < RIWAYAT.size(); i++) {
            String t = RIWAYAT.get(i);
            boolean aku = t.startsWith("Siswa:");
            gelembung(isi, t.substring(t.indexOf(':') + 1).trim(), aku, d);
        }
        if (RIWAYAT.isEmpty()) {
            gelembung(isi, "Tanya materi, atau tempel soal pilihan ganda. "
                    + "Satu jawaban benar (A-E).", false, d);
        }

        chatDlg = dlg;
        dlg.setContentView(panel);
        dlg.show();

        final Window win = dlg.getWindow();
        final int[] ukuran = new int[2];
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(0x00000000));
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            final DisplayMetrics dm = a.getResources().getDisplayMetrics();
            int wPanel = (int) (dm.widthPixels * 0.90f);
            int hPanel = (int) (dm.heightPixels * 0.42f);
            hPanel = Math.max(px(d, 320), Math.min(hPanel, px(d, 520)));
            ukuran[0] = wPanel;
            ukuran[1] = hPanel;
            win.setLayout(wPanel, hPanel);
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            // negative: gravity is BOTTOM, so a positive y would push the panel 16dp below the
            // window's bottom edge and clip the input row
            lp.y = -px(d, 16);
            win.setAttributes(lp);
            final boolean[] besar = {false};
            lebar.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    besar[0] = !besar[0];
                    if (besar[0]) {
                        win.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                                WindowManager.LayoutParams.MATCH_PARENT);
                        lebar.setText("\u2921");
                    } else {
                        win.setLayout(ukuran[0], ukuran[1]);
                        lebar.setText("\u2922");
                    }
                    isiKaca(a, kaca, d);
                }
            });
        }
        tutupX.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                tutupChat(panel, dlg);
            }
        });
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface i) {
                if (chatDlg == dlg) {
                    chatDlg = null;
                }
                if (chatIsi == isi) {
                    chatIsi = null;
                    chatGulir = null;
                }
                try {
                    kaca.setImageDrawable(null);
                } catch (Throwable t) {
                    // ignore
                }
                if (kacaBm != null) {
                    kacaBm.recycle();
                    kacaBm = null;
                }
            }
        });

        box.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                int bawah = 0;
                if (Build.VERSION.SDK_INT >= 28) {
                    bawah = ins.getStableInsetBottom();
                }
                if (bawah <= 0) {
                    bawah = ins.getSystemWindowInsetBottom();
                }
                v.setPadding(padKiri, padAtas, padKanan, padBawah + Math.max(0, bawah));
                return ins;
            }
        });

        kirim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = masuk.getText().toString().trim();
                if (t.length() == 0 || nunggu) {
                    return;
                }
                masuk.setText("");
                gelembung(isi, t, true, akt.getResources().getDisplayMetrics().density);
                RIWAYAT.add("Siswa: " + t);
                gulirKe(gulir);
                nunggu = true;
                kirim.setText("\u2026");
                final TextView tunggu = gelembung(isi, "Mengetik\u2026", false,
                        akt.getResources().getDisplayMetrics().density);
                gulirKe(gulir);

                Thread th = new Thread(new Runnable() {
                    public void run() {
                        String jawab;
                        try {
                            jawab = panggilTeks(SISTEM_CHAT, gabungRiwayat(), chatTok);
                        } catch (Throwable e) {
                            jawab = "Gagal: " + kecil(String.valueOf(e.getMessage()));
                        }
                        final String j = (jawab == null || jawab.trim().length() == 0)
                                ? "Tidak ada jawaban." : jawab.trim();
                        UI.post(new Runnable() {
                            public void run() {
                                nunggu = false;
                                kirim.setText("\u27A4");
                                tunggu.setText(j);
                                RIWAYAT.add("AI: " + j);
                                while (RIWAYAT.size() > 10) {
                                    RIWAYAT.remove(0);
                                }
                                if (chatDlg != null && chatDlg.isShowing()) {
                                    gulirKe(gulir);
                                }
                            }
                        });
                    }
                });
                th.start();
            }
        });
        kamera.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                gambarSoal();
            }
        });

        if (awal != null && awal.length() > 0) {
            masuk.setText(awal);
            masuk.setSelection(masuk.getText().length());
            if (auto) {
                kirim.post(new Runnable() {
                    public void run() {
                        kirim.performClick();
                    }
                });
            }
        }

        gulirKe(gulir);
        isiKaca(a, kaca, d);

        panel.post(new Runnable() {
            public void run() {
                if (animasiMati(a)) {
                    return;
                }
                int[] loc = new int[2];
                panel.getLocationOnScreen(loc);
                panel.setPivotX(asal != null ? asal[0] - loc[0] : panel.getWidth() * 0.5f);
                panel.setPivotY(asal != null ? asal[1] - loc[1] : panel.getHeight());
                panel.setAlpha(0f);
                panel.setScaleX(0.2f);
                panel.setScaleY(0.2f);
                ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
                an.setDuration(560);
                an.setInterpolator(new DecelerateInterpolator());
                an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    private final OvershootInterpolator lentur = new OvershootInterpolator(0.9f);

                    public void onAnimationUpdate(ValueAnimator v) {
                        float f = ((Float) v.getAnimatedValue()).floatValue();
                        float skala = 0.2f + 0.8f * lentur.getInterpolation(
                                Math.min(1f, f / 0.7f));
                        panel.setScaleX(skala);
                        panel.setScaleY(skala);
                        panel.setAlpha(bagi(f / 0.4f));
                        lapis.setAlpha(bagi(f / 0.4f));
                        kaca.setAlpha(bagi(f / 0.4f));
                        kepala.setAlpha(bagi((f - 0.2f) / 0.3f));
                        gulir.setAlpha(bagi((f - 0.35f) / 0.4f));
                        baris.setAlpha(bagi((f - 0.55f) / 0.45f));
                    }
                });
                an.start();
            }
        });
    }

    /** Close: 320ms reverse into the launcher rect, then dismiss. */
    private static void tutupChat(final View panel, final Dialog dlg) {
        if (panel == null || dlg == null || !dlg.isShowing()) {
            return;
        }
        if (akt == null || animasiMati(akt)) {
            dlg.dismiss();
            return;
        }
        ValueAnimator an = ValueAnimator.ofFloat(1f, 0f);
        an.setDuration(320);
        an.setInterpolator(new AccelerateInterpolator());
        an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator v) {
                float f = ((Float) v.getAnimatedValue()).floatValue();
                float skala = 0.2f + 0.8f * f;
                panel.setScaleX(skala);
                panel.setScaleY(skala);
                panel.setAlpha(f);
            }
        });
        an.addListener(new android.animation.AnimatorListenerAdapter() {
            public void onAnimationEnd(android.animation.Animator a) {
                try {
                    dlg.dismiss();
                } catch (Throwable t) {
                    // already gone
                }
            }
        });
        an.start();
    }

    /** Code 13: copy the current soal 1:1 (question + A-E) and send it to the AI at once. */
    public static void salinKeAi(Activity a, WebView w) {
        if (a == null) {
            return;
        }
        siap(a, w);
        bacaSoal(new SoalCb() {
            public void dapat(final String teks) {
                if (teks == null || teks.trim().length() < 3) {
                    UI.post(new Runnable() {
                        public void run() {
                            gambarSoal();
                        }
                    });
                    return;
                }
                salinPapan(teks);
                UI.post(new Runnable() {
                    public void run() {
                        chatTok = 220;
                        chat(teks, true);
                    }
                });
            }
        });
    }

    /**
     * Code 14: walk the exam and collect every soal, then ask the AI for all answers at once.
     * The CBT only keeps the current question in the DOM, so "all" means clicking Next through
     * the exam: read, next, wait, repeat. It stops when the text stops changing (last question or
     * a confirm dialog blocked the click) and is capped at 100 questions.
     */
    public static void salinSemua(Activity a, WebView w) {
        if (a == null) {
            return;
        }
        siap(a, w);
        if (web == null) {
            return;
        }
        kumpul = new StringBuilder();
        kumpulLalu = "";
        atur("Kumpul soal…", BIRU);
        jalanKumpul(0);
    }

    private static void jalanKumpul(final int kali) {
        if (web == null || kali > 100) {
            selesaiKumpul();
            return;
        }
        web.evaluateJavascript(JS_SALIN, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                String teks = "";
                int n = 0;
                try {
                    Object o = new JSONTokener(v).nextValue();
                    if (o instanceof String) {
                        JSONObject j = new JSONObject((String) o);
                        teks = j.optString("t", "");
                        n = j.optInt("n", 0);
                    }
                } catch (Throwable t) {
                    teks = "";
                }
                String rapi = teks.replace('\r', ' ').trim();
                if (rapi.length() < 3) {
                    selesaiKumpul();
                    return;
                }
                if (rapi.equals(kumpulLalu)) {
                    selesaiKumpul();
                    return;
                }
                kumpulLalu = rapi;
                kumpul.append(n > 0 ? ("Soal " + n) : ("Soal " + (kali + 1)))
                        .append('\n').append(rapi).append("\n\n");
                atur("Kumpul " + (kali + 1), BIRU);
                UI.postDelayed(new Runnable() {
                    public void run() {
                        klikLanjut(kali);
                    }
                }, 350);
            }
        });
    }

    private static void klikLanjut(final int kali) {
        if (web == null) {
            selesaiKumpul();
            return;
        }
        web.evaluateJavascript(JS_NEXT, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (v == null || v.indexOf("ok") < 0) {
                    selesaiKumpul();
                    return;
                }
                UI.postDelayed(new Runnable() {
                    public void run() {
                        jalanKumpul(kali + 1);
                    }
                }, 900);
            }
        });
    }

    private static void selesaiKumpul() {
        final String isi = kumpul == null ? "" : kumpul.toString().trim();
        if (isi.length() < 3) {
            atur("Soal tidak terbaca", MERAH);
            return;
        }
        salinPapan(isi);
        atur("Tersalin " + (isi.length() / 100) + "00 char", KUNING);
        UI.post(new Runnable() {
            public void run() {
                chatTok = 900;
                chat("Ini soal-soal ujian yang berhasil dikumpulkan. Jawab semuanya, satu baris "
                        + "per nomor, format: nomor huruf. Tanpa penjelasan.\n\n" + isi, true);
            }
        });
    }

    private interface SoalCb {
        void dapat(String teks);
    }

    private static void siap(Activity a, WebView w) {
        if (akt == null) {
            akt = a;
        }
        if (web == null) {
            web = w;
        }
    }

    private static void bacaSoal(final SoalCb cb) {
        if (web == null) {
            cb.dapat(rangkai(soal, opsi));
            return;
        }
        web.evaluateJavascript(JS_SALIN, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                String teks = "";
                int n = 0;
                try {
                    Object o = new JSONTokener(v).nextValue();
                    if (o instanceof String) {
                        JSONObject j = new JSONObject((String) o);
                        teks = j.optString("t", "");
                        n = j.optInt("n", 0);
                    }
                } catch (Throwable t) {
                    teks = "";
                }
                if (teks.trim().length() < 3) {
                    teks = rangkai(soal, opsi);
                    n = nomor;
                }
                cb.dapat(teks.trim().length() < 3 ? null
                        : (n > 0 ? "Soal nomor " + n + "\n\n" + teks.trim() : teks.trim()));
            }
        });
    }

    private static void salinPapan(String teks) {
        try {
            ClipboardManager cm = (ClipboardManager) akt
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Soal", teks));
            atur("Soal disalin", HIJAU);
        } catch (Throwable t) {
            atur("Gagal salin", MERAH);
        }
    }

    /** Fallback when the DOM read fails: last parsed question and options. */
    private static String rangkai(String q, String[] o) {
        StringBuilder b = new StringBuilder(600);
        if (q != null) {
            b.append(q.trim());
        }
        for (int i = 0; i < o.length && i < 5; i++) {
            b.append("\n\n").append((char) ('A' + i)).append(". ").append(o[i]);
        }
        return b.toString();
    }

    // ----------------------------------------------------------------- images

    private static final String SISTEM_VISI = "Ini tangkapan layar soal ujian. Baca soalnya, "
            + "lalu jawab satu huruf A-E di awal balasan, baru paling banyak satu kalimat alasan. "
            + "Bahasa Indonesia.";

    /**
     * 📷: screenshot the soal, send the image to Gemini, show the answer in the chat.
     *
     * PixelCopy is used instead of View.draw(Canvas): a hardware-accelerated WebView often
     * draws blank into a software canvas, which used to send a white picture to the model.
     */
    private static void gambarSoal() {
        if (akt == null || web == null) {
            return;
        }
        final float d = akt.getResources().getDisplayMetrics().density;
        try {
            View akar = akt.getWindow().getDecorView();
            final int w = akar.getWidth();
            final int h = akar.getHeight();
            if (w <= 0 || h <= 0) {
                gambarGagal(d);
                return;
            }
            final Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            PixelCopy.request(akt.getWindow(), bm, new PixelCopy.OnPixelCopyFinishedListener() {
                public void onPixelCopyFinished(int hasil) {
                    Bitmap soalBm = hasil == PixelCopy.SUCCESS ? potongSoal(bm) : null;
                    if (soalBm != bm) {
                        bm.recycle();
                    }
                    if (soalBm == null) {
                        gambarGagal(d);
                        return;
                    }
                    kirimGambar(soalBm, d);
                }
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            gambarGagal(d);
        }
    }

    private static void gambarGagal(float d) {
        if (chatIsi == null) {
            chat(null, false);
        }
        if (chatIsi != null) {
            gelembung(chatIsi, "Gagal mengambil gambar soal.", false, d);
        }
    }

    /** Crop the window screenshot down to the WebView, so the pill is not in the picture. */
    private static Bitmap potongSoal(Bitmap bm) {
        try {
            int[] loc = new int[2];
            web.getLocationInWindow(loc);
            int x = Math.max(0, loc[0]);
            int y = Math.max(0, loc[1]);
            int w = Math.min(web.getWidth(), bm.getWidth() - x);
            int h = Math.min(web.getHeight(), bm.getHeight() - y);
            if (w < 120 || h < 120) {
                return bm;
            }
            return Bitmap.createBitmap(bm, x, y, w, h);
        } catch (Throwable t) {
            return bm;
        }
    }

    /** True when the capture is a blank page (uniform colour), which Gemini cannot read. */
    private static boolean kosong(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int total = w * h;
        if (total <= 0) {
            return true;
        }
        int awal = b.getPixel(0, 0);
        int langkah = Math.max(1, total / 4000);
        int n = 0;
        int beda = 0;
        for (int i = 0; i < total; i += langkah) {
            int p = b.getPixel(i % w, i / w);
            n++;
            if (Math.abs(((p >> 16) & 0xff) - ((awal >> 16) & 0xff)) > 12
                    || Math.abs(((p >> 8) & 0xff) - ((awal >> 8) & 0xff)) > 12
                    || Math.abs((p & 0xff) - (awal & 0xff)) > 12) {
                beda++;
            }
        }
        return n > 0 && beda * 100 / n < 2;
    }

    private static void kirimGambar(Bitmap soal, float d) {
        byte[] jpg = null;
        boolean polos = kosong(soal);
        try {
            if (!polos) {
                int w = soal.getWidth();
                int h = soal.getHeight();
                int nw = Math.min(1100, Math.max(600, w));
                int nh = Math.max(1, h * nw / w);
                Bitmap sc = Bitmap.createScaledBitmap(soal, nw, nh, true);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                sc.compress(Bitmap.CompressFormat.JPEG, 78, o);
                jpg = o.toByteArray();
                if (sc != soal) {
                    sc.recycle();
                }
            }
        } catch (Throwable t) {
            jpg = null;
        } finally {
            soal.recycle();
        }
        if (polos) {
            if (chatIsi == null) {
                chat(null, false);
            }
            if (chatIsi != null) {
                gelembung(chatIsi, "Layar soal belum tampil, coba lagi.", false, d);
            }
            return;
        }
        if (jpg == null || jpg.length < 2048) {
            if (chatIsi == null) {
                chat(null, false);
            }
            if (chatIsi != null) {
                gelembung(chatIsi, "Gagal mengambil gambar soal.", false, d);
            }
            return;
        }
        if (chatIsi == null || chatDlg == null || !chatDlg.isShowing()) {
            chat(null, false);
        }
        final String b64 = Base64.encodeToString(jpg, Base64.NO_WRAP);
        gelembung(chatIsi, "\uD83D\uDCF7 Soal (gambar)", true, d);
        final TextView tunggu = gelembung(chatIsi, "Membaca gambar…", false, d);
        gulirKe(chatGulir);

        new Thread(new Runnable() {
            public void run() {
                String jawab;
                try {
                    jawab = panggilGambar(SISTEM_VISI, b64, 220);
                } catch (Throwable e) {
                    jawab = "Gagal: " + kecil(String.valueOf(e.getMessage()));
                }
                final String j = (jawab == null || jawab.trim().length() == 0)
                        ? "Tidak ada jawaban." : jawab.trim();
                UI.post(new Runnable() {
                    public void run() {
                        tunggu.setText(j);
                        RIWAYAT.add("AI: " + j);
                        gulirKe(chatGulir);
                    }
                });
            }
        }).start();
    }

    /** Gemini-only, because the free OpenRouter models here are text-only. */
    private static String panggilGambar(String sistem, String b64, int maxTok) throws Exception {
        List<String> kk = kunci();
        boolean adaGemini = false;
        Exception terakhir = null;
        for (int i = 0; i < kk.size(); i++) {
            String key = kk.get(i);
            if (key.startsWith("sk-or-")) {
                continue;
            }
            adaGemini = true;
            String[] model = modelList(key);
            for (int m = 0; m < model.length; m++) {
                try {
                    String txt = post(GEMINI + model[m] + ":generateContent?key=" + key,
                            badanGambar(sistem, b64, maxTok), new String[0]);
                    String t = teksGemini(txt);
                    if (t != null && t.trim().length() > 0) {
                        return t.trim();
                    }
                    terakhir = new Pindah("empty");
                } catch (Throwable e) {
                    terakhir = new Pindah(String.valueOf(e.getMessage()));
                    pensiun(key, model[m], e.getMessage());
                }
            }
        }
        if (!adaGemini) {
            throw new Exception("butuh key Gemini (AQ./AIza) untuk gambar");
        }
        if (terakhir != null) {
            throw terakhir;
        }
        return null;
    }

    private static String badanGambar(String sistem, String b64, int maxTok) throws Exception {
        JSONObject o = new JSONObject();
        JSONArray parts = new JSONArray();
        parts.put(new JSONObject().put("text", sistem));
        parts.put(new JSONObject().put("inline_data", new JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", b64)));
        JSONArray contents = new JSONArray();
        contents.put(new JSONObject().put("role", "user").put("parts", parts));
        o.put("contents", contents);
        JSONObject gc = new JSONObject();
        gc.put("temperature", 0);
        gc.put("maxOutputTokens", maxTok);
        // No thinkingConfig: current lite models reject it with HTTP 400.
        o.put("generationConfig", gc);
        return o.toString();
    }

    private static String gabungRiwayat() {
        StringBuilder b = new StringBuilder(1200);
        int dari = Math.max(0, RIWAYAT.size() - 8);
        for (int i = dari; i < RIWAYAT.size(); i++) {
            b.append(RIWAYAT.get(i)).append('\n');
        }
        b.append("AI:");
        return b.toString();
    }

    private static TextView gelembung(LinearLayout isi, String teks, boolean aku, float d) {
        TextView t = new TextView(akt);
        t.setText(teks);
        t.setTextSize(13.0f);
        if (aku) {
            t.setTextColor(T_UTAMA);
            GradientDrawable bg = new GradientDrawable();
            float r = px(d, 16);
            float k = px(d, 4);
            bg.setCornerRadii(new float[]{r, r, k, k, r, r, r, r});
            bg.setColor(SEKUNDER);
            t.setBackground(bg);
            t.setPadding(px(d, 12), px(d, 9), px(d, 12), px(d, 9));
        } else {
            t.setTextColor(T_BADAN);
            t.setLineSpacing(px(d, 3), 1f);
            t.setTextIsSelectable(true);
            t.setPadding(px(d, 2), px(d, 2), px(d, 2), px(d, 2));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(d, 12);
        lp.gravity = aku ? Gravity.END : Gravity.START;
        t.setLayoutParams(lp);
        isi.addView(t);
        return t;
    }

    private static void gulirKe(final ScrollView s) {
        s.post(new Runnable() {
            public void run() {
                s.fullScroll(View.FOCUS_DOWN);
            }
        });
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
            // The structured reader missed the options (this CBT renders them inline, e.g.
            // "A. Ketuhanan ..." on one line). Fall back to the copied text, which code 13
            // already proves readable.
            bacaTeks(g);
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

    /** One line per answered question: time | Qn | letters | latency. */
    private static void catat(int n, String huruf) {
        if (akt == null) {
            return;
        }
        long ms = mulaiTanya > 0 ? System.currentTimeMillis() - mulaiTanya : 0;
        String jam = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                .format(new java.util.Date());
        String baris = jam + " | Q" + n + " | " + huruf + " | " + ms + "ms\n";
        try {
            java.io.FileOutputStream f = akt.openFileOutput(LOGFILE, Context.MODE_APPEND);
            f.write(baris.getBytes("UTF-8"));
            f.close();
        } catch (Throwable t) {
            // logging is best-effort
        }
    }

    /** Long-press the dot: show (or clear) the saved answers. */
    private static void lihatLog() {
        if (akt == null) {
            return;
        }
        String isi = "";
        try {
            java.io.FileInputStream f = akt.openFileInput(LOGFILE);
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int r;
            while ((r = f.read(buf)) > 0) {
                b.write(buf, 0, r);
            }
            f.close();
            isi = new String(b.toByteArray(), "UTF-8").trim();
        } catch (Throwable t) {
            isi = "";
        }
        final String teks = isi;
        AlertDialog.Builder b = new AlertDialog.Builder(akt)
                .setTitle("Jawaban tersimpan")
                .setMessage(teks.length() == 0 ? "Belum ada jawaban tersimpan." : teks)
                .setPositiveButton("Tutup", null);
        if (teks.length() > 0) {
            b.setNeutralButton("Hapus", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        akt.deleteFile(LOGFILE);
                        atur("Log dihapus", KUNING);
                    } catch (Throwable t) {
                        // ignore
                    }
                }
            });
        }
        b.show();
    }

    /**
     * Second chance for the question: read the block code 13 copies (`JS_SALIN`) and parse it in
     * Java. If copying works for the user, auto-solve now works too.
     */
    private static void bacaTeks(final int g) {
        if (web == null) {
            henti("Tidak ada soal", KUNING);
            return;
        }
        web.evaluateJavascript(JS_SALIN, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (!jalan || g != gen) {
                    return;
                }
                String teks = "";
                int n = 0;
                try {
                    Object o = new JSONTokener(v).nextValue();
                    if (o instanceof String) {
                        JSONObject j = new JSONObject((String) o);
                        teks = j.optString("t", "");
                        n = j.optInt("n", 0);
                    }
                } catch (Throwable t) {
                    teks = "";
                }
                if (n > 0) {
                    nomor = n;
                }
                if (!dariTeks(teks) || opsi.length < 2 || soal.length() < 3) {
                    tanyaGambar(g);
                    return;
                }
                atur(posisi(), BIRU);
                tanya(g);
            }
        });
    }

    /**
     * Parse a copied soal block into question + options. Accepts the inline layout the real CBT
     * uses ("A. Ketuhanan Yang Maha Esa" on one line) as well as a bare "A." line with the text on
     * following lines. Returns false when fewer than two options were found.
     */
    private static boolean dariTeks(String teks) {
        if (teks == null) {
            return false;
        }
        String[] baris = teks.split("\n");
        String[] opt = new String[5];
        int dapat = 0;
        int terakhir = -1;
        StringBuilder q = new StringBuilder();
        for (int i = 0; i < baris.length; i++) {
            String t = baris[i].replace('\t', ' ').trim();
            if (t.length() == 0) {
                continue;
            }
            String lo = t.toLowerCase();
            if (lo.indexOf("ukuran font") >= 0 || lo.startsWith("soal nomor")
                    || lo.startsWith("ragu") || lo.startsWith("sebelumnya")
                    || lo.startsWith("selanjutnya") || lo.startsWith("sisa waktu")
                    || lo.startsWith("jawaban anda")) {
                continue;
            }
            int idx = -1;
            if (t.length() >= 2 && "ABCDE".indexOf(t.charAt(0)) >= 0
                    && (t.charAt(1) == '.' || t.charAt(1) == ')' || t.charAt(1) == ' ')) {
                idx = "ABCDE".indexOf(t.charAt(0));
            }
            if (idx >= 0 && opt[idx] == null) {
                opt[idx] = idx >= 0 ? t.substring(2).trim() : t;
                terakhir = idx;
                dapat++;
                continue;
            }
            if (terakhir >= 0 && opt[terakhir] != null) {
                opt[terakhir] = (opt[terakhir] + " " + t).trim();
            } else {
                q.append(t).append(' ');
            }
        }
        if (dapat < 2) {
            return false;
        }
        for (int i = 0; i < dapat; i++) {
            if (opt[i] == null) {
                // letters must be contiguous from A: jsPilih clicks by index, not by letter
                return false;
            }
        }
        StringBuilder o = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            if (opt[i] != null) {
                if (o.length() > 0) {
                    o.append('\u0000');
                }
                o.append(opt[i]);
            }
        }
        soal = q.toString().trim();
        opsi = o.toString().split("\u0000");
        if (opsi.length == 0) {
            return false;
        }
        for (int i = 0; i < opsi.length; i++) {
            if (opsi[i].trim().length() == 0) {
                return false;
            }
        }
        return true;
    }

    private static void tanya(final int g) {
        final String prompt = susun(soal, opsi);
        mulaiTanya = System.currentTimeMillis();
        pekerja = new Thread(new Runnable() {
            public void run() {
                String hasil = null;
                for (int coba = 0; coba < 2 && jalan && g == gen; coba++) {
                    try {
                        hasil = kirimAi(prompt);
                    } catch (Throwable t) {
                        hasil = null;
                    }
                    if (hasil != null) {
                        break;
                    }
                    if (coba == 0) {
                        try {
                            Thread.sleep(800L);
                        } catch (InterruptedException ignored) {
                            break;
                        }
                    }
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

    /**
     * Image fallback for auto-solve: when DOM text is empty or unparseable (e.g. image-only soal),
     * capture the WebView with PixelCopy and ask Gemini for a single A-E letter.
     */
    private static void tanyaGambar(final int g) {
        if (akt == null || web == null) {
            henti("Tidak ada soal", KUNING);
            return;
        }
        try {
            View akar = akt.getWindow().getDecorView();
            final int w = akar.getWidth();
            final int h = akar.getHeight();
            if (w <= 0 || h <= 0) {
                henti("Tidak ada soal", KUNING);
                return;
            }
            atur(posisi(), BIRU);
            final Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            PixelCopy.request(akt.getWindow(), bm, new PixelCopy.OnPixelCopyFinishedListener() {
                public void onPixelCopyFinished(int hasil) {
                    if (!jalan || g != gen) {
                        bm.recycle();
                        return;
                    }
                    Bitmap soalBm = hasil == PixelCopy.SUCCESS ? potongSoal(bm) : null;
                    if (soalBm != bm) {
                        bm.recycle();
                    }
                    if (soalBm == null) {
                        henti("Tidak ada soal", KUNING);
                        return;
                    }
                    byte[] jpg = null;
                    boolean polos = kosong(soalBm);
                    try {
                        if (!polos) {
                            int sw = soalBm.getWidth();
                            int sh = soalBm.getHeight();
                            int nw = Math.min(1100, Math.max(600, sw));
                            int nh = Math.max(1, sh * nw / sw);
                            Bitmap sc = Bitmap.createScaledBitmap(soalBm, nw, nh, true);
                            ByteArrayOutputStream o = new ByteArrayOutputStream();
                            sc.compress(Bitmap.CompressFormat.JPEG, 78, o);
                            jpg = o.toByteArray();
                            if (sc != soalBm) {
                                sc.recycle();
                            }
                        }
                    } catch (Throwable t) {
                        jpg = null;
                    } finally {
                        soalBm.recycle();
                    }
                    if (polos || jpg == null || jpg.length < 2048) {
                        henti("Tidak ada soal", KUNING);
                        return;
                    }
                    final String b64 = Base64.encodeToString(jpg, Base64.NO_WRAP);
                    mulaiTanya = System.currentTimeMillis();
                    pekerja = new Thread(new Runnable() {
                        public void run() {
                            String hasilAi = null;
                            for (int coba = 0; coba < 2 && jalan && g == gen; coba++) {
                                try {
                                    String raw = panggilGambar(SISTEM, b64, 40);
                                    String s = satuHuruf(raw);
                                    if (s.length() > 0) {
                                        hasilAi = s;
                                        break;
                                    }
                                } catch (Throwable t) {
                                    hasilAi = null;
                                }
                                if (coba == 0) {
                                    try {
                                        Thread.sleep(800L);
                                    } catch (InterruptedException ignored) {
                                        break;
                                    }
                                }
                            }
                            final String h = hasilAi;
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
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            henti("Tidak ada soal", KUNING);
        }
    }

    private static void pilih(String set, int g) {
        if (set == null || set.length() == 0) {
            henti("Error", MERAH);
            return;
        }
        if (web == null) {
            henti("Error", MERAH);
            return;
        }
        StringBuilder ok = new StringBuilder(5);
        for (int i = 0; i < set.length(); i++) {
            int idx = "ABCDE".indexOf(set.charAt(i));
            if (idx < 0 || idx >= opsi.length) {
                continue;
            }
            web.evaluateJavascript(jsPilih(idx), null);
            ok.append(set.charAt(i));
        }
        if (ok.length() == 0) {
            henti("Error", MERAH);
            return;
        }
        dijawab++;
        atur(posisi() + " " + ok, HIJAU);
        catat(nomor, ok.toString());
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
                    boolean pasTarget = targetSoal > 0 && dijawab >= targetSoal;
                    henti(pasTarget || dijawab > 0
                            ? ("Done " + dijawab + " soal") : "Tidak ada soal", HIJAU);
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
                                henti(dijawab > 0 ? ("Done " + dijawab + " soal")
                                        : "Tidak ada soal", HIJAU);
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
        hentikanDenyut();
        if (tvPlay != null) {
            tvPlay.setText("\u25B6");
        }
        if (tombolStop != null) {
            tombolStop.setVisibility(View.GONE);
        }
        atur(s, warna);
    }

    // ------------------------------------------------------------- AI client

    private static final class Pindah extends Exception {
        Pindah(String m) {
            super(m);
        }
    }

    /** Two passes: answer, then audit the letter set. The audit wins when it returns anything. */
    private static String kirimAi(String prompt) throws Exception {
        String a = panggil(SISTEM, prompt, 12);
        if (a == null || a.length() == 0) {
            return a;
        }
        if (!verifikasi()) {
            return a;
        }
        String b;
        try {
            b = panggil(SISTEM_VERIF, prompt + "\nProposed answer: " + a, 12);
        } catch (Throwable t) {
            return a;
        }
        if (b == null || b.length() == 0) {
            return a;
        }
        return b;
    }

    private static boolean verifikasi() {
        try {
            if (akt != null) {
                return akt.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                        .getBoolean(PREF_VERIF, false);
            }
        } catch (Throwable t) {
            // ignore
        }
        return false;
    }

    /** Raw text from the first working key/model; provider picked by key prefix. */
    private static String panggilTeks(String sistem, String prompt, int maxTok) throws Exception {
        List<String> kk = kunci();
        if (kk.isEmpty()) {
            throw new Exception("no key");
        }
        int mulai = idxKunci % kk.size();
        Exception terakhir = null;
        for (int i = 0; i < kk.size(); i++) {
            int ki = (mulai + i) % kk.size();
            try {
                String h = sekali(kk.get(ki), sistem, prompt, maxTok);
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

    private static String panggil(String sistem, String prompt, int maxTok) throws Exception {
        String h = satuHuruf(panggilTeks(sistem, prompt, maxTok));
        if (h == null || h.length() == 0) {
            throw new Pindah("no letter");
        }
        return h;
    }

    /**
     * One letter only. The exam is pilihan ganda biasa (one correct option), so even if the model
     * answers A,C,D we click only the first letter it put before any punctuation.
     */
    private static String satuHuruf(String c) {
        String s = semuaHuruf(c);
        if (s == null || s.length() == 0) {
            return null;
        }
        return String.valueOf(s.charAt(0));
    }

    private static String sekali(String key, String sistem, String prompt, int maxTok)
            throws Exception {
        if (key.startsWith("sk-or-")) {
            return sekaliOpenRouter(key, sistem, prompt, maxTok);
        }
        return sekaliGemini(key, sistem, prompt, maxTok);
    }

    private static String sekaliOpenRouter(String key, String sistem, String prompt, int maxTok)
            throws Exception {
        String txt = post(ENDPOINT, badanOpenRouter(sistem, prompt, maxTok), new String[] {
                "Authorization", "Bearer " + key,
                "HTTP-Referer", REFERER,
                "X-Title", TITLE
        });
        return hurufOpenRouter(txt);
    }

    private static String sekaliGemini(String key, String sistem, String prompt, int maxTok)
            throws Exception {
        Exception terakhir = null;
        String[] model = modelList(key);
        for (int i = 0; i < model.length; i++) {
            try {
                String h = satuGemini(key, model[i], sistem, prompt, maxTok);
                if (h != null && h.trim().length() > 0) {
                    return h;
                }
                terakhir = new Pindah("empty");
            } catch (Pindah p) {
                terakhir = p;
                pensiun(key, model[i], p.getMessage());
            } catch (Exception e) {
                terakhir = e;
                pensiun(key, model[i], e.getMessage());
            }
        }
        if (terakhir != null) {
            throw terakhir;
        }
        return null;
    }

    /**
     * Google answers HTTP 404 "no longer available to new users" for models the account may not
     * call. Drop it from the cached list so every later question does not pay for the 404 first.
     */
    private static void pensiun(String key, String model, String pesan) {
        if (pesan == null || pesan.indexOf("no longer available") < 0) {
            return;
        }
        synchronized (MODEL_CACHE) {
            String[] lama = MODEL_CACHE.get(key);
            if (lama == null) {
                return;
            }
            List<String> sisa = new ArrayList<String>();
            for (int i = 0; i < lama.length; i++) {
                if (!lama[i].equals(model)) {
                    sisa.add(lama[i]);
                }
            }
            if (sisa.size() > 0) {
                MODEL_CACHE.put(key, sisa.toArray(new String[sisa.size()]));
            }
        }
    }

    private static String satuGemini(String key, String model, String sistem, String prompt,
            int maxTok) throws Exception {
        String url = GEMINI + model + ":generateContent?key=" + key;
        // Current lite models reject thinkingConfig with HTTP 400, so ask without it first.
        // Only if the reply comes back empty (a reasoning model spent the 12 tokens thinking)
        // retry the same model with thinking switched off.
        try {
            String t = teksGemini(post(url, badanGemini(sistem, prompt, maxTok, false),
                    new String[0]));
            if (t != null && t.trim().length() > 0) {
                return t;
            }
        } catch (Exception e) {
            if (String.valueOf(e.getMessage()).indexOf("HTTP 400") < 0) {
                throw new Pindah(e.getMessage());
            }
        }
        return teksGemini(post(url, badanGemini(sistem, prompt, maxTok, true), new String[0]));
    }

    /** One POST, connection kept in `koneksi` so tutup() can abort it. */
    private static String post(String url, String badan, String[] header) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        koneksi = c;
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(25000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            for (int i = 0; i + 1 < header.length; i += 2) {
                c.setRequestProperty(header[i], header[i + 1]);
            }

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
            if (code >= 400) {
                String e = baca(c.getErrorStream());
                throw new Exception("HTTP " + code + " " + kecil(e));
            }
            return baca(c.getInputStream());
        } finally {
            koneksi = null;
            try {
                c.disconnect();
            } catch (Throwable t) {
                // ignore
            }
        }
    }

    private static String badanOpenRouter(String sistem, String prompt, int maxTok)
            throws Exception {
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
        o.put("max_tokens", maxTok);
        // Free models are reasoning models by default: their thinking eats the token budget and
        // content comes back empty with finish_reason=length. Disabling it gives a direct answer.
        o.put("reasoning", new JSONObject().put("enabled", false));

        JSONArray msg = new JSONArray();
        msg.put(new JSONObject().put("role", "system").put("content", sistem));
        msg.put(new JSONObject().put("role", "user").put("content", prompt));
        o.put("messages", msg);
        return o.toString();
    }

    private static String badanGemini(String sistem, String prompt, int maxTok, boolean noThink)
            throws Exception {
        JSONObject o = new JSONObject();
        JSONArray parts = new JSONArray();
        parts.put(new JSONObject().put("text", sistem + "\n\n" + prompt));
        JSONArray contents = new JSONArray();
        contents.put(new JSONObject().put("role", "user").put("parts", parts));
        o.put("contents", contents);

        JSONObject gc = new JSONObject();
        gc.put("temperature", 0);
        gc.put("maxOutputTokens", maxTok);
        if (noThink) {
            gc.put("thinkingConfig", new JSONObject().put("thinkingBudget", 0));
        }
        o.put("generationConfig", gc);
        return o.toString();
    }

    private static String hurufOpenRouter(String txt) throws Exception {
        JSONObject o = new JSONObject(txt);
        JSONArray ch = o.optJSONArray("choices");
        if (ch == null || ch.length() == 0) {
            return "";
        }
        JSONObject m = ch.optJSONObject(0);
        JSONObject msg = m == null ? null : m.optJSONObject("message");
        return msg == null ? "" : msg.optString("content", "");
    }

    private static String teksGemini(String txt) throws Exception {
        JSONObject o = new JSONObject(txt);
        JSONArray cs = o.optJSONArray("candidates");
        if (cs == null || cs.length() == 0) {
            return "";
        }
        JSONObject c = cs.optJSONObject(0);
        JSONObject ct = c == null ? null : c.optJSONObject("content");
        JSONArray ps = ct == null ? null : ct.optJSONArray("parts");
        if (ps == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ps.length(); i++) {
            JSONObject p = ps.optJSONObject(i);
            if (p == null || p.optBoolean("thought", false)) {
                continue;
            }
            b.append(p.optString("text", ""));
        }
        return b.toString();
    }

    /**
     * Pulls the answer letters out of a model reply. Standalone A-E (as in "A, C, D") are
     * preferred; a bare run like "ACD" is accepted as a fallback. Sorted and de-duplicated.
     */
    private static String semuaHuruf(String c) {
        if (c == null || c.length() == 0) {
            return null;
        }
        boolean[] ada = new boolean[5];
        int n = 0;
        for (int i = 0; i < c.length(); i++) {
            char x = Character.toUpperCase(c.charAt(i));
            if (x < 'A' || x > 'E') {
                continue;
            }
            boolean kiri = i == 0 || !Character.isLetter(c.charAt(i - 1));
            boolean kanan = i + 1 >= c.length() || !Character.isLetter(c.charAt(i + 1));
            if (!kiri || !kanan) {
                continue;
            }
            if (!ada[x - 'A']) {
                ada[x - 'A'] = true;
                n++;
            }
        }
        if (n == 0) {
            for (int i = 0; i < c.length(); i++) {
                char x = Character.toUpperCase(c.charAt(i));
                if (x >= 'A' && x <= 'E' && !ada[x - 'A']) {
                    ada[x - 'A'] = true;
                    n++;
                }
            }
        }
        if (n == 0) {
            return null;
        }
        StringBuilder b = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            if (ada[i]) {
                b.append((char) ('A' + i));
            }
        }
        return b.toString();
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

    /**
     * The question block exactly as the page renders it: everything after the "Ukuran font soal"
     * toolbar row, up to the answer/next row, newlines intact. Used by the Salin button so the
     * clipboard copy is 1:1 with the screen (question + A-E options, nothing reformatted).
     */
    private static final String JS_SALIN =
            "(function(){try{"
                    + "var b=document.body?document.body.innerText:'';"
                    + "var n=0;var i=b.indexOf('Soal nomor');"
                    + "if(i<0)i=b.toLowerCase().indexOf('soal nomor');"
                    + "if(i>=0){var s=b.substring(i+10,i+34);var d='';"
                    + "for(var j=0;j<s.length;j++){var c=s.charAt(j);"
                    + "if(c>='0'&&c<='9'){d+=c;}else if(d.length>0){break;}}"
                    + "var p=parseInt(d,10);if(!isNaN(p))n=p;}"
                    + "var src=i>=0?b.substring(i):b;"
                    + "var f=src.indexOf('Ukuran font soal');"
                    + "if(f>=0){var nl=src.indexOf('\\n',f);if(nl>=0)src=src.substring(nl+1);}"
                    + "var lines=src.split('\\n');var out=[];"
                    + "for(var k=0;k<lines.length;k++){"
                    + "var t=lines[k].replace(/^[ \\t]+/,'').replace(/[ \\t]+$/,'');"
                    + "if(!t)continue;var lo=t.toLowerCase();"
                    + "if(lo.indexOf('ragu')===0||lo.indexOf('sebelumnya')===0"
                    + "||lo.indexOf('selanjutnya')===0||lo.indexOf('jawaban anda')===0)break;"
                    + "out.push(t);}"
                    + "return JSON.stringify({n:n,t:out.join('\\n')});"
                    + "}catch(e){return JSON.stringify({n:0,t:''});}})()";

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
