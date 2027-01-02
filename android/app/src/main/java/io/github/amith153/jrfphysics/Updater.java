package io.github.amith153.jrfphysics;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Updates the app from inside: loads the new APK from our own site, checks it and hands it to Android. Android itself refuses an APK with another signing key. */
public class Updater extends BroadcastReceiver {
    static final String SITE = "https://amith153.github.io/jrf-physics/";
    private static final String DONE = "io.github.amith153.jrfphysics.INSTALLED";
    private static volatile boolean busy = false;

    static InputStream open(String file) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(SITE + file + "?t=" + System.currentTimeMillis()).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(30000);
        h.setUseCaches(false);
        if (h.getResponseCode() != 200) { h.disconnect(); throw new IOException(file + " " + h.getResponseCode()); }
        return h.getInputStream();
    }

    static JSONObject json(InputStream from) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = from) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && o.size() < 200_000) o.write(b, 0, n);
        }
        return new JSONObject(o.toString("UTF-8"));
    }

    static long build(Context c) throws Exception {
        android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    static void start(Context any) {
        if (busy) return;
        busy = true;
        Context c = any.getApplicationContext();
        new Thread(() -> {
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                MainActivity.update("get", 0);
                JSONObject a = json(open("app.json"));
                if (a.getLong("build") <= build(c)) { MainActivity.update("newest", 0); return; }
                long size = a.getLong("size"), got = 0;
                for (PackageInstaller.SessionInfo old : pi.getMySessions()) pi.abandonSession(old.getSessionId());
                PackageInstaller.SessionParams q = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                q.setAppPackageName(c.getPackageName());
                q.setSize(size);
                if (Build.VERSION.SDK_INT >= 31) q.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                id = pi.createSession(q);
                try (PackageInstaller.Session s = pi.openSession(id)) {
                    MessageDigest sha = MessageDigest.getInstance("SHA-256");
                    try (InputStream in = open("jrf-physics.apk"); OutputStream out = s.openWrite("app", 0, size)) {
                        byte[] b = new byte[65536];
                        int n, last = 0;
                        while ((n = in.read(b)) > 0) {
                            out.write(b, 0, n);
                            sha.update(b, 0, n);
                            got += n;
                            int p = (int) (100 * got / size);
                            if (p != last) MainActivity.update("get", last = Math.min(p, 100));
                        }
                        s.fsync(out);
                    }
                    StringBuilder h = new StringBuilder();
                    for (byte x : sha.digest()) h.append(String.format("%02x", x));
                    if (!h.toString().equals(a.getString("sha256"))) throw new IOException("incomplete download");
                    MainActivity.update("install", 100);
                    Intent back = new Intent(c, Updater.class).setAction(DONE);
                    int f = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    s.commit(PendingIntent.getBroadcast(c, id, back, f).getIntentSender());
                }
            } catch (Exception e) {
                android.util.Log.w("JRF", "update", e);
                if (id >= 0) try { pi.abandonSession(id); } catch (Exception x) { /* already gone */ }
                MainActivity.update("fail", 0);
            } finally {
                busy = false;
            }
        }).start();
    }

    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            AlertJob.watch(c);
            AlertJob.note(c, 7, "JRF Physics is updated", "Tap to open the new version.", "", false);
            return;
        }
        if (!DONE.equals(i.getAction())) return;
        int r = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (r == PackageInstaller.STATUS_PENDING_USER_ACTION) {   // Android asks the student to confirm
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask == null || !MainActivity.confirm(ask)) MainActivity.update("fail", 0);
        } else if (r == PackageInstaller.STATUS_FAILURE_ABORTED) {
            MainActivity.update("stop", 0);
        } else if (r != PackageInstaller.STATUS_SUCCESS) {
            android.util.Log.w("JRF", "install " + r + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            MainActivity.update("fail", 0);
        }
    }
}
