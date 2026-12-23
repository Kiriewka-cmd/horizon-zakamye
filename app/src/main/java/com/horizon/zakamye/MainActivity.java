package com.horizon.zakamye;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import org.json.JSONTokener;
import android.content.SharedPreferences;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.animation.AnimatorSet;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.animation.LinearInterpolator;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.widget.ScrollView;
import android.widget.Toast;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Path;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.widget.Switch;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.webkit.WebViewAssetLoader;
import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    // OWNER/REPO подставляется автоматически при сборке в GitHub Actions
    static final String UPDATE_BASE = "https://raw.githubusercontent.com/OWNER/REPO/main/game/";
    static final String ZIP_URL = "https://github.com/OWNER/REPO/releases/latest/download/game.zip";
    static final String MUSIC_API = "https://api.github.com/repos/OWNER/REPO/contents/game/music";
    static final int BUNDLED_VERSION = 19;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private File gameDir, musicDir;
    private WebView web;
    private LinearLayout launcher;
    private TextView status, verChip;
    private GlassProgress bar;
    private Button play, check;
    private int cPrimary, cTertiary, cBg;
    private View launcherRootView;
    private static final int REQ_RESTORE = 7, REQ_SAVE = 8;
    private String pendingBackupJson;
    private Button restore;
    private Runnable pendingAfterLoad;
    private boolean paused = false;
    private boolean gameLoaded = false, updating = false, inGame = false;
    static final String TG_URL = "https://t.me/kyzore";
    static final int REQ_NOTIF = 21;
    static final int STATUS_COLOR = 0xFFE6E1E9;
    static final Locale RU = new Locale("ru", "RU");
    private LinearLayout mainRow, dlRow, autoOpts;
    private Button pauseBtn, cancelBtn;
    private TextView netWifiBtn, netAnyBtn, autoTimeBtn;
    private volatile boolean dlPaused = false, dlCancelled = false, dlRunning = false;
    private TextView statsView;
    private FrameLayout settingsOverlay;
    private long sessionStart = 0;
    private final Runnable tick = new Runnable() {
        @Override public void run() { if (sessionStart > 0) { commitSession(); ui.postDelayed(this, 30000); } }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        gameDir = new File(getFilesDir(), "game");
        gameDir.mkdirs();
        musicDir = new File(gameDir, "music");
        musicDir.mkdirs();

        initColors();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(cBg);
        setContentView(root);

        web = buildWebView();
        web.setVisibility(View.GONE);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        // --- экран лаунчера: фон + светящиеся пятна + стеклянная карточка ---
        FrameLayout launcherRoot = new FrameLayout(this);
        launcherRoot.setBackgroundColor(cBg);
        ImageView bg = new ImageView(this);
        bg.setImageResource(R.drawable.bg_launcher);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        launcherRoot.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        View scrim = new View(this);
        scrim.setBackgroundColor(alpha(cBg, 0x70));
        launcherRoot.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        launcherRoot.addView(orb(cPrimary, 420, Gravity.TOP | Gravity.START, -120, -120, 7000, 40, 30));
        launcherRoot.addView(orb(cTertiary, 380, Gravity.BOTTOM | Gravity.END, 0, 0, 9000, -50, -30));
        launcherRoot.addView(orb(mix(cPrimary, cTertiary), 300, Gravity.CENTER, 160, -60, 11000, 30, 50));
        launcher = new LinearLayout(this);
        launcher.setOrientation(LinearLayout.VERTICAL);
        launcher.setGravity(Gravity.CENTER);
        launcherRoot.addView(launcher, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(28), dp(24), dp(28), dp(24));
        card.setBackground(glass(dp(32), 0x40, 0x12, 0x66));
        if (Build.VERSION.SDK_INT >= 21) card.setElevation(dp(12));

        TextView title = text("HORIZON", 34, Color.WHITE, true);
        title.setLetterSpacing(0.18f);
        TextView sub = text("ZAKAMYE", 13, cPrimary, true);
        sub.setLetterSpacing(0.5f);
        verChip = text("", 12, Color.WHITE, false);
        verChip.setPadding(dp(14), dp(5), dp(14), dp(5));
        verChip.setBackground(glass(dp(20), 0x30, 0x10, 0x55));
        status = text("Проверка обновлений…", 14, 0xFFE6E1E9, false);
        bar = new GlassProgress(this);

        play = pill("ИГРАТЬ", true);
        play.setOnClickListener(v -> startGame());
        check = pill("Проверить версию", false);
        check.setOnClickListener(v -> checkUpdate(true));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(54), 1f);
        rp.rightMargin = dp(6);
        LinearLayout.LayoutParams rp2 = new LinearLayout.LayoutParams(0, dp(54), 1f);
        rp2.leftMargin = dp(6);
        row.addView(check, rp);
        row.addView(play, rp2);

        card.addView(title);
        card.addView(sub, lp(0, 0));
        card.addView(verChip, lp(0, 16));
        statsView = text("", 12, 0xCCFFFFFF, false);
        statsView.setPadding(dp(14), dp(5), dp(14), dp(5));
        statsView.setBackground(glass(dp(20), 0x24, 0x0C, 0x44));
        card.addView(statsView, lp(0, 8));
        card.addView(status, lp(0, 16));
        card.addView(bar, lp2(300, 8, 14));
        card.addView(row, lp2(400, 54, 24));
        mainRow = row;

        // на время загрузки ряд кнопок заменяется на «Отмена / Пауза»
        cancelBtn = pill("Отмена", false);
        pauseBtn = pill("Пауза", true);
        cancelBtn.setOnClickListener(v -> confirmCancel());
        pauseBtn.setOnClickListener(v -> {
            if (!dlRunning) return;
            dlPaused = !dlPaused;
            pauseBtn.setText(dlPaused ? "Продолжить" : "Пауза");
        });
        dlRow = new LinearLayout(this);
        dlRow.setOrientation(LinearLayout.HORIZONTAL);
        dlRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dp1 = new LinearLayout.LayoutParams(0, dp(54), 1f);
        dp1.rightMargin = dp(6);
        LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(0, dp(54), 1f);
        dp2.leftMargin = dp(6);
        dlRow.addView(cancelBtn, dp1);
        dlRow.addView(pauseBtn, dp2);
        dlRow.setVisibility(View.GONE);
        card.addView(dlRow, lp2(400, 54, 24));
        restore = pill("Восстановить", false);
        restore.setTextSize(13);
        restore.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_RESTORE);
        });
        Button backup = pill("Сохранить копию", false);
        backup.setTextSize(13);
        backup.setOnClickListener(v -> manualBackup());
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        r1.rightMargin = dp(6);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        r2.leftMargin = dp(6);
        row2.addView(backup, r1);
        row2.addView(restore, r2);
        card.addView(row2, lp2(400, 44, 12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(460), -2);
        launcher.addView(card, cp);
        root.addView(launcherRoot, new FrameLayout.LayoutParams(-1, -1));
        launcherRootView = launcherRoot;

        // Telegram (правый верхний угол) и настройки левее него
        IconBtn tg = new IconBtn(this, 0);
        tg.setContentDescription("Telegram");
        tg.setOnClickListener(v -> openTelegram());
        FrameLayout.LayoutParams tgp = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        tgp.topMargin = dp(16); tgp.setMarginEnd(dp(20));
        launcherRoot.addView(tg, tgp);
        IconBtn cfg = new IconBtn(this, 1);
        cfg.setContentDescription("Настройки");
        cfg.setOnClickListener(v -> openSettings());
        FrameLayout.LayoutParams cfp = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        cfp.topMargin = dp(16); cfp.setMarginEnd(dp(20 + 46 + 10));
        launcherRoot.addView(cfg, cfp);
        buildSettings(launcherRoot);

        refreshVersionLabel();
        refreshStats();

        UpdateReceiver.schedule(this, false);
        checkUpdate(false);
    }

    private int curVersion() { return prefs.getInt("ver", BUNDLED_VERSION); }
    private boolean hasLocal() { return curVersion() > BUNDLED_VERSION && new File(gameDir, "index.html").exists(); }

    private void refreshVersionLabel() { verChip.setText("Версия игры  v" + (hasLocal() ? curVersion() : BUNDLED_VERSION)); }

    private void checkUpdate(final boolean manual) {
        if (updating) return;
        updating = true;
        if (manual) prefs.edit().remove("skip_ver").apply();
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(UpdateReceiver.NOTIF_ID); } catch (Exception ignored) { }
        play.setEnabled(false);
        check.setEnabled(false);
        status.setTextColor(STATUS_COLOR);
        status.setText("Проверка обновлений…");
        bar.setIndeterminate(true);
        final boolean[] keepBar = {false};
        new Thread(() -> {
            try {
                String json = httpString(UPDATE_BASE + "version.json?t=" + System.currentTimeMillis());
                final VersionInfo vi = VersionInfo.parse(json);
                prefs.edit().putBoolean("zipmode", vi.zip).apply();
                final int rem = vi.version;
                int have = hasLocal() ? curVersion() : BUNDLED_VERSION;
                if (rem > have) {
                    if (vi.zip) {
                        if (!manual && prefs.getInt("skip_ver", 0) == rem) {
                            keepBar[0] = true;
                            ui.post(() -> status.setText("Доступна " + vi.headline() + " — нажмите «Проверить версию»"));
                        } else {
                            installZip(vi);
                        }
                    } else {
                        ui.post(() -> { status.setText("Скачивание обновления v" + rem + "…"); bar.setIndeterminate(false); bar.setProgress(0); });
                        File tmp = new File(gameDir, "index.tmp");
                        download(UPDATE_BASE + "index.html?t=" + System.currentTimeMillis(), tmp);
                        File dst = new File(gameDir, "index.html");
                        if (dst.exists()) dst.delete();
                        if (!tmp.renameTo(dst)) throw new IOException("rename");
                        prefs.edit().putInt("ver", rem).apply();
                        ui.post(() -> { gameLoaded = false; status.setText("Обновлено до v" + rem + " ✓"); });
                    }
                } else {
                    ui.post(() -> status.setText("У вас последняя версия ✓"));
                }
            } catch (CancelledException e) {
                keepBar[0] = true;
                ui.post(() -> { bar.setProgress(0); status.setText("Загрузка отменена. «Проверить версию» — начать заново"); });
            } catch (NoSpaceException e) {
                keepBar[0] = true;
                final String m = e.getMessage();
                ui.post(() -> { bar.setProgress(0); status.setTextColor(0xFFFFB4AB); status.setText(m); });
            } catch (ResumableFail e) {
                keepBar[0] = true;
                final String m = e.getMessage();
                ui.post(() -> status.setText(m));
            } catch (Exception e) {
                ui.post(() -> status.setText("Нет связи с сервером обновлений — запуск сохранённой версии"));
            }
            ui.post(() -> {
                updating = false; showDownloadControls(false); bar.setIndeterminate(false);
                if (!keepBar[0]) bar.setProgress(100);
                play.setEnabled(true); refreshVersionLabel();
            });
            if (!prefs.getBoolean("zipmode", false)) syncMusic();
            ui.post(() -> check.setEnabled(true));
        }).start();
    }

    private void showDownloadControls(boolean show) {
        mainRow.setVisibility(show ? View.GONE : View.VISIBLE);
        dlRow.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void confirmCancel() {
        if (!dlRunning) return;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Отменить загрузку?")
                .setMessage("Скачанная часть будет удалена, в следующий раз загрузка начнётся заново. Чтобы продолжить позже, нажмите «Пауза».")
                .setPositiveButton("Отменить загрузку", (d, w) -> { dlCancelled = true; status.setText("Отмена…"); })
                .setNegativeButton("Продолжить", null)
                .show();
    }

    /** Скачивает музыку из game/music репозитория в память приложения (только недостающие файлы). Вызывать из фонового потока. */
    private void syncMusic() {
        try {
            HttpURLConnection c = open(MUSIC_API);
            c.setRequestProperty("User-Agent", "HorizonLauncher");
            c.setRequestProperty("Accept", "application/vnd.github+json");
            String json;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                json = o.toString("UTF-8");
            } finally { c.disconnect(); }
            JSONArray arr = new JSONArray(json);
            List<String[]> need = new ArrayList<>();
            int total = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (!"file".equals(o.optString("type"))) continue;
                String name = o.getString("name"), low = name.toLowerCase();
                if (!(low.endsWith(".mp3") || low.endsWith(".ogg") || low.endsWith(".m4a") || low.endsWith(".wav") || low.endsWith(".aac"))) continue;
                total++;
                File f = new File(musicDir, name);
                if (!(f.exists() && f.length() == o.optLong("size", -1))) need.add(new String[]{name, o.getString("download_url")});
            }
            if (total == 0) return;
            final int tot = total;
            if (need.isEmpty()) { ui.post(() -> status.setText("Музыка: " + tot + " треков ✓")); return; }
            int ok = 0;
            for (int i = 0; i < need.size(); i++) {
                final int idx = i + 1, cnt = need.size();
                ui.post(() -> { status.setText("Скачивание музыки " + idx + "/" + cnt + "…"); bar.setIndeterminate(false); bar.setProgress(0); });
                try {
                    File tmp = new File(musicDir, need.get(i)[0] + ".part");
                    download(need.get(i)[1], tmp);
                    File dst = new File(musicDir, need.get(i)[0]);
                    if (dst.exists()) dst.delete();
                    if (tmp.renameTo(dst)) ok++;
                } catch (Exception ignored) { }
            }
            final int okf = ok, cnt = need.size();
            ui.post(() -> { bar.setProgress(100); status.setText(okf == cnt ? "Музыка загружена ✓ (" + tot + " треков)" : "Музыка: скачано " + okf + " из " + cnt + " — повторите проверку"); });
        } catch (Exception e) {
            // нет интернета или нет папки game/music — тихо пропускаем
        }
    }

    private static class CancelledException extends IOException { CancelledException() { super("cancelled"); } }
    private static class NoSpaceException extends IOException { NoSpaceException(String m) { super(m); } }
    private static class ResumableFail extends IOException { ResumableFail(String m) { super(m); } }

    /** Скачивает game.zip из последнего Release с докачкой, проверяет место, распаковывает и заменяет папку игры. Вызывать из фонового потока. */
    private void installZip(final VersionInfo vi) throws IOException {
        final int remote = vi.version;
        new File(getFilesDir(), "game_update.zip").delete();
        final File part = new File(getFilesDir(), "game_update.part");
        if (prefs.getInt("dl_ver", 0) != remote) {
            part.delete();
            prefs.edit().putInt("dl_ver", remote).remove("dl_valid").apply();
        }
        ui.post(() -> { status.setText("Подготовка загрузки v" + remote + "…"); bar.setIndeterminate(true); });

        // пробный запрос: узнаём размер файла и «отпечаток» (ETag), чтобы докачка не склеила части разных версий
        long total; String valid;
        HttpURLConnection pc = open(ZIP_URL);
        try {
            pc.setRequestProperty("Range", "bytes=0-0");
            int code = pc.getResponseCode();
            if (code != 200 && code != 206) throw new IOException("HTTP " + code);
            total = totalFrom(pc, code);
            valid = validatorOf(pc);
        } finally { pc.disconnect(); }
        if (total <= 0) total = vi.size;
        String saved = prefs.getString("dl_valid", null);
        if (part.exists() && saved != null && valid != null && !saved.equals(valid)) part.delete();
        if (valid != null) prefs.edit().putString("dl_valid", valid).apply();
        if (total > 0 && part.length() > total) part.delete();

        // место: докачать остаток + распаковать (+ запас 50 МБ)
        if (total > 0) {
            long remaining = Math.max(0, total - part.length());
            long unpacked = vi.unpacked > 0 ? vi.unpacked : (long) (total * 1.15);
            long need = remaining + unpacked + 50L * 1048576L;
            long free = new StatFs(getFilesDir().getPath()).getAvailableBytes();
            if (free < need) throw new NoSpaceException("Недостаточно места: нужно " + fmtMb(need) + ", свободно " + fmtMb(free));
        }

        try {
            downloadZip(part, total, valid);
        } catch (CancelledException ce) {
            part.delete();
            prefs.edit().remove("dl_valid").remove("dl_ver").putInt("skip_ver", remote).apply();
            throw ce;
        }

        ui.post(() -> { status.setText("Распаковка…"); bar.setIndeterminate(true); });
        File tmpDir = new File(getFilesDir(), "game_tmp");
        deleteRec(tmpDir);
        tmpDir.mkdirs();
        try {
            String base = tmpDir.getCanonicalPath() + File.separator;
            try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(new FileInputStream(part), 65536))) {
                ZipEntry e; byte[] buf = new byte[65536];
                while ((e = zin.getNextEntry()) != null) {
                    File out = new File(tmpDir, e.getName());
                    if (!out.getCanonicalPath().startsWith(base)) continue;
                    if (e.isDirectory()) { out.mkdirs(); continue; }
                    out.getParentFile().mkdirs();
                    try (FileOutputStream fo = new FileOutputStream(out)) { int n; while ((n = zin.read(buf)) > 0) fo.write(buf, 0, n); }
                }
            }
        } catch (IOException | RuntimeException ex) {
            // архив повреждён — сбрасываем докачку, чтобы следующая попытка скачала файл заново
            part.delete();
            prefs.edit().remove("dl_valid").remove("dl_ver").apply();
            deleteRec(tmpDir);
            throw ex;
        }
        part.delete();
        prefs.edit().remove("dl_valid").remove("dl_ver").remove("skip_ver").apply();
        File root = tmpDir;
        if (!new File(root, "index.html").exists()) {
            File[] kids = tmpDir.listFiles();
            if (kids != null && kids.length == 1 && kids[0].isDirectory() && new File(kids[0], "index.html").exists()) root = kids[0];
        }
        if (!new File(root, "index.html").exists()) { deleteRec(tmpDir); throw new IOException("в архиве нет index.html"); }
        deleteRec(gameDir);
        if (!root.renameTo(gameDir)) throw new IOException("rename");
        deleteRec(tmpDir);
        gameDir.mkdirs(); musicDir.mkdirs();
        prefs.edit().putInt("ver", remote).apply();
        ui.post(() -> { gameLoaded = false; status.setText("Обновлено до v" + remote + " ✓"); });
    }

    /** Загрузка с докачкой (HTTP Range), паузой, отменой и автоповтором при обрыве связи. */
    private void downloadZip(final File part, long total, final String valid) throws IOException {
        dlCancelled = false; dlPaused = false; dlRunning = true;
        final int p0 = pctOf(part.length(), total);
        ui.post(() -> { pauseBtn.setText("Пауза"); showDownloadControls(true); bar.setIndeterminate(false); bar.setProgress(p0); });
        int fails = 0;
        long offlineSince = 0;
        boolean done = false, pausedShown = false;
        double ema = 0;
        try {
            while (!done) {
                if (dlCancelled) throw new CancelledException();
                long off = part.length();
                if (total > 0 && off == total) break;
                if (dlPaused) {
                    if (!pausedShown) {
                        pausedShown = true;
                        final int pp = pctOf(off, total);
                        final String m = "Пауза · " + pp + "%" + (total > 0 ? " (" + fmtMb(off) + " из " + fmtMb(total) + ")" : "");
                        ui.post(() -> { status.setText(m); bar.setProgress(pp); });
                    }
                    sleepMs(200);
                    continue;
                }
                pausedShown = false;
                if (!isOnline()) {
                    long now = SystemClock.elapsedRealtime();
                    if (offlineSince == 0) offlineSince = now;
                    if (now - offlineSince > 600000) throw new ResumableFail(interruptedMsg(off, total));
                    final String m = "Нет сети — ждём подключения · " + pctOf(off, total) + "%";
                    ui.post(() -> status.setText(m));
                    sleepMs(1000);
                    continue;
                }
                offlineSince = 0;
                HttpURLConnection c = null;
                try {
                    c = open(ZIP_URL);
                    c.setReadTimeout(15000);
                    if (off > 0) {
                        c.setRequestProperty("Range", "bytes=" + off + "-");
                        if (valid != null) c.setRequestProperty("If-Range", valid);
                    }
                    int code = c.getResponseCode();
                    boolean append = false;
                    if (code == 206) {
                        append = true;
                        long t = totalFrom(c, 206);
                        if (t > 0) total = t;
                    } else if (code == 200) {
                        off = 0; // сервер отдаёт файл с начала (файл изменился или Range не поддерживается)
                        long cl = c.getContentLengthLong();
                        if (cl > 0) total = cl;
                    } else if (code == 416) {
                        part.delete();
                        throw new IOException("HTTP 416");
                    } else {
                        throw new IOException("HTTP " + code);
                    }
                    final long startOff = off;
                    long got = off, lastB = off, lastT = SystemClock.elapsedRealtime();
                    try (InputStream in = c.getInputStream(); FileOutputStream o = new FileOutputStream(part, append)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while (!dlCancelled && !dlPaused) {
                            n = in.read(buf);
                            if (n < 0) { done = true; break; }
                            o.write(buf, 0, n);
                            got += n;
                            long now = SystemClock.elapsedRealtime();
                            if (now - lastT >= 500) {
                                double inst = (got - lastB) * 1000.0 / (now - lastT);
                                ema = ema == 0 ? inst : ema * 0.7 + inst * 0.3;
                                lastT = now; lastB = got;
                                final int pct = pctOf(got, total);
                                final String line = progressLine(got, total, ema);
                                ui.post(() -> { bar.setProgress(pct); status.setText(line); });
                            }
                        }
                    }
                    if (got > startOff) fails = 0;
                    if (done && total > 0 && part.length() != total) { done = false; throw new IOException("incomplete"); }
                } catch (IOException e) {
                    if (dlCancelled) throw new CancelledException();
                    if (dlPaused) continue;
                    if (++fails > 8) throw new ResumableFail(interruptedMsg(part.length(), total));
                    ema = 0;
                    for (int i = Math.min(15, 2 * fails); i > 0 && !dlCancelled && !dlPaused; i--) {
                        final String m = "Связь потеряна · повтор через " + i + " с · " + pctOf(part.length(), total) + "%";
                        ui.post(() -> status.setText(m));
                        sleepMs(1000);
                    }
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        } finally {
            dlRunning = false;
            ui.post(() -> showDownloadControls(false));
        }
    }

    private String interruptedMsg(long got, long total) {
        return "Загрузка прервана на " + pctOf(got, total) + "% — нажмите «Проверить версию», докачаю с этого места";
    }

    private static long totalFrom(HttpURLConnection c, int code) {
        if (code == 206) {
            String cr = c.getHeaderField("Content-Range"); // bytes 0-0/576000000
            if (cr != null && cr.contains("/")) {
                try { return Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1).trim()); } catch (NumberFormatException ignored) { }
            }
            return -1;
        }
        return c.getContentLengthLong();
    }

    private static String validatorOf(HttpURLConnection c) {
        String et = c.getHeaderField("ETag");
        if (et != null && !et.startsWith("W/")) return et;
        return c.getHeaderField("Last-Modified");
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return true; }
    }

    private static void sleepMs(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }

    private static int pctOf(long a, long t) { return t > 0 ? (int) Math.min(100, a * 100 / t) : 0; }

    private String progressLine(long got, long total, double speed) {
        StringBuilder sb = new StringBuilder();
        if (total > 0) sb.append(pctOf(got, total)).append("%"); else sb.append(fmtMb(got));
        sb.append(" · ").append(speed > 0 ? fmtSpeed(speed) : "…");
        if (total > 0 && speed > 0) sb.append(" · осталось ~").append(fmtEta((total - got) / speed));
        return sb.toString();
    }

    private static String fmtMb(long b) {
        double mb = b / 1048576.0;
        if (mb >= 1024) return String.format(RU, "%.1f ГБ", mb / 1024.0);
        return String.format(RU, "%d МБ", Math.round(mb));
    }

    private static String fmtSpeed(double bps) {
        double mb = bps / 1048576.0;
        return mb >= 1 ? String.format(RU, "%.1f МБ/с", mb) : String.format(RU, "%d КБ/с", Math.round(bps / 1024.0));
    }

    private static String fmtEta(double sec) {
        long s = Math.round(sec);
        if (s < 60) return Math.max(1, s) + " сек";
        long m = (s + 30) / 60;
        if (m < 60) return m + " мин";
        return (m / 60) + " ч " + (m % 60) + " мин";
    }

    private void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRec(k);
        f.delete();
    }

    /** Отдаёт файлы из папки игры по адресу https://appassets.androidplatform.net/... с правильными типами. */
    private class FileHandler implements WebViewAssetLoader.PathHandler {
        private final File root;
        FileHandler(File r) { root = r; }
        @Override public WebResourceResponse handle(String path) {
            Map<String, String> h = new HashMap<>();
            h.put("Access-Control-Allow-Origin", "*");
            try {
                File f = new File(root, Uri.decode(path)).getCanonicalFile();
                if (f.getPath().startsWith(root.getCanonicalPath() + File.separator) && f.isFile()) {
                    String mime = mimeOf(f.getName());
                    return new WebResourceResponse(mime, mime.startsWith("text/") || mime.endsWith("json") || mime.endsWith("javascript") ? "UTF-8" : null,
                            200, "OK", h, new FileInputStream(f));
                }
            } catch (Exception ignored) { }
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", h, new ByteArrayInputStream(new byte[0]));
        }
    }

    private static String mimeOf(String name) {
        String n = name.toLowerCase();
        String[][] m = {{".html", "text/html"}, {".htm", "text/html"}, {".js", "text/javascript"}, {".mjs", "text/javascript"}, {".css", "text/css"},
                {".json", "application/json"}, {".wasm", "application/wasm"}, {".glb", "model/gltf-binary"}, {".gltf", "model/gltf+json"},
                {".png", "image/png"}, {".jpg", "image/jpeg"}, {".jpeg", "image/jpeg"}, {".webp", "image/webp"}, {".svg", "image/svg+xml"}, {".gif", "image/gif"},
                {".mp3", "audio/mpeg"}, {".ogg", "audio/ogg"}, {".wav", "audio/wav"}, {".m4a", "audio/mp4"}, {".aac", "audio/aac"},
                {".ttf", "font/ttf"}, {".woff", "font/woff"}, {".woff2", "font/woff2"}, {".txt", "text/plain"}};
        for (String[] e : m) if (n.endsWith(e[0])) return e[1];
        return "application/octet-stream";
    }

    private String httpString(String u) throws IOException {
        HttpURLConnection c = open(u);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    private void download(String u, File out) throws IOException {
        HttpURLConnection c = open(u);
        long total = c.getContentLengthLong();
        try (InputStream in = c.getInputStream(); FileOutputStream o = new FileOutputStream(out)) {
            byte[] buf = new byte[32768]; int n; long got = 0; int last = -1;
            while ((n = in.read(buf)) > 0) {
                o.write(buf, 0, n); got += n;
                if (total > 0) { final int p = (int) (got * 100 / total); if (p != last) { last = p; ui.post(() -> bar.setProgress(p)); } }
            }
        } finally { c.disconnect(); }
        if (out.length() < 1000) throw new IOException("too small");
    }

    private HttpURLConnection open(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(6000); c.setReadTimeout(20000);
        c.setUseCaches(false);
        return c;
    }

    private WebView buildWebView() {
        WebView w = new WebView(this);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/music/", new FileHandler(musicDir))
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .addPathHandler("/game/", new FileHandler(gameDir))
                .build();
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        w.setBackgroundColor(0xFF101827);
        w.setWebChromeClient(new WebChromeClient());
        w.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                if (pendingAfterLoad != null) { Runnable r = pendingAfterLoad; pendingAfterLoad = null; r.run(); }
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
        });
        return w;
    }

    private void startGame() {
        if (updating) return;
        if (!gameLoaded) loadGame();
        web.setVisibility(View.VISIBLE);
        launcherRootView.setVisibility(View.GONE);
        web.onResume();
        inGame = true;
        startSession();
    }

    private void loadGame() {
        web.loadUrl(hasLocal() ? "https://appassets.androidplatform.net/game/index.html"
                               : "https://appassets.androidplatform.net/assets/index.html");
        gameLoaded = true;
    }

    private void showLauncher() {
        exportSave();
        web.setVisibility(View.GONE);
        launcherRootView.setVisibility(View.VISIBLE);
        inGame = false;
        stopSession();
        refreshStats();
        ui.postDelayed(() -> { if (!inGame) web.onPause(); }, 900);
    }

    // ---------- сохранения: резервная копия localStorage в Documents/HorizonZakamye ----------
    private void withWeb(Runnable r) {
        if (gameLoaded) { r.run(); return; }
        pendingAfterLoad = r;
        loadGame();
    }

    /** Снимает копию сохранений игры в Documents/HorizonZakamye/horizon_save.json (Android 10+, без разрешений). */
    private void exportSave() {
        if (!gameLoaded) return;
        web.evaluateJavascript("JSON.stringify(Object.assign({},localStorage))", val -> {
            try {
                if (val == null || val.equals("null")) return;
                String json = (String) new JSONTokener(val).nextValue();
                if (json == null || json.length() < 3) { status.setText("Автокопия: в игре пока нет сохранений"); return; }
                writeBackup(json);
            } catch (Exception ignored) { }
        });
    }

    private void writeBackup(final String json) {
        if (Build.VERSION.SDK_INT < 29) { status.setText("Автокопия работает на Android 10+. Используйте «Сохранить копию»"); return; }
        new Thread(() -> {
            try {
                ContentResolver cr = getContentResolver();
                Uri col = MediaStore.Files.getContentUri("external");
                String rel = Environment.DIRECTORY_DOCUMENTS + "/HorizonZakamye/";
                cr.delete(col, MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                        new String[]{"horizon_save.json", rel});
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, "horizon_save.json");
                v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
                Uri u = cr.insert(col, v);
                if (u == null) throw new IOException("insert вернул null");
                try (OutputStream o = cr.openOutputStream(u)) { o.write(json.getBytes("UTF-8")); }
                ui.post(() -> status.setText("Копия сохранения обновлена ✓ (Документы/HorizonZakamye)"));
            } catch (Exception e) {
                final String m = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
                ui.post(() -> status.setText("Автокопия не удалась — " + m + ". Используйте «Сохранить копию»"));
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == REQ_SAVE) {
            try (OutputStream o = getContentResolver().openOutputStream(data.getData(), "wt")) {
                o.write(pendingBackupJson.getBytes("UTF-8"));
                status.setText("Копия сохранена ✓");
            } catch (Exception e) { status.setText("Не удалось сохранить копию: " + e.getMessage()); }
            return;
        }
        if (req != REQ_RESTORE) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData()); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            byte[] bytes = o.toByteArray();
            new JSONObject(new String(bytes, "UTF-8")); // проверка, что это JSON
            final String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
            withWeb(() -> applyRestore(b64));
        } catch (Exception e) {
            status.setText("Не удалось прочитать файл сохранения");
        }
    }

    private void manualBackup() {
        withWeb(() -> web.evaluateJavascript("JSON.stringify(Object.assign({},localStorage))", val -> {
            try {
                String json = (String) new JSONTokener(val).nextValue();
                if (json == null || json.length() < 3) { status.setText("В игре пока нет сохранений"); return; }
                pendingBackupJson = json;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, "horizon_save.json");
                startActivityForResult(i, REQ_SAVE);
            } catch (Exception e) { status.setText("Не удалось прочитать сохранение игры"); }
        }));
    }

    private void applyRestore(String b64) {
        String js = "(function(){try{var b=atob('" + b64 + "');var u=Uint8Array.from(b,function(c){return c.charCodeAt(0)});"
                + "var d=JSON.parse(new TextDecoder().decode(u));for(var k in d)localStorage.setItem(k,d[k]);return 'ok'}catch(e){return 'err'}})()";
        web.evaluateJavascript(js, r -> {
            if (r != null && r.contains("ok")) { status.setText("Сохранение восстановлено ✓"); web.reload(); }
            else status.setText("Не удалось восстановить сохранение");
            ui.postDelayed(() -> { if (!inGame) web.onPause(); }, 1500);
        });
    }


    // ---------- вибрация ----------
    private void haptic() {
        if (!prefs.getBoolean("haptic", true)) return;
        try {
            Vibrator vb = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vb == null || !vb.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 29) vb.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
            else if (Build.VERSION.SDK_INT >= 26) vb.vibrate(VibrationEffect.createOneShot(20, 160));
            else vb.vibrate(20);
        } catch (Exception ignored) { }
    }

    // ---------- счётчик времени в игре ----------
    private String todayKey() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }

    private long todayMs() { return todayKey().equals(prefs.getString("pt_day", "")) ? prefs.getLong("pt_today", 0) : 0; }

    private void addPlaytime(long d) {
        String day = todayKey();
        long today = day.equals(prefs.getString("pt_day", "")) ? prefs.getLong("pt_today", 0) : 0;
        prefs.edit().putString("pt_day", day).putLong("pt_today", today + d)
                .putLong("pt_total", prefs.getLong("pt_total", 0) + d).apply();
    }

    private void startSession() {
        if (sessionStart > 0) return;
        sessionStart = SystemClock.elapsedRealtime();
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 30000);
    }

    private void commitSession() {
        if (sessionStart <= 0) return;
        long now = SystemClock.elapsedRealtime(), d = now - sessionStart;
        sessionStart = now;
        if (d > 0) addPlaytime(d);
    }

    private void stopSession() {
        commitSession();
        sessionStart = 0;
        ui.removeCallbacks(tick);
    }

    private String fmtTime(long ms) {
        long m = ms / 60000;
        if (m < 60) return m + " м";
        return (m / 60) + " ч " + (m % 60) + " м";
    }

    private void refreshStats() {
        String a = "Сегодня  ", b = fmtTime(todayMs()), c = "     •     Всего  ", d = fmtTime(prefs.getLong("pt_total", 0));
        SpannableStringBuilder sb = new SpannableStringBuilder(a + b + c + d);
        int[][] spans = {{a.length(), a.length() + b.length()}, {a.length() + b.length() + c.length(), sb.length()}};
        for (int[] r : spans) {
            sb.setSpan(new ForegroundColorSpan(cPrimary), r[0], r[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), r[0], r[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        statsView.setText(sb);
    }

    // ---------- Telegram ----------
    private void openTelegram() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TG_URL))); }
        catch (Exception e) { status.setText("Не удалось открыть Telegram"); }
    }

    // ---------- настройки ----------
    private void styleSwitch(Switch sw) {
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{cPrimary, 0xFFB8C2BA}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{alpha(cPrimary, 0x80), alpha(Color.WHITE, 0x40)}));
    }

    private LinearLayout settingRow(String title, String sub, Switch sw) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView l1 = text(title, 16, Color.WHITE, true);
        l1.setGravity(Gravity.START);
        TextView l2 = text(sub, 12, 0xFFB5BDB7, false);
        l2.setGravity(Gravity.START);
        labels.addView(l1);
        labels.addView(l2);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(sw);
        return row;
    }

    private LinearLayout.LayoutParams rowLp(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(topDp);
        return p;
    }

    private TextView segBtn(String t) {
        TextView v = text(t, 13, Color.WHITE, true);
        v.setClickable(true);
        return v;
    }

    private void styleSeg(TextView v, boolean selected) {
        if (selected) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{cPrimary, mix(cPrimary, cTertiary)});
            g.setCornerRadius(dp(20));
            v.setBackground(g);
            v.setTextColor(0xFF00390A);
        } else {
            v.setBackground(glass(dp(20), 0x30, 0x10, 0x66));
            v.setTextColor(Color.WHITE);
        }
    }

    private String autoTimeLabel() { return String.format(Locale.US, "%02d:%02d", prefs.getInt("auto_h", 3), prefs.getInt("auto_m", 0)); }

    private void refreshAutoUi() {
        autoOpts.setVisibility(prefs.getBoolean("auto_on", false) ? View.VISIBLE : View.GONE);
        boolean wifi = prefs.getBoolean("auto_wifi", true);
        styleSeg(netWifiBtn, wifi);
        styleSeg(netAnyBtn, !wifi);
        autoTimeBtn.setText(autoTimeLabel());
        styleSeg(autoTimeBtn, false);
        autoTimeBtn.setTextColor(cPrimary);
    }

    private void pickTime() {
        haptic();
        new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, (view, h, m) -> {
            prefs.edit().putInt("auto_h", h).putInt("auto_m", m).apply();
            refreshAutoUi();
            UpdateReceiver.schedule(this, false);
        }, prefs.getInt("auto_h", 3), prefs.getInt("auto_m", 0), true).show();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_NOTIF && res.length > 0 && res[0] != PackageManager.PERMISSION_GRANTED)
            Toast.makeText(this, "Без разрешения на уведомления сообщение о новой версии не придёт", Toast.LENGTH_LONG).show();
    }

    private void buildSettings(FrameLayout parent) {
        settingsOverlay = new FrameLayout(this);
        settingsOverlay.setBackgroundColor(alpha(cBg, 0xCC));
        settingsOverlay.setVisibility(View.GONE);
        settingsOverlay.setClickable(true);
        settingsOverlay.setOnClickListener(v -> closeSettings());

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(24), dp(22), dp(24), dp(22));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(0xF0182019);
        bgd.setCornerRadius(dp(28));
        bgd.setStroke(Math.max(1, dp(1)), alpha(Color.WHITE, 0x44));
        c.setBackground(bgd);
        c.setClickable(true);

        TextView t = text("Настройки", 20, Color.WHITE, true);
        t.setGravity(Gravity.START);
        c.addView(t);

        // вибрация
        Switch swH = new Switch(this);
        styleSwitch(swH);
        swH.setChecked(prefs.getBoolean("haptic", true));
        swH.setOnCheckedChangeListener((b, on) -> { prefs.edit().putBoolean("haptic", on).apply(); haptic(); });
        c.addView(settingRow("Вибрация", "Отклик при нажатии кнопок", swH), rowLp(18));

        View div = new View(this);
        div.setBackgroundColor(alpha(Color.WHITE, 0x22));
        LinearLayout.LayoutParams dvp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        dvp.topMargin = dp(16);
        c.addView(div, dvp);

        // автопроверка
        Switch swA = new Switch(this);
        styleSwitch(swA);
        swA.setChecked(prefs.getBoolean("auto_on", false));
        c.addView(settingRow("Автопроверка раз в сутки", "Пришлём уведомление о новой версии", swA), rowLp(16));

        autoOpts = new LinearLayout(this);
        autoOpts.setOrientation(LinearLayout.VERTICAL);
        TextView nl = text("Сеть для проверки", 13, 0xFFB5BDB7, false);
        nl.setGravity(Gravity.START);
        autoOpts.addView(nl, rowLp(14));
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        netWifiBtn = segBtn("Только Wi-Fi");
        netAnyBtn = segBtn("Любая сеть");
        netWifiBtn.setOnClickListener(v -> { haptic(); prefs.edit().putBoolean("auto_wifi", true).apply(); refreshAutoUi(); });
        netAnyBtn.setOnClickListener(v -> { haptic(); prefs.edit().putBoolean("auto_wifi", false).apply(); refreshAutoUi(); });
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        s1.rightMargin = dp(6);
        LinearLayout.LayoutParams s2 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        s2.leftMargin = dp(6);
        seg.addView(netWifiBtn, s1);
        seg.addView(netAnyBtn, s2);
        autoOpts.addView(seg, rowLp(6));

        LinearLayout tr = new LinearLayout(this);
        tr.setOrientation(LinearLayout.HORIZONTAL);
        tr.setGravity(Gravity.CENTER_VERTICAL);
        TextView tl = text("Время проверки", 14, Color.WHITE, false);
        tl.setGravity(Gravity.START);
        autoTimeBtn = (TextView) segBtn("");
        autoTimeBtn.setTextSize(15);
        autoTimeBtn.setOnClickListener(v -> pickTime());
        tr.addView(tl, new LinearLayout.LayoutParams(0, -2, 1f));
        tr.addView(autoTimeBtn, new LinearLayout.LayoutParams(dp(96), dp(40)));
        autoOpts.addView(tr, rowLp(14));
        c.addView(autoOpts, new LinearLayout.LayoutParams(-1, -2));
        refreshAutoUi();

        swA.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean("auto_on", on).apply();
            haptic();
            refreshAutoUi();
            if (on && Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            UpdateReceiver.schedule(this, false);
        });

        Button done = pill("Готово", true);
        done.setOnClickListener(v -> closeSettings());
        LinearLayout.LayoutParams doneLp = new LinearLayout.LayoutParams(-1, dp(48));
        doneLp.topMargin = dp(20);
        c.addView(done, doneLp);

        sv.addView(c);
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(380), -2, Gravity.CENTER);
        fp.topMargin = dp(12); fp.bottomMargin = dp(12);
        settingsOverlay.addView(sv, fp);
        parent.addView(settingsOverlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void openSettings() {
        settingsOverlay.setAlpha(0f);
        settingsOverlay.setVisibility(View.VISIBLE);
        settingsOverlay.animate().alpha(1f).setDuration(160).start();
    }

    private void closeSettings() {
        settingsOverlay.animate().alpha(0f).setDuration(140).withEndAction(() -> settingsOverlay.setVisibility(View.GONE)).start();
    }

    /** круглая стеклянная иконка-кнопка: 0 = Telegram, 1 = настройки */
    private class IconBtn extends View {
        private final int kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        IconBtn(Context ctx, int kind) {
            super(ctx);
            this.kind = kind;
            int base = kind == 0 ? cTertiary : Color.WHITE;
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{alpha(base, kind == 0 ? 0x66 : 0x3A), alpha(base, kind == 0 ? 0x26 : 0x14)});
            g.setShape(GradientDrawable.OVAL);
            g.setStroke(Math.max(1, dp(1)), alpha(base, 0x99));
            setBackground(g);
            setClickable(true);
            setOnTouchListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { haptic(); v.animate().scaleX(.9f).scaleY(.9f).setDuration(90).start(); }
                else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                return false;
            });
        }
        @Override protected void onDraw(Canvas cv) {
            float k = Math.min(getWidth(), getHeight()) / 24f * 0.58f;
            cv.save();
            cv.translate(getWidth() / 2f - 12 * k, getHeight() / 2f - 12 * k);
            cv.scale(k, k);
            if (kind == 0) {
                path.reset();
                path.moveTo(3.2f, 11.4f); path.lineTo(20.6f, 4.6f); path.lineTo(17.6f, 19.4f);
                path.lineTo(12.8f, 15.5f); path.lineTo(9.9f, 18.4f); path.lineTo(9.7f, 13.6f); path.close();
                p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE);
                p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeWidth(0.8f);
                cv.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(1.0f);
                p.setColor(alpha(mix(cTertiary, cBg), 0xFF));
                cv.drawLine(9.7f, 13.6f, 17.4f, 7.7f, p);
            } else {
                float[] ys = {7f, 12f, 17f}, xs = {9f, 15f, 11f};
                p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(1.8f);
                p.setColor(alpha(Color.WHITE, 0xAA));
                for (float y : ys) cv.drawLine(3.5f, y, 20.5f, y, p);
                p.setStyle(Paint.Style.FILL); p.setColor(cPrimary);
                for (int i = 0; i < 3; i++) cv.drawCircle(xs[i], ys[i], 2.5f, p);
            }
            cv.restore();
        }
    }

    // ---------- дизайн: Material You + liquid glass ----------
    private void initColors() {
        // зелёная палитра в стиле Material 3 (тёмная тема)
        cPrimary = 0xFF78DC77; cTertiary = 0xFFA1CED5; cBg = 0xFF0F1511;
    }
    private int mix(int a, int b) {
        return Color.rgb((Color.red(a) + Color.red(b)) / 2, (Color.green(a) + Color.green(b)) / 2, (Color.blue(a) + Color.blue(b)) / 2);
    }
    private int alpha(int c, int a) { return (c & 0x00FFFFFF) | (a << 24); }

    /** стекло: полупрозрачный градиент (светлее сверху) + светлая рамка-блик */
    private GradientDrawable glass(int radius, int aTop, int aBottom, int aStroke) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{alpha(Color.WHITE, aTop), alpha(Color.WHITE, aBottom)});
        g.setCornerRadius(radius);
        g.setStroke(Math.max(1, dp(1)), alpha(Color.WHITE, aStroke));
        return g;
    }

    private View orb(int color, int sizeDp, int gravity, int mx, int my, long dur, float dx, float dy) {
        View v = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(dp(sizeDp) / 2f);
        g.setColors(new int[]{alpha(color, 0x60), alpha(color, 0x00)});
        v.setBackground(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp), gravity);
        lp.leftMargin = dp(mx); lp.topMargin = dp(my);
        v.setLayoutParams(lp);
        ObjectAnimator ax = ObjectAnimator.ofFloat(v, "translationX", 0, dp((int) dx));
        ObjectAnimator ay = ObjectAnimator.ofFloat(v, "translationY", 0, dp((int) dy));
        for (ObjectAnimator o : new ObjectAnimator[]{ax, ay}) { o.setDuration(dur); o.setRepeatMode(ValueAnimator.REVERSE); o.setRepeatCount(ValueAnimator.INFINITE); }
        AnimatorSet set = new AnimatorSet(); set.playTogether(ax, ay); set.start();
        return v;
    }

    private Button pill(String t, boolean filled) {
        Button b = new Button(this);
        b.setText(t); b.setAllCaps(false); b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null);
        b.setPadding(dp(12), 0, dp(12), 0);
        if (filled) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{cPrimary, mix(cPrimary, cTertiary)});
            g.setCornerRadius(dp(27));
            b.setBackground(g);
            b.setTextColor(0xFF00390A);
        } else {
            b.setBackground(glass(dp(27), 0x38, 0x14, 0x77));
            b.setTextColor(Color.WHITE);
        }
        b.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { if (v.isEnabled()) haptic(); v.animate().scaleX(.95f).scaleY(.95f).setDuration(90).start(); }
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            return false;
        });
        return b;
    }

    /** тонкий стеклянный прогресс-бар (определённый и «бегущий» режим) */
    private class GlassProgress extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private int progress = 0; private boolean indet = true; private float phase = 0f;
        GlassProgress(android.content.Context c) {
            super(c);
            track.setColor(alpha(Color.WHITE, 0x2A));
            fill.setColor(cPrimary);
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(1300); a.setRepeatCount(ValueAnimator.INFINITE); a.setInterpolator(new LinearInterpolator());
            a.addUpdateListener(x -> { phase = (float) x.getAnimatedValue(); if (indet) invalidate(); });
            a.start();
        }
        void setProgress(int p) { progress = p; invalidate(); }
        void setIndeterminate(boolean i) { indet = i; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), rad = h / 2f;
            r.set(0, 0, w, h); c.drawRoundRect(r, rad, rad, track);
            if (indet) {
                float len = w * 0.35f, x = -len + (w + len) * phase;
                r.set(Math.max(0, x), 0, Math.min(w, x + len), h);
            } else r.set(0, 0, w * progress / 100f, h);
            if (r.width() > 0) c.drawRoundRect(r, rad, rad, fill);
        }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private TextView text(String t, int sp, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(color); v.setGravity(Gravity.CENTER);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD); return v;
    }
    private LinearLayout.LayoutParams lp(int l, int topDp) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.topMargin = dp(topDp); return p; }
    private LinearLayout.LayoutParams lp2(int w, int h, int topDp) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(w), dp(h)); p.topMargin = dp(topDp); return p; }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) immersive(); }
    @Override protected void onPause() {
        super.onPause(); paused = true; stopSession(); exportSave();
        ui.postDelayed(() -> { if (paused) web.onPause(); }, 900);
    }
    @Override protected void onResume() { super.onResume(); paused = false; if (inGame) { web.onResume(); startSession(); } immersive(); }
    @Override protected void onDestroy() { stopSession(); web.destroy(); super.onDestroy(); }
    @Override public void onBackPressed() {
        if (settingsOverlay != null && settingsOverlay.getVisibility() == View.VISIBLE) closeSettings();
        else if (inGame) showLauncher(); else super.onBackPressed();
    }
}
