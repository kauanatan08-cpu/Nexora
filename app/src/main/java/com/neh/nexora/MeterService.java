package com.neh.nexora;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contador de FPS e temperatura por cima do jogo. Arraste para mover; segure para fechar.
 * O FPS vem do SurfaceFlinger (via Shizuku). Se o aparelho não entregar, mostra "--".
 */
public class MeterService extends Service {
    private static final String STOP = "stop";
    private static final float HOT = 42f;

    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private WindowManager windows;
    private TextView view;
    private WindowManager.LayoutParams params;
    private volatile boolean alive;
    private boolean timestats;

    private double sum;
    private int samples;
    private int lowest = Integer.MAX_VALUE;
    private float hottest;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("meter", "Medidor de FPS",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, MeterService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "meter")
                .setSmallIcon(R.mipmap.logo)
                .setContentTitle("Nexora")
                .setContentText("Medidor ligado. Toque para fechar.")
                .setContentIntent(stop)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        if (!alive) start();
        return START_NOT_STICKY;
    }

    private void start() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        alive = true;
        windows = getSystemService(WindowManager.class);
        view = Ui.text(this, "-- FPS", 12, Ui.TEXT, 700, 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB0090512);
        bg.setCornerRadius(Ui.dp(this, 12));
        view.setBackground(bg);
        view.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        params = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = Ui.dp(this, 60);
        params.y = Ui.dp(this, 8);
        drag();
        windows.addView(view, params);

        thread = new HandlerThread("meter");
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::measure);
    }

    private void drag() {
        float[] from = new float[4];
        Runnable close = this::stopSelf;
        view.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                from[0] = e.getRawX();
                from[1] = e.getRawY();
                from[2] = params.x;
                from[3] = params.y;
                main.postDelayed(close, 900);
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - from[0], dy = e.getRawY() - from[1];
                if (Math.abs(dx) + Math.abs(dy) > Ui.dp(this, 10)) {
                    main.removeCallbacks(close);
                    params.x = (int) (from[2] + dx);
                    params.y = (int) (from[3] + dy);
                    windows.updateViewLayout(view, params);
                }
            } else {
                main.removeCallbacks(close);
            }
            return true;
        });
    }

    private void measure() {
        if (!alive) return;
        double fps = latencyFps();
        if (fps <= 0) fps = timestatsFps();
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        float temp = battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        if (fps > 0) record(fps, temp);
        String text = (fps > 0 ? String.valueOf(Math.round(fps)) : "--") + " FPS  "
                + String.format(Locale.US, "%.0f°", temp) + (temp >= HOT ? "  QUENTE" : "");
        main.post(() -> {
            if (!alive) return;
            view.setText(text);
            view.setTextColor(temp >= HOT ? 0xFFFF6B6B : Ui.TEXT);
        });
        if (alive) worker.postDelayed(this::measure, 1500);
    }

    private void record(double fps, float temp) {
        sum += fps;
        samples++;
        lowest = Math.min(lowest, (int) Math.round(fps));
        hottest = Math.max(hottest, temp);
        SharedPreferences p = getSharedPreferences("nexora", MODE_PRIVATE);
        p.edit().putString("session", String.format(Locale.US,
                "Última partida: média %d FPS · mínima %d · máx. %.0f°",
                Math.round(sum / samples), lowest, hottest)).apply();
    }

    /** Lê os horários dos últimos quadros da camada do jogo. */
    private double latencyFps() {
        Shell.Result list = Shell.run("dumpsys SurfaceFlinger --list | grep " + Tweaks.FORTNITE);
        if (!list.ok()) return 0;
        List<String> layers = new ArrayList<>();
        for (String line : list.out.split("\n")) {
            String name = line.trim().replaceFirst("^RequestedLayerState\\{", "")
                    .replaceFirst(" parentId=.*$", "");
            if (name.isEmpty() || name.contains("'")) continue;
            if (name.contains("SurfaceView")) layers.add(0, name);
            else layers.add(name);
        }
        double best = 0;
        for (int i = 0; i < Math.min(4, layers.size()); i++) {
            Shell.Result r = Shell.run("dumpsys SurfaceFlinger --latency '" + layers.get(i) + "'");
            if (r.ok()) best = Math.max(best, parseLatency(r.out));
        }
        return best;
    }

    private static double parseLatency(String out) {
        List<Long> times = new ArrayList<>();
        for (String line : out.split("\n")) {
            String[] p = line.trim().split("\\s+");
            if (p.length != 3) continue;
            try {
                long shown = Long.parseLong(p[1]);
                if (shown > 0 && shown < Long.MAX_VALUE) times.add(shown);
            } catch (NumberFormatException ignored) {
            }
        }
        if (times.size() < 2) return 0;
        long last = times.get(times.size() - 1);
        // Quadros velhos significam que o jogo não está na tela.
        if (System.nanoTime() - last > 2_000_000_000L) return 0;
        int first = times.size() - 1;
        while (first > 0 && last - times.get(first - 1) <= 1_000_000_000L) first--;
        long span = last - times.get(first);
        return span <= 0 ? 0 : (times.size() - 1 - first) * 1e9 / span;
    }

    /** Segunda forma de medir, para aparelhos em que a primeira não funciona. */
    private double timestatsFps() {
        if (!timestats) {
            timestats = Shell.run("dumpsys SurfaceFlinger --timestats -enable -clear").ok();
            return 0;
        }
        Shell.Result r = Shell.run("dumpsys SurfaceFlinger --timestats -dump");
        Shell.run("dumpsys SurfaceFlinger --timestats -clear");
        if (!r.ok()) return 0;
        double best = 0;
        for (String block : r.out.split("layerName = ")) {
            if (!block.split("\n", 2)[0].contains(Tweaks.FORTNITE)) continue;
            Matcher m = Pattern.compile("averageFPS = ([0-9.]+)").matcher(block);
            if (m.find()) best = Math.max(best, Double.parseDouble(m.group(1)));
        }
        return best;
    }

    @Override
    public void onDestroy() {
        alive = false;
        main.removeCallbacksAndMessages(null);
        if (view != null) windows.removeView(view);
        view = null;
        if (worker != null) {
            worker.removeCallbacksAndMessages(null);
            if (timestats) worker.post(() -> Shell.run("dumpsys SurfaceFlinger --timestats -disable"));
            thread.quitSafely();
        }
        super.onDestroy();
    }
}
