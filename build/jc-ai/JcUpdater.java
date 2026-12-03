package com.jcomdroid_universal.jh;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * In-app updater for the plain v1 (locked) build. Code `15` in the "Keluar ujian" dialog calls
 * {@link #cek(Activity)}.
 *
 * It asks GitHub for the latest release, compares the tag's leading number with this build's
 * versionCode, downloads jcom-v1-locked-signed.apk with DownloadManager into the app's own
 * external files dir (no storage permission), refuses to install anything not signed with the
 * same certificate, and hands a content:// URI to the system installer.
 *
 * Kept separate from JcAiSolver because the locked build ships no AI code at all.
 */
public final class JcUpdater {

    private static final String API_RILIS =
            "https://api.github.com/repos/nyx-dev-officials/jcom-re/releases/latest";
    private static final String ASET = "jcom-v1-locked-signed.apk";
    private static final String NAMA_FILE = "jcom-update.apk";

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static Activity akt;

    private JcUpdater() {
    }

    /** Entry point: `15` in the exit dialog. Always reports the outcome. */
    public static void cek(Activity a) {
        if (a == null) {
            return;
        }
        akt = a;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    String txt = ambil(API_RILIS);
                    if (txt == null || txt.length() == 0) {
                        lapor("Tidak bisa cek update");
                        return;
                    }
                    JSONObject o = new JSONObject(txt);
                    if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) {
                        lapor("Belum ada rilis stabil");
                        return;
                    }
                    final String tag = o.optString("tag_name", "");
                    if (angkaVersi(tag) <= versiTerpasang()) {
                        lapor("Sudah versi terbaru (" + tag + ")");
                        return;
                    }
                    final String url = cariAset(o.optJSONArray("assets"));
                    if (url == null) {
                        lapor("Rilis tanpa APK");
                        return;
                    }
                    UI.post(new Runnable() {
                        public void run() {
                            tanya(tag, url);
                        }
                    });
                } catch (Throwable t) {
                    lapor("Tidak bisa cek update");
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private static void lapor(String pesan) {
        final String p = pesan;
        UI.post(new Runnable() {
            public void run() {
                if (akt != null) {
                    Toast.makeText(akt, p, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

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

    private static String baca(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int r;
        while ((r = in.read(buf)) > 0) {
            b.write(buf, 0, r);
        }
        in.close();
        return new String(b.toByteArray(), "UTF-8");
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

    /** This build must never install the AI APK (same package id, different behaviour). */
    private static String cariAset(JSONArray as) {
        if (as == null) {
            return null;
        }
        for (int i = 0; i < as.length(); i++) {
            JSONObject a = as.optJSONObject(i);
            if (a == null) {
                continue;
            }
            if (ASET.equals(a.optString("name", ""))) {
                return a.optString("browser_download_url", null);
            }
        }
        return null;
    }

    private static void tanya(String tag, final String url) {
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
            r.setDestinationInExternalFilesDir(akt, Environment.DIRECTORY_DOWNLOADS, NAMA_FILE);
            final DownloadManager dm = (DownloadManager) akt
                    .getSystemService(Context.DOWNLOAD_SERVICE);
            final long id = dm.enqueue(r);
            lapor("Mengunduh update…");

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
            lapor("Gagal unduh");
        }
    }

    private static void pasangApk(Uri apk) {
        if (apk == null) {
            lapor("Gagal unduh");
            return;
        }
        if (!tandaTanganSama()) {
            lapor("File update tidak valid");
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
                lapor("Izinkan pasang aplikasi");
            } catch (Throwable t2) {
                lapor("Buka pengaturan manual");
            }
        }
    }

    /** Refuse any APK not signed with this build's certificate. */
    private static boolean tandaTanganSama() {
        try {
            java.io.File f = new java.io.File(
                    akt.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), NAMA_FILE);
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
}
