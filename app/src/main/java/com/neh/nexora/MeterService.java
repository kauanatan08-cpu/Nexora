package com.neh.nexora;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sessão de jogo: grava os números da partida e, se ligado, mostra o monitor por cima do jogo.
 * Toque no monitor para abrir o menu; arraste para mover; segure para encerrar.
 */
public class MeterService extends Service {
    static final String PACKAGE = "pkg", PROFILE = "profile", LIMIT = "limit", DND = "dnd", HUD = "hud", RECORD = "record";
    private static final String STOP = "stop";
    private static final float HOT = 42f;

    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private WindowManager windows;
    private View view;
    private TextView counter;
    private MascotView mascot;
    private WindowManager.LayoutParams params;
    private volatile boolean alive;

    private HudMenu menu;
    private FpsEngine engine;
    private Monitor monitor;
    private Session session;
    private boolean record;
    private int previousFilter = -1;
    private long lastSample, started;
    private Ping ping;
    private int alerted;
    private View bubble;
    private final List<Integer> recent = new ArrayList<>();

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("meter", "Sessão de jogo",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, MeterService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "meter")
                .setSmallIcon(R.mipmap.logo)
                .setContentTitle("Nexora")
                .setContentText("Sessão em andamento. Toque para encerrar.")
                .setContentIntent(stop)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        if (!alive) start(intent);
        return START_NOT_STICKY;
    }

    private void start(Intent intent) {
        alive = true;
        String pkg = intent.getStringExtra(PACKAGE);
        if (pkg == null) pkg = Tweaks.FORTNITE;
        session = new Session();
        session.pkg = pkg;
        session.profile = intent.getStringExtra(PROFILE) == null ? "" : intent.getStringExtra(PROFILE);
        session.limit = intent.getIntExtra(LIMIT, 0);
        session.start = System.currentTimeMillis();
        started = SystemClock.elapsedRealtime();
        record = intent.getBooleanExtra(RECORD, true);
        engine = new FpsEngine(pkg);
        monitor = new Monitor(this);
        session.batteryStart = batteryPercent();
        if (intent.getBooleanExtra(DND, false)) silence();
        if (intent.getBooleanExtra(HUD, false) && Settings.canDrawOverlays(this)) showHud();
        if (view != null && getSharedPreferences("nexora", MODE_PRIVATE).getBoolean("hud_ping", true)) {
            ping = new Ping();
        }

        thread = new HandlerThread("session");
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::tick);
    }

    boolean hasMascot() {
        return mascot != null;
    }

    /** O mascote some enquanto está "transformado" no menu. */
    void hideHud(boolean hide) {
        if (view != null && mascot != null) view.setVisibility(hide ? View.INVISIBLE : View.VISIBLE);
    }

    String gamePackage() {
        return session.pkg;
    }

    /** Liga ou desliga pelo menu; o estado de antes volta no fim da sessão. */
    void toggleDnd() {
        NotificationManager n = getSystemService(NotificationManager.class);
        if (!n.isNotificationPolicyAccessGranted()) return;
        int current = n.getCurrentInterruptionFilter();
        if (previousFilter < 0) previousFilter = current;
        n.setInterruptionFilter(current == NotificationManager.INTERRUPTION_FILTER_ALL
                ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
    }

    /** Não perturbe só durante a sessão. */
    private void silence() {
        NotificationManager n = getSystemService(NotificationManager.class);
        if (!n.isNotificationPolicyAccessGranted()) return;
        previousFilter = n.getCurrentInterruptionFilter();
        n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
    }

    private void tick() {
        if (!alive) return;
        engine.poll();
        long now = SystemClock.elapsedRealtime();
        if (now - lastSample >= 1000) {
            lastSample = now;
            sample();
        }
        // Os dados de quadros ficam poucos segundos no sistema, por isso a leitura frequente.
        if (alive) worker.postDelayed(this::tick, Shell.allowed() ? 700 : 1000);
    }

    private void sample() {
        int fps = (int) Math.round(engine.take());
        float temp = monitor.batteryTemp();
        int thermal = monitor.thermalStatus();
        ActivityManager.MemoryInfo m = monitor.memory();
        int ramMb = (int) (m.availMem / 1_000_000);
        session.maxTemp = Math.max(session.maxTemp, temp);
        session.charged |= getSystemService(android.os.BatteryManager.class).isCharging();
        heatAlert(temp);
        session.maxThermal = Math.max(session.maxThermal, thermal);
        session.minRamMb = session.minRamMb < 0 ? ramMb : Math.min(session.minRamMb, ramMb);
        if (fps > 0) {
            if (session.series.size() < 7200) session.series.add(fps);
            // Queda: bem abaixo da média dos últimos 30 s. Anota o que aconteceu junto.
            if (recent.size() >= 10) {
                double mean = 0;
                for (int v : recent) mean += v;
                mean /= recent.size();
                if (fps < mean * 0.75) {
                    if (thermal >= 2 || temp >= HOT) session.dropsHeat++;
                    else if (m.lowMemory || m.availMem < m.totalMem / 10) session.dropsRam++;
                    else session.dropsOther++;
                }
            }
            recent.add(fps);
            if (recent.size() > 30) recent.remove(0);
        }
        updateHud(fps, temp, ramMb);
        updateMenu(fps, temp, thermal, ramMb);
    }

    /** Avisa uma vez em cada degrau; só avisa de novo depois de esfriar abaixo de 39°. */
    private void heatAlert(float temp) {
        int level = temp >= HOT ? 2 : temp >= 40 ? 1 : 0;
        if (temp < 39) alerted = 0;
        if (level <= alerted) return;
        alerted = level;
        if (!getSharedPreferences("nexora", MODE_PRIVATE).getBoolean("heat_alert", true)) return;
        String text = level == 2 ? "Luli: tá MUITO quente (" + Math.round(temp) + "°). Pare um pouco!"
                : "Luli: esquentando (" + Math.round(temp) + "°). O FPS pode cair.";
        main.post(() -> warn(text, level + 1));
    }

    /**
     * Balão por cima do jogo. Um aviso comum do Android some se as notificações do app estiverem
     * bloqueadas, por isso usa a mesma permissão do monitor; sem ela, tenta o aviso comum.
     */
    private void warn(String text, int mood) {
        if (!alive) return;
        if (!Settings.canDrawOverlays(this)) {
            android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        removeBubble();
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2160826);
        bg.setCornerRadius(Ui.dp(this, 30));
        bg.setStroke(Ui.dp(this, 2), 0xFFFF6B6B);
        box.setBackground(bg);
        box.addView(MascotView.still(this, Ui.dp(this, 46), mood));
        TextView message = Ui.text(this, text, 13, Ui.TEXT, 700, 0);
        message.setPadding(Ui.dp(this, 10), 0, 0, 0);
        message.setMaxWidth(Ui.dp(this, 230));
        box.addView(message);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = Ui.dp(this, 48);
        // Sem isto o Android 12+ bloquearia toques no jogo por baixo do balão.
        p.alpha = .8f;
        getSystemService(WindowManager.class).addView(box, p);
        bubble = box;
        main.postDelayed(this::removeBubble, 6000);
    }

    private void removeBubble() {
        if (bubble == null) return;
        getSystemService(WindowManager.class).removeView(bubble);
        bubble = null;
    }

    private int batteryPercent() {
        return getSystemService(android.os.BatteryManager.class)
                .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private void updateMenu(int fps, float temp, int thermal, int ramMb) {
        HudMenu open = menu;
        if (open == null || !open.open()) return;
        Session live = new Session();
        live.seconds = (SystemClock.elapsedRealtime() - started) / 1000;
        live.limit = session.limit;
        live.maxTemp = session.maxTemp;
        live.maxThermal = session.maxThermal;
        live.minRamMb = session.minRamMb;
        fill(live);
        boolean estimated = FpsEngine.ESTIMATED.equals(engine.method());
        Locale br = new Locale("pt", "BR");
        StringBuilder out = new StringBuilder();
        if (!Shell.allowed()) {
            out.append("FPS: precisa do Shizuku\n");
        } else {
            out.append("FPS: ").append(fps > 0 ? (estimated ? "~" : "") + fps : "--");
            if (live.fps > 0) out.append(" · média ").append(Math.round(live.fps));
            out.append('\n');
            if (live.frames > 0) {
                out.append(String.format(br, "P99 %.1f ms · engasgos %d · estabilidade %.0f%%\n",
                        live.p99, live.stutters, live.stability));
            }
        }
        out.append(String.format(br, "Bateria %.1f °C · térmico %s\n", temp, Monitor.thermalName(thermal)));
        out.append(String.format(br, "RAM livre %.1f GB", ramMb / 1000f));
        int cpu = monitor.cpuUsage();
        if (cpu >= 0) out.append(" · CPU ").append(cpu).append('%');
        if (ping != null) {
            out.append("\nPing (internet): ").append(ping.last() > 0 ? ping.last() + " ms" : "sem resposta");
        }
        out.append("\nSessão: ").append(live.duration());
        if (!session.profile.isEmpty()) out.append("\nPerfil: ").append(session.profile);
        List<Integer> minute = new ArrayList<>(session.series.subList(Math.max(0, session.series.size() - 60),
                session.series.size()));
        open.update(out.toString(), Advisor.live(live, Shell.allowed()), minute);
    }

    /** Números dos quadros medidos até agora. */
    private void fill(Session s) {
        FrameStats f = engine.stats;
        s.method = engine.method() == null ? "" : engine.method();
        s.frames = f.count();
        if (f.count() > 0) {
            s.fps = f.averageFps();
            s.p50 = f.percentile(50);
            s.p90 = f.percentile(90);
            s.p99 = f.percentile(99);
            s.stability = f.stability();
            s.stutters = f.stutters();
        } else if (!session.series.isEmpty()) {
            double sum = 0;
            for (int v : session.series) sum += v;
            s.fps = sum / session.series.size();
        }
    }

    private void updateHud(int fps, float temp, int ramMb) {
        SharedPreferences p = getSharedPreferences("nexora", MODE_PRIVATE);
        boolean estimated = FpsEngine.ESTIMATED.equals(engine.method());
        String number = (fps > 0 ? (estimated ? "~" : "") + fps : "--");
        boolean showFps = p.getBoolean("hud_fps", true) && Shell.allowed();
        String degrees = String.format(Locale.US, "%.0f°", temp);
        int lag = ping == null ? -1 : ping.last();
        String net = ping == null || !p.getBoolean("hud_ping", true) ? null : (lag > 0 ? lag + "ms" : "--ms");
        if (mascot != null) {
            double mean = 0;
            for (int v : recent) mean += v;
            boolean tired = fps > 0 && recent.size() >= 10 && fps < mean / recent.size() * 0.75;
            main.post(() -> {
                if (!alive || mascot == null) return;
                mascot.set(showFps ? number : null, p.getBoolean("hud_temp", true) ? degrees : null,
                        temp, tired);
                mascot.ping(net);
            });
            return;
        }
        List<String> parts = new ArrayList<>();
        if (showFps) parts.add(number + " FPS");
        if (p.getBoolean("hud_ft", false) && Shell.allowed()) {
            parts.add(fps > 0 && !estimated ? String.format(Locale.US, "%.1f ms", 1000.0 / fps) : "-- ms");
        }
        if (p.getBoolean("hud_temp", true)) parts.add(degrees);
        if (net != null) parts.add("ping " + net);
        if (p.getBoolean("hud_ram", false)) parts.add(String.format(Locale.US, "%.1f GB", ramMb / 1000f));
        String text = String.join("  ", parts);
        main.post(() -> {
            if (!alive || counter == null) return;
            counter.setText(text.isEmpty() ? "Nexora" : text);
            counter.setTextColor(temp >= HOT ? 0xFFFF6B6B : Ui.TEXT);
        });
    }

    private void showHud() {
        SharedPreferences p = getSharedPreferences("nexora", MODE_PRIVATE);
        windows = getSystemService(WindowManager.class);
        int chosen = Math.max(0, Math.min(2, p.getInt("hud_size", 1)));
        int alpha = Math.max(0, Math.min(2, p.getInt("hud_alpha", 1)));
        if (p.getBoolean("mascot", true)) {
            mascot = new MascotView(this, Ui.dp(this, p.getInt("mascot_dp", 64)));
            mascot.setAlpha(new float[]{.65f, .9f, 1f}[alpha]);
            mascot.animated = p.getBoolean("mascot_anim", false);
            view = mascot;
        } else {
            counter = Ui.text(this, "Nexora", new float[]{10, 12, 15}[chosen], Ui.TEXT, 700, 0);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(new int[]{0x55, 0xB0, 0xF0}[alpha] << 24 | 0x090512);
            bg.setCornerRadius(Ui.dp(this, 12));
            counter.setBackground(bg);
            counter.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
            view = counter;
        }
        params = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = p.getInt("hud_x", Ui.dp(this, 60));
        params.y = p.getInt("hud_y", Ui.dp(this, 8));
        if (p.getBoolean("hud_menu", true)) menu = new HudMenu(this);
        drag();
        windows.addView(view, params);
    }

    private void drag() {
        float[] from = new float[4];
        boolean[] tap = {false};
        Runnable close = () -> {
            tap[0] = false;
            stopSelf();
        };
        view.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                from[0] = e.getRawX();
                from[1] = e.getRawY();
                from[2] = params.x;
                from[3] = params.y;
                tap[0] = true;
                main.postDelayed(close, 900);
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - from[0], dy = e.getRawY() - from[1];
                if (Math.abs(dx) + Math.abs(dy) > Ui.dp(this, 10)) {
                    main.removeCallbacks(close);
                    tap[0] = false;
                    params.x = (int) (from[2] + dx);
                    params.y = (int) (from[3] + dy);
                    windows.updateViewLayout(view, params);
                }
            } else {
                main.removeCallbacks(close);
                getSharedPreferences("nexora", MODE_PRIVATE).edit()
                        .putInt("hud_x", params.x).putInt("hud_y", params.y).apply();
                if (e.getAction() == MotionEvent.ACTION_UP && tap[0] && menu != null) menu.toggle();
            }
            return true;
        });
    }

    /** Fecha as contas e salva. Roda na mesma thread das leituras. */
    private void finish(long seconds) {
        engine.close();
        session.seconds = seconds;
        session.batteryEnd = batteryPercent();
        fill(session);
        if (record && seconds >= 20) session.save(this);
    }

    @Override
    public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (previousFilter > 0) {
            NotificationManager n = getSystemService(NotificationManager.class);
            if (n.isNotificationPolicyAccessGranted()) n.setInterruptionFilter(previousFilter);
        }
        removeBubble();
        if (menu != null) menu.close();
        if (ping != null) {
            session.ping = ping.average();
            ping.stop();
            ping = null;
        }
        if (view != null) windows.removeView(view);
        view = null;
        if (alive) {
            alive = false;
            long seconds = (SystemClock.elapsedRealtime() - started) / 1000;
            worker.removeCallbacksAndMessages(null);
            worker.post(() -> finish(seconds));
            thread.quitSafely();
        }
        super.onDestroy();
    }
}
