package com.alehadas.screen;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

/** Checks GitHub's latest release and installs a newer APK through PackageInstaller. */
public class Updater {
    static final String API = "https://api.github.com/repos/halehadas10/beit-midrash-screen/releases/latest";
    private static volatile boolean running = false;

    public static void check(final Activity a) {
        if (running) return;
        running = true;
        new Thread(new Runnable() {
            @Override public void run() {
                try { doCheck(a); } catch (Throwable ignored) { } finally { running = false; }
            }
        }).start();
    }

    private static String get(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        InputStream in = c.getInputStream();
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    private static void doCheck(final Activity a) throws Exception {
        JSONObject rel = new JSONObject(get(API));
        Matcher m = Pattern.compile("1\\.0\\.(\\d+)").matcher(rel.optString("name", ""));
        if (!m.find()) return;
        int remote = Integer.parseInt(m.group(1));
        int local = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
        if (remote <= local) return;
        String apkUrl = null;
        JSONArray assets = rel.optJSONArray("assets");
        if (assets != null) for (int i = 0; i < assets.length(); i++) {
            JSONObject x = assets.getJSONObject(i);
            if (x.optString("name").endsWith(".apk")) apkUrl = x.optString("browser_download_url");
        }
        if (apkUrl == null) return;
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            SharedPreferences p = a.getSharedPreferences("s", Context.MODE_PRIVATE);
            long last = p.getLong("askedInstall", 0);
            if (System.currentTimeMillis() - last > 24L * 3600 * 1000) {
                p.edit().putLong("askedInstall", System.currentTimeMillis()).apply();
                final Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()));
                a.runOnUiThread(new Runnable() { @Override public void run() { try { a.startActivity(i); } catch (Exception ignored) { } } });
            }
            return;
        }
        PackageInstaller pi = a.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(sp);
        PackageInstaller.Session s = pi.openSession(id);
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(apkUrl).openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(60000); c.setInstanceFollowRedirects(true);
            InputStream in = c.getInputStream();
            OutputStream out = s.openWrite("update.apk", 0, -1);
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            s.fsync(out); out.close(); in.close();
            Intent ri = new Intent(a, UpdateReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(a, id, ri, flags).getIntentSender());
        } catch (Exception e) { s.abandon(); throw e; }
        finally { s.close(); }
    }
}
