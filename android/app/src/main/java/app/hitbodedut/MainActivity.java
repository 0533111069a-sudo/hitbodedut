package app.hitbodedut;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.InputStream;

/** מסך אחד: WebView שמציג את האפליקציה (web/index.html) מתוך קבצי האפליקציה עצמה. */
public class MainActivity extends Activity {

    /** כתובת https פנימית שמוגשת מתוך assets, כדי שלדף יהיה מקור מאובטח ויציב (localStorage, crypto). */
    static final String HOST = "appassets.androidplatform.net";
    static final String START = "https://" + HOST + "/assets/index.html";

    private WebView web;
    private FrameLayout root;
    private Uri remote;          // האתר החי (מ-config.json → webUrl)
    private boolean fellBack;    // אם אין אינטרנט: עוברים לעותק שבתוך האפליקציה

    /** דף "שלנו" = העותק שבתוך האפליקציה או האתר החי. כל השאר נפתח מחוץ לאפליקציה (וואטסאפ, חיוג, קישורים). */
    private boolean isOurs(Uri u) {
        if (u == null || u.getHost() == null) return false;
        if (HOST.equals(u.getHost())) return true;
        return remote != null && remote.getHost().equals(u.getHost())
                && u.getPath() != null && u.getPath().startsWith(remote.getPath() == null ? "/" : remote.getPath());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#F6F1E7"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F6F1E7"));
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // מאנדרואיד 15 האפליקציה מצוירת מתחת לפסי המערכת: מרווחים כדי שהתוכן לא יוסתר
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets b = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportZoom(false);

        web.addJavascriptInterface(new Bridge(this), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith("/assets/")) {
                    String path = u.getPath().substring("/assets/".length());
                    try {
                        InputStream in = getAssets().open(path);
                        return new WebResourceResponse(mime(path), "utf-8", in);
                    } catch (Exception e) {
                        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                    }
                }
                return null;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame() && !fellBack && remote != null && remote.getHost().equals(req.getUrl().getHost())) {
                    fellBack = true;
                    view.loadUrl(START);
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest req, WebResourceResponse res) {
                if (req.isForMainFrame() && !fellBack && res.getStatusCode() >= 400
                        && remote != null && remote.getHost().equals(req.getUrl().getHost())) {
                    fellBack = true;
                    view.loadUrl(START);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (isOurs(u)) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) { }
                return true;
            }
        });

        String w = getString(R.string.web_url);
        remote = (w == null || w.isEmpty()) ? null : Uri.parse(w);
        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(remote != null ? remote.toString() : START);

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        applyTheme("#F6F1E7", false);
    }

    private static String mime(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json") || p.endsWith(".webmanifest")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    /** כפתור "חזרה": קודם הדף סוגר חלון או חוזר למסך הבית; אם אין לאן, האפליקציה יורדת לרקע. */
    private void handleBack() {
        web.evaluateJavascript("(window.hitbBack&&window.hitbBack())?'1':'0'", v -> {
            if (v == null || !v.contains("1")) moveTaskToBack(true);
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    // ── נקראים מתוך Bridge ──

    void keepScreenOn(boolean on) {
        runOnUiThread(() -> {
            if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    @SuppressWarnings("deprecation")
    void applyTheme(String bg, boolean dark) {
        runOnUiThread(() -> {
            int c;
            try { c = Color.parseColor(bg); } catch (Exception e) { return; }
            root.setBackgroundColor(c);
            web.setBackgroundColor(c);
            Window w = getWindow();
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(c);
                w.setNavigationBarColor(c);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController ic = w.getInsetsController();
                if (ic != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ic.setSystemBarsAppearance(dark ? 0 : mask, mask);
                }
            } else {
                View d = w.getDecorView();
                int f = d.getSystemUiVisibility();
                int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                d.setSystemUiVisibility(dark ? (f & ~light) : (f | light));
            }
        });
    }

    void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7));
        }
    }
}
