package com.alehadas.screen;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    static final String URL = "https://beit-midrash-screen.aleh-hadas.workers.dev/";
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean loadedOk = false;
    private final Runnable retry = new Runnable() { @Override public void run() { if (web != null) web.loadUrl(URL); } };
    private final Runnable updateTick = new Runnable() {
        @Override public void run() { Updater.check(MainActivity.this); h.postDelayed(this, 6 * 60 * 60 * 1000L); }
    };
    private final Runnable periodic = new Runnable() {
        @Override public void run() { if (web != null && !loadedOk) web.loadUrl(URL); h.postDelayed(this, 10 * 60 * 1000); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideBars();
        createWeb();
        askOverlayOnce();
        registerNet();
        h.postDelayed(periodic, 10 * 60 * 1000);
        h.postDelayed(updateTick, 20 * 1000);
    }

    private void createWeb() {
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String u) { if (u != null && u.startsWith("http")) loadedOk = true; }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) { loadedOk = false; h.removeCallbacks(retry); h.postDelayed(retry, 10000); }
            }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                h.post(new Runnable() { @Override public void run() { recreateWeb(); } });
                return true;
            }
        });
        setContentView(web);
        web.loadUrl(URL);
    }

    private void recreateWeb() {
        try { if (web != null) { ((ViewGroup) web.getParent()).removeView(web); web.destroy(); } } catch (Exception ignored) { }
        createWeb();
    }

    private void registerNet() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) {
                    h.post(new Runnable() { @Override public void run() { if (web != null && !loadedOk) web.loadUrl(URL); } });
                }
            });
        } catch (Exception ignored) { }
    }

    private void askOverlayOnce() {
        if (Build.VERSION.SDK_INT < 23) return;
        SharedPreferences p = getSharedPreferences("s", MODE_PRIVATE);
        if (p.getBoolean("asked", false) || Settings.canDrawOverlays(this)) return;
        p.edit().putBoolean("asked", true).apply();
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) { }
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) hideBars(); }
    @Override protected void onResume() { super.onResume(); if (web != null) { web.onResume(); if (!loadedOk) web.loadUrl(URL); } }
    @Override protected void onPause() { super.onPause(); }
    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) return true; // kiosk: Back does nothing, Home still works
        if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_DPAD_CENTER && e.isLongPress()) { web.reload(); return true; }
        return super.onKeyDown(code, e);
    }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); if (web != null) web.destroy(); super.onDestroy(); }
}
