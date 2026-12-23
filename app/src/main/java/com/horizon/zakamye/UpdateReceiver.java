package com.horizon.zakamye;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;

/** Раз в сутки (в выбранное время) проверяет version.json и присылает уведомление о новой версии. Сам игру не скачивает. */
public class UpdateReceiver extends BroadcastReceiver {
    static final String ACT_CHECK = "com.horizon.zakamye.AUTO_CHECK";
    static final String CHANNEL = "updates";
    static final int NOTIF_ID = 1001;

    @Override public void onReceive(Context ctx, Intent i) {
        final Context app = ctx.getApplicationContext();
        if (i != null && ACT_CHECK.equals(i.getAction())) {
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try { runCheck(app); } catch (Throwable ignored) { } finally { pr.finish(); }
            }).start();
        } else {
            schedule(app, false); // после перезагрузки телефона или обновления приложения
        }
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("launcher", Context.MODE_PRIVATE); }

    /** Ставит (или снимает, если автопроверка выключена) ближайший будильник. retry = true — повторить через 3 часа, но не позже обычного времени. */
    static void schedule(Context ctx, boolean retry) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent in = new Intent(ctx, UpdateReceiver.class).setAction(ACT_CHECK);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 0, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean("auto_on", false)) { am.cancel(pi); return; }
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, p.getInt("auto_h", 3));
        c.set(Calendar.MINUTE, p.getInt("auto_m", 0));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long now = System.currentTimeMillis();
        if (c.getTimeInMillis() <= now + 60000) c.add(Calendar.DAY_OF_YEAR, 1);
        long t = c.getTimeInMillis();
        if (retry) t = Math.min(t, now + 3 * 3600 * 1000L);
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi); }
        catch (Exception e) { try { am.set(AlarmManager.RTC_WAKEUP, t, pi); } catch (Exception ignored) { } }
    }

    private static void runCheck(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean("auto_on", false)) return;
        boolean ok = false;
        if (networkOk(ctx, p.getBoolean("auto_wifi", true))) {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(MainActivity.UPDATE_BASE + "version.json?t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(5000); c.setReadTimeout(7000); c.setUseCaches(false);
                String json;
                try (InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                    json = o.toString("UTF-8");
                } finally { c.disconnect(); }
                VersionInfo vi = VersionInfo.parse(json);
                int cur = p.getInt("ver", MainActivity.BUNDLED_VERSION);
                boolean local = cur > MainActivity.BUNDLED_VERSION && new File(new File(ctx.getFilesDir(), "game"), "index.html").exists();
                int have = local ? cur : MainActivity.BUNDLED_VERSION;
                if (vi.version > have && p.getInt("notified_ver", 0) != vi.version) {
                    notifyUpdate(ctx, vi);
                    p.edit().putInt("notified_ver", vi.version).apply();
                }
                ok = true;
            } catch (Exception ignored) { }
        }
        schedule(ctx, !ok);
    }

    /** wifiOnly: только Wi-Fi/Ethernet; иначе — любая сеть с интернетом. */
    private static boolean networkOk(Context ctx, boolean wifiOnly) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            if (nc == null || !nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false;
            if (!wifiOnly) return true;
            return nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
        } catch (Exception e) { return false; }
    }

    private static void notifyUpdate(Context ctx, VersionInfo vi) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Обновления игры", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        StringBuilder big = new StringBuilder(vi.title());
        for (String ch : vi.changes) big.append("\n• ").append(ch);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CHANNEL) : new Notification.Builder(ctx);
        b.setSmallIcon(R.drawable.ic_stat_update)
                .setContentTitle("Horizon: Zakamye — доступно обновление")
                .setContentText(vi.headline())
                .setStyle(new Notification.BigTextStyle().bigText(vi.changes.isEmpty() ? vi.headline() : big.toString()))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setColor(0xFF78DC77);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_DEFAULT);
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            Bitmap bm = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.app_icon, o);
            if (bm != null) b.setLargeIcon(bm);
        } catch (Throwable ignored) { }
        nm.notify(NOTIF_ID, b.build());
    }
}
