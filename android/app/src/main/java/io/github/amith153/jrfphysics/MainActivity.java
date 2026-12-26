package io.github.amith153.jrfphysics;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Insets;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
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

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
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
        s.setUserAgentString(s.getUserAgentString() + " JRFAndroid/2");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new WebChromeClient() {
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
        if (b == null || web.restoreState(b) == null) web.loadUrl(HOME);
    }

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
        web.evaluateJavascript("!!(window.jrfBack&&jrfBack())", v -> { if (!"true".equals(v)) moveTaskToBack(true); });
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        web.saveState(b);
    }

    @Override protected void onPause() { super.onPause(); web.onPause(); }

    @Override protected void onResume() { super.onResume(); web.onResume(); }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
