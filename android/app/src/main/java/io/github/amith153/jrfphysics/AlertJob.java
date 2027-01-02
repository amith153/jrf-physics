package io.github.amith153.jrfphysics;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Tells about a new version of the app. Looks for new exam notices every few hours, also when the app is closed, and reminds 7 days and 1 day before a date. */
public class AlertJob extends JobService {
    static final String URL_ = "https://raw.githubusercontent.com/amith153/jrf-physics/alerts/alerts.json";
    private static final String CH = "exam";
    private volatile Thread work;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("alerts", MODE_PRIVATE); }

    static void on(Context c, String exams) {
        prefs(c).edit().putBoolean("on", true).putString("ex", exams).apply();
        JobScheduler s = c.getSystemService(JobScheduler.class);
        ComponentName me = new ComponentName(c, AlertJob.class);
        s.schedule(new JobInfo.Builder(1, me).setPeriodic(4 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
        s.schedule(new JobInfo.Builder(2, me).setMinimumLatency(1000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }

    static void off(Context c) {
        prefs(c).edit().putBoolean("on", false).apply();
        JobScheduler s = c.getSystemService(JobScheduler.class);
        s.cancel(1);
        s.cancel(2);
    }

    /** Looks for a new version of the app, whether exam alerts are on or not. */
    static void watch(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (s.getPendingJob(3) == null)
            s.schedule(new JobInfo.Builder(3, new ComponentName(c, AlertJob.class)).setPeriodic(6 * 3600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    /** The number of the last announced version that is packed in this app. */
    static int have(Context c) {
        try { return Updater.json(c.getAssets().open("site/news.json")).getInt("v"); } catch (Exception e) { return 0; }
    }

    private void news() throws Exception {
        JSONObject n = Updater.json(Updater.open("news.json"));
        int v = n.getInt("v");
        SharedPreferences s = prefs(this);
        if (v <= have(this)) return;
        // told at once, and again after 3, 7 and 14 days as long as the app is not updated
        boolean same = v == s.getInt("told", 0);
        int times = same ? s.getInt("times", 1) : 0;
        long days = (System.currentTimeMillis() - s.getLong("since", 0)) / 86400000L;
        if (same && (times > 3 || days < new int[] {0, 3, 7, 14}[times])) return;
        note(this, 7, "New version of JRF Physics", n.getString("title"), "new", true);
        SharedPreferences.Editor e = s.edit().putInt("told", v).putInt("times", times + 1);
        if (!same) e.putLong("since", System.currentTimeMillis());
        e.apply();
    }

    /** A note about the app itself; it pops up on the screen. */
    static void note(Context c, int id, String title, String text, String page, boolean button) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            m.createNotificationChannel(new NotificationChannel("new", "New versions of the app", NotificationManager.IMPORTANCE_HIGH));
            b = new Notification.Builder(c, "new");
        } else {
            b = new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        }
        b.setSmallIcon(R.drawable.ic_note).setColor(0xFFC8A96A).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(go(c, 1, page)).setAutoCancel(true);
        if (button) b.addAction(new Notification.Action.Builder(null, "Update now", go(c, 2, "update")).build());
        m.notify(id, b.build());
    }

    private static PendingIntent go(Context c, int n, String page) {
        Intent open = new Intent(c, MainActivity.class).putExtra("page", page).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, n, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void show(Context c, int id, String title, String text) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            m.createNotificationChannel(new NotificationChannel(CH, "Exam alerts", NotificationManager.IMPORTANCE_DEFAULT));
            b = new Notification.Builder(c, CH);
        } else {
            b = new Notification.Builder(c);
        }
        Intent open = new Intent(c, MainActivity.class).putExtra("page", "alerts").setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent p = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        m.notify(id, b.setSmallIcon(R.drawable.ic_note).setColor(0xFFC8A96A).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(p).setAutoCancel(true).build());
    }

    private static String name(String e) {
        switch (e) {
            case "NET": return "CSIR NET";
            case "TIFR": return "TIFR GS";
            case "JAM": return "IIT JAM";
            case "CUET": return "CUET PG";
            default: return e;
        }
    }

    @Override public boolean onStartJob(JobParameters q) {
        work = new Thread(() -> {
            boolean again = false;
            try { if (q.getJobId() == 3) news(); else check(); } catch (Exception e) { again = true; }
            jobFinished(q, again && q.getJobId() == 2);
        });
        work.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters q) { return false; }

    private void check() throws Exception {
        SharedPreferences s = prefs(this);
        if (!s.getBoolean("on", false)) return;
        HttpURLConnection h = (HttpURLConnection) new URL(URL_).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(20000);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = h.getInputStream()) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && o.size() < 2_000_000) o.write(b, 0, n);
        } finally {
            h.disconnect();
        }
        JSONObject j = new JSONObject(o.toString("UTF-8"));
        List<String> ex = Arrays.asList(s.getString("ex", "").split(","));
        Set<String> seen = new HashSet<>(s.getStringSet("seen", new HashSet<>())), now = new HashSet<>();
        boolean first = !s.contains("seen");
        JSONArray a = j.getJSONArray("alerts");
        int shown = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            String id = x.getString("id");
            now.add(id);
            if (id.startsWith("app-")) continue;   // meant for older apps, which cannot tell by themselves that they are old
            if (first || seen.contains(id) || !ex.contains(x.getString("exam")) || shown >= 4) continue;
            show(this, id.hashCode(), name(x.getString("exam")) + " announcement", x.getString("title"));
            shown++;
        }
        for (String z : seen) if (z.startsWith("d:")) now.add(z);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        long today = f.parse(f.format(new Date())).getTime();
        JSONArray d = j.getJSONArray("dates");
        for (int i = 0; i < d.length(); i++) {
            JSONObject x = d.getJSONObject(i);
            if (x.isNull("date") || !ex.contains(x.getString("exam"))) continue;
            long left = Math.round((f.parse(x.getString("date")).getTime() - today) / 86400000.0);
            String step = left == 1 ? "1" : left > 1 && left <= 7 ? "7" : null;
            if (step == null) continue;
            String k = "d:" + x.getString("what") + x.getString("date") + step;
            if (now.add(k)) show(this, k.hashCode(), name(x.getString("exam")) + (left == 1 ? ": tomorrow" : ": in " + left + " days"), x.getString("what"));
        }
        s.edit().putStringSet("seen", now).apply();
    }
}
