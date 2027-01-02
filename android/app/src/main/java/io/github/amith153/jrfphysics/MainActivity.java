package io.github.amith153.jrfphysics;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.IOException;

/** Shows the practice site. A full copy is packed in the app and is used whenever the phone is offline. */
public class MainActivity extends Activity {
    private static final String HOST = "amith153.github.io";
    private static final String PATH = "/jrf-physics/";
    private static final String HOME = "https://" + HOST + PATH;
    private WebView web;
    private volatile boolean packed = false;   // the network failed on us: use the packed copy
    private ValueCallback<Uri[]> picking;
    private String wanted = "";              // exams chosen while Android asks for permission
    private View movie;                      // a video in full screen
    private WebChromeClient.CustomViewCallback movieEnd;
    private static volatile MainActivity now;   // for news from the updater

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        now = this;
        FrameLayout box = new FrameLayout(this);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.page));
        box.setBackgroundColor(getColor(R.color.page));
        box.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(box);
        if (Build.VERSION.SDK_INT >= 30) {   // keep clear of the status bar, the cut-out and the keyboard
            box.setOnApplyWindowInsetsListener((View v, WindowInsets in) -> {
                Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " JRFAndroid/4 JRFNews/" + AlertJob.have(this));
        web.setWebViewClient(new Client());
        packed = getIntent().getBooleanExtra("packed", false);   // the test in the emulator uses the packed copy, not the live site
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View v, CustomViewCallback cb) {
                if (movie != null) { cb.onCustomViewHidden(); return; }
                movie = v;
                movieEnd = cb;
                v.setBackgroundColor(0xFF000000);
                ((ViewGroup) getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(-1, -1));
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }

            @Override public void onHideCustomView() { endMovie(); }

            @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picking != null) picking.onReceiveValue(null);
                picking = cb;
                try {
                    startActivityForResult(p.createIntent(), 1);
                    return true;
                } catch (ActivityNotFoundException e) {
                    picking = null;
                    return false;
                }
            }
        });
        if (b == null || web.restoreState(b) == null) web.loadUrl(HOME + page(getIntent()));
        AlertJob.watch(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
                && !AlertJob.prefs(this).getBoolean("asked", false)) {   // once: needed to tell about new versions
            AlertJob.prefs(this).edit().putBoolean("asked", true).apply();
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 3);
        }
    }

    /** News from the updater for the page: get (with percent), install, newest, stop or fail. */
    static void update(String step, int percent) {
        MainActivity a = now;
        if (a != null) a.runOnUiThread(() -> a.web.evaluateJavascript("window.jrfUpd&&jrfUpd('" + step + "'," + percent + ")", null));
    }

    static boolean confirm(Intent ask) {
        MainActivity a = now;
        if (a == null) return false;
        try { a.startActivity(ask); return true; } catch (RuntimeException e) { return false; }
    }

    private static String page(Intent i) {
        String p = i == null ? null : i.getStringExtra("page");
        return "alerts".equals(p) || "new".equals(p) || "update".equals(p) ? "#" + p : "";
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String p = page(i);
        if (p.equals("#alerts")) web.evaluateJavascript("window.show&&show('alerts')", null);
        else if (!p.isEmpty()) web.evaluateJavascript("window.jrfNew&&jrfNew(" + p.equals("#update") + ")", null);
    }

    private void endMovie() {
        if (movie == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(movie);
        getWindow().getDecorView().setSystemUiVisibility(0);
        movie = null;
        movieEnd.onCustomViewHidden();
    }

    /** The page asks with jrf://alerts/on?e=NET,GATE or jrf://alerts/off. */
    private void alerts(Uri u) {
        if ("/off".equals(u.getPath())) { AlertJob.off(this); tell(); return; }
        String e = u.getQueryParameter("e");
        wanted = e == null ? "" : e.replaceAll("[^A-Z,]", "");
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 2);
        else start();
    }

    private void start() {
        boolean fresh = !AlertJob.prefs(this).getBoolean("on", false);
        AlertJob.on(this, wanted);
        if (fresh) AlertJob.show(this, 1, "Exam alerts are on", "You will hear when one of your exams announces something, and before its important dates.");
        tell();
    }

    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) {
        if (q != 2) return;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) start();
        else web.evaluateJavascript("alNote='Notifications are blocked. Allow them for JRF Physics in the phone settings, then try again.';window.jrfAlerts&&jrfAlerts(false)", null);
    }

    private void tell() { web.evaluateJavascript("window.jrfAlerts&&jrfAlerts(" + AlertJob.prefs(this).getBoolean("on", false) + ")", null); }

    private boolean online() {
        ConnectivityManager m = getSystemService(ConnectivityManager.class);
        Network n = m.getActiveNetwork();
        NetworkCapabilities c = n == null ? null : m.getNetworkCapabilities(n);
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private static boolean ours(Uri u) {
        return "https".equals(u.getScheme()) && HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith(PATH);
    }

    private static String type(String f) {
        if (f.endsWith(".html")) return "text/html";
        if (f.endsWith(".json")) return "application/json";
        if (f.endsWith(".js")) return "text/javascript";
        if (f.endsWith(".png")) return "image/png";
        if (f.endsWith(".webmanifest")) return "application/manifest+json";
        return null;
    }

    private class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
            Uri u = r.getUrl();
            if ("jrf".equals(u.getScheme())) {
                if (ours(Uri.parse(w.getUrl() == null ? "" : w.getUrl()))) {
                    if ("alerts".equals(u.getHost())) alerts(u);
                    if ("update".equals(u.getHost())) Updater.start(MainActivity.this);
                }
                return true;
            }
            if (ours(u) && !u.getPath().endsWith(".pdf") && !u.getPath().endsWith(".apk")) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE));
            } catch (ActivityNotFoundException e) { /* no browser on this phone */ }
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
            Uri u = r.getUrl();
            if (!"GET".equals(r.getMethod()) || !ours(u)) return null;
            if (r.isForMainFrame() && online() && !packed) return null;
            if (!packed && online()) return null;
            String f = u.getPath().substring(PATH.length());
            if (f.isEmpty()) f = "index.html";
            String t = type(f);
            if (t == null || f.contains("..")) return null;
            try {
                return new WebResourceResponse(t, t.startsWith("image") ? null : "utf-8", getAssets().open("site/" + f));
            } catch (IOException e) {
                return null;
            }
        }

        @Override public void onPageFinished(WebView w, String url) { tell(); }

        @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame() && ours(r.getUrl()) && !packed) {
                packed = true;
                w.post(() -> w.loadUrl(HOME));
            }
        }
    }

    @Override protected void onActivityResult(int q, int result, Intent d) {
        super.onActivityResult(q, result, d);
        if (q == 1 && picking != null) {
            picking.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, d));
            picking = null;
        }
    }

    @Override public void onBackPressed() {
        if (movie != null) { endMovie(); return; }
        web.evaluateJavascript("!!(window.jrfBack&&jrfBack())", v -> { if (!"true".equals(v)) moveTaskToBack(true); });
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        web.saveState(b);
    }

    @Override protected void onPause() { super.onPause(); web.onPause(); }

    @Override protected void onResume() { super.onResume(); web.onResume(); }

    @Override protected void onDestroy() { if (now == this) now = null; web.destroy(); super.onDestroy(); }
}
