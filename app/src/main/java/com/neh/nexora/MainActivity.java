package com.neh.nexora;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final String[] TABS = {"Início", "Jogo", "Celular", "Ajustes"};
    private static final int[] SCALES = {30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 100};
    private static final int[] FPS = {0, 30, 40, 45, 60, 90, 120};
    private static final int[] WIDTHS = {540, 720, 900, 0};
    private static final int[] DPIS = {0, 240, 280, 320, 360, 400, 440, 480};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Tweaks tweaks;
    private int tab;
    private boolean busy;
    private Runnable refresh = () -> {};
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh.run();
            main.postDelayed(this, 2000);
        }
    };

    private final Shizuku.OnBinderReceivedListener binder = this::shizukuChanged;
    private final Shizuku.OnBinderDeadListener dead = this::shizukuChanged;
    private final Shizuku.OnRequestPermissionResultListener permission = (code, result) -> shizukuChanged();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tweaks = new Tweaks(this);
        if (state != null) tab = state.getInt("tab");
        Shell.onChange = () -> main.post(() -> refresh.run());
        Shizuku.addBinderReceivedListenerSticky(binder);
        Shizuku.addBinderDeadListener(dead);
        Shizuku.addRequestPermissionResultListener(permission);
        build();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Shell.connect();
        main.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(tick);
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(binder);
        Shizuku.removeBinderDeadListener(dead);
        Shizuku.removeRequestPermissionResultListener(permission);
        worker.shutdown();
        super.onDestroy();
    }

    /** Mudar a resolução ou o DPI redesenha a tela sem reiniciar o app. */
    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        build();
    }

    private void shizukuChanged() {
        main.post(() -> {
            Shell.connect();
            refresh.run();
        });
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private static LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = top;
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bg.setColors(new int[]{0xFF2A0F57, 0xFF0B0516, 0xFF05030A});
        bg.setGradientCenter(.5f, .22f);
        bg.setGradientRadius(getResources().getDisplayMetrics().heightPixels * .55f);
        root.setBackground(bg);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(26) + i.left, dp(14) + i.top, dp(26) + i.right, dp(12) + i.bottom);
            return WindowInsets.CONSUMED;
        });

        // Topo
        FrameLayout top = new FrameLayout(this);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.logo);
        top.addView(logo, new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER_VERTICAL));
        top.addView(Ui.text(this, "NEXORA", 14, Ui.TEXT, 500, .65f),
                new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        top.addView(Ui.label(this, BuildConfig.VERSION_NAME.replace("-beta", "")),
                new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        root.addView(top, lp(-1, dp(46), 0));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 0, 0, dp(20));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // Menu de baixo
        LinearLayout nav = new LinearLayout(this);
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            View mark = new View(this);
            mark.setBackgroundColor(i == tab ? Ui.MAIN : 0);
            item.addView(mark, lp(dp(30), dp(2), 0));
            item.addView(Ui.text(this, TABS[i], 12, i == tab ? Ui.TEXT : 0xFF6F657F, 600, 0), lp(-2, -2, dp(9)));
            item.setOnClickListener(v -> {
                if (tab != index) {
                    tab = index;
                    build();
                }
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        root.addView(nav);

        refresh = () -> {};
        if (tab == 0) home(page);
        else if (tab == 1) game(page);
        else if (tab == 2) device(page);
        else settings(page);

        setContentView(root);
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) {
            bars.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        }
        page.setAlpha(0);
        page.animate().alpha(1).setDuration(220).start();
        refresh.run();
    }

    private void title(LinearLayout page, String name, String sub) {
        page.addView(Ui.text(this, name, 40, Ui.TEXT, 200, 0), lp(-1, -2, dp(22)));
        page.addView(Ui.text(this, sub, 11, Ui.MUTED, 600, .14f), lp(-1, -2, 0));
    }

    private TextView shizukuLine() {
        TextView t = Ui.label(this, Shell.status());
        t.setPadding(0, dp(16), 0, dp(8));
        t.setOnClickListener(v -> askShizuku());
        return t;
    }

    private void askShizuku() {
        if (!Shell.running()) {
            alert("Ligar o Shizuku",
                    "1. Instale e abra o app Shizuku.\n2. Siga o passo a passo dele para iniciar pela depuração sem fio.\n3. Volte aqui e toque de novo.");
        } else if (!Shell.allowed()) {
            Shizuku.requestPermission(1);
        } else {
            toast("Shizuku já está conectado.");
        }
    }

    // ---------------------------------------------------------------- Início

    private void home(LinearLayout page) {
        FrameLayout center = new FrameLayout(this);
        Ui.Ring ring = new Ui.Ring(this);
        center.addView(ring, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout inside = new LinearLayout(this);
        inside.setOrientation(LinearLayout.VERTICAL);
        inside.setGravity(Gravity.CENTER);
        TextView free = Ui.text(this, "–", 70, Ui.TEXT, 200, 0);
        TextView total = Ui.label(this, "");
        inside.addView(Ui.label(this, "RAM LIVRE"), lp(-2, -2, 0));
        inside.addView(free, lp(-2, -2, 0));
        inside.addView(total, lp(-2, -2, 0));
        center.addView(inside, new FrameLayout.LayoutParams(-1, -1));
        page.addView(center, lp(dp(250), dp(250), dp(26)));

        page.addView(Ui.line(this));
        ((LinearLayout.LayoutParams) page.getChildAt(page.getChildCount() - 1).getLayoutParams()).topMargin = dp(28);
        LinearLayout row = new LinearLayout(this);
        TextView temp = stat(row, "TEMP.");
        TextView battery = stat(row, "BATERIA");
        TextView hz = stat(row, "HZ");
        page.addView(row);
        page.addView(Ui.line(this));

        page.addView(Ui.button(this, "OTIMIZAR", v -> {
            float before = memory().availMem / 1e9f;
            job(() -> {
                tweaks.cleanRam();
                SystemClock.sleep(1500);
                return true;
            }, ok -> {
                refresh.run();
                toast(String.format(new Locale("pt", "BR"), "RAM livre: %.1f GB antes, %.1f GB agora.",
                        before, memory().availMem / 1e9f));
            });
        }));
        TextView status = shizukuLine();
        page.addView(status);

        float[] last = {-1};
        refresh = () -> {
            ActivityManager.MemoryInfo m = memory();
            free.setText(String.format(new Locale("pt", "BR"), "%.1f", m.availMem / 1e9f));
            total.setText(String.format(Locale.US, "GB DE %d", Math.round(m.totalMem / 1e9f)));
            float part = m.availMem / (float) m.totalMem;
            if (Math.abs(part - last[0]) > .005f) ring.set(last[0] = part);
            temp.setText(Math.round(battery(BatteryManager.EXTRA_TEMPERATURE) / 10f) + "°");
            battery.setText(batteryPercent() + "%");
            hz.setText(String.valueOf(Math.round(display().getRefreshRate())));
            status.setText(Shell.status());
        };
    }

    private TextView stat(LinearLayout row, String name) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(16), 0, dp(16));
        TextView value = Ui.text(this, "–", 22, Ui.TEXT, 300, 0);
        value.setGravity(Gravity.CENTER);
        box.addView(value);
        box.addView(Ui.label(this, name));
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
        return value;
    }

    // ---------------------------------------------------------------- Jogo

    private void game(LinearLayout page) {
        title(page, "Jogo", "FORTNITE");
        option(page, "Resolução interna", "scale", SCALES, 100, v -> v >= 100 ? "100%" : v + "%");
        option(page, "Limite de FPS", "fps", FPS, 0, v -> v == 0 ? "Livre" : String.valueOf(v));
        option(page, "Resolução da tela", "width", WIDTHS, 0, v -> v == 0 ? "Nativa" : v + "p");
        option(page, "DPI", "dpi", DPIS, 0, v -> v == 0 ? "Auto" : String.valueOf(v));
        toggle(page, "Limpar RAM antes de abrir", null, "clean", on -> {});

        page.addView(Ui.button(this, "APLICAR E JOGAR", v -> {
            if (!ready()) return;
            int scale = tweaks.prefs.getInt("scale", 100), fps = tweaks.prefs.getInt("fps", 0);
            int width = tweaks.prefs.getInt("width", 0), dpi = tweaks.prefs.getInt("dpi", 0);
            boolean clean = tweaks.prefs.getBoolean("clean", false);
            job(() -> {
                boolean screen = tweaks.applyScreen(width, dpi);
                boolean game = tweaks.applyGame(scale, fps);
                if (clean) tweaks.cleanRam();
                return screen && game;
            }, ok -> {
                if (ok) launchGame();
                else alert("O celular recusou um comando", tweaks.report());
            });
        }));
        TextView restore = Ui.label(this, "RESTAURAR PADRÃO");
        restore.setPadding(0, dp(18), 0, dp(6));
        restore.setOnClickListener(v -> restore());
        page.addView(restore);
        TextView report = Ui.label(this, "VER RELATÓRIO");
        report.setPadding(0, dp(12), 0, dp(6));
        report.setOnClickListener(v -> alert("Relatório",
                tweaks.report().isEmpty() ? "Nada foi aplicado desde que o app abriu." : tweaks.report()));
        page.addView(report);
    }

    private void option(LinearLayout page, String name, String key, int[] values, int def, IntFunction<String> show) {
        int current = tweaks.prefs.getInt(key, def), index = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == current) index = i;
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        TextView value = Ui.text(this, show.apply(values[index]), 26, Ui.TEXT, 200, 0);
        head.addView(Ui.text(this, name, 15, Ui.TEXT, 500, 0), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(value);
        page.addView(head, lp(-1, -2, dp(16)));
        page.addView(new Ui.Slider(this, values.length, index, i -> {
            tweaks.prefs.edit().putInt(key, values[i]).apply();
            value.setText(show.apply(values[i]));
        }), lp(-1, -2, dp(2)));
        page.addView(Ui.line(this));
    }

    private Switch toggle(LinearLayout page, String name, String hint, String key, Consumer<Boolean> change) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, dp(14));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, name, 15, Ui.TEXT, 500, 0));
        if (hint != null) texts.addView(Ui.text(this, hint, 12, Ui.MUTED, 500, 0));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this);
        s.setChecked(tweaks.prefs.getBoolean(key, false));
        s.setOnCheckedChangeListener((b, on) -> {
            if (!b.isPressed()) return;
            tweaks.prefs.edit().putBoolean(key, on).apply();
            change.accept(on);
        });
        row.addView(s);
        page.addView(row);
        page.addView(Ui.line(this));
        return s;
    }

    // ---------------------------------------------------------------- Celular

    private void device(LinearLayout page) {
        title(page, "Celular", "DADOS REAIS DO APARELHO");
        List<Supplier<String>> sources = new ArrayList<>();
        List<TextView> views = new ArrayList<>();
        info(page, sources, views, "Modelo", () -> Build.MANUFACTURER + " " + Build.MODEL);
        info(page, sources, views, "Android", () -> Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        info(page, sources, views, "Processador", () -> Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : Build.HARDWARE);
        info(page, sources, views, "Núcleos", () -> String.valueOf(Runtime.getRuntime().availableProcessors()));
        info(page, sources, views, "Tela em uso", () -> {
            android.graphics.Rect r = getWindowManager().getMaximumWindowMetrics().getBounds();
            return r.width() + " × " + r.height();
        });
        info(page, sources, views, "DPI", () -> String.valueOf(getResources().getConfiguration().densityDpi));
        info(page, sources, views, "Taxa de atualização", () -> Math.round(display().getRefreshRate()) + " Hz");
        info(page, sources, views, "RAM livre", () -> gb(memory().availMem) + " de " + gb(memory().totalMem));
        info(page, sources, views, "Armazenamento livre", () -> {
            StatFs s = new StatFs(Environment.getDataDirectory().getPath());
            return gb(s.getAvailableBytes()) + " de " + gb(s.getTotalBytes());
        });
        info(page, sources, views, "Bateria", () -> batteryPercent() + "%");
        info(page, sources, views, "Temperatura da bateria",
                () -> String.format(new Locale("pt", "BR"), "%.1f °C", battery(BatteryManager.EXTRA_TEMPERATURE) / 10f));
        info(page, sources, views, "Tensão da bateria",
                () -> String.format(new Locale("pt", "BR"), "%.2f V", battery(BatteryManager.EXTRA_VOLTAGE) / 1000f));
        info(page, sources, views, "Ligado há", () -> {
            long min = SystemClock.elapsedRealtime() / 60000;
            return (min / 60) + " h " + (min % 60) + " min";
        });
        refresh = () -> {
            for (int i = 0; i < views.size(); i++) views.get(i).setText(sources.get(i).get());
        };
    }

    private void info(LinearLayout page, List<Supplier<String>> sources, List<TextView> views,
                      String name, Supplier<String> source) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(16), 0, dp(16));
        row.addView(Ui.text(this, name, 13, Ui.MUTED, 600, 0));
        TextView value = Ui.text(this, "", 15, Ui.TEXT, 400, 0);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = dp(12);
        row.addView(value, p);
        page.addView(row);
        page.addView(Ui.line(this));
        sources.add(source);
        views.add(value);
    }

    // ---------------------------------------------------------------- Ajustes

    private void settings(LinearLayout page) {
        title(page, "Ajustes", "SISTEMA");
        toggle(page, "Taxa de atualização máxima", "Gasta mais bateria", "hz", on -> {
            float max = 60;
            for (Display.Mode m : display().getSupportedModes()) max = Math.max(max, m.getRefreshRate());
            float rate = max;
            system("hz", on, () -> tweaks.maxRefresh(on, rate));
        });
        toggle(page, "Desligar desfoque do sistema", "Alivia um pouco a GPU", "blur",
                on -> system("blur", on, () -> tweaks.noBlur(on)));
        toggle(page, "Desativar Google Play Services",
                "CUIDADO: a maioria dos apps do Google para. Ligue o Não Perturbe.", "gms", on -> {
                    if (!on) {
                        system("gms", false, () -> tweaks.disableGms(false));
                        return;
                    }
                    new AlertDialog.Builder(this).setTitle("Desativar o Google Play Services?")
                            .setMessage("Notificações, login e vários apps vão parar de funcionar até você religar. O Fortnite também pode reclamar.")
                            .setPositiveButton("Desativar", (d, w) -> system("gms", true, () -> tweaks.disableGms(true)))
                            .setNegativeButton("Cancelar", (d, w) -> revert("gms", true))
                            .setOnCancelListener(d -> revert("gms", true))
                            .show();
                });
        page.addView(Ui.button(this, "RESTAURAR TUDO", v -> restore()));
        page.addView(shizukuLine());
        TextView credits = Ui.label(this, "Nexora " + BuildConfig.VERSION_NAME + "\ncriado por neh\nKauan Natan");
        credits.setPadding(0, dp(26), 0, 0);
        page.addView(credits);
    }

    private void revert(String key, boolean was) {
        tweaks.prefs.edit().putBoolean(key, !was).apply();
        build();
    }

    private void system(String key, boolean on, Supplier<Boolean> action) {
        if (!ready()) {
            revert(key, on);
            return;
        }
        job(action, ok -> {
            if (!ok) {
                revert(key, on);
                alert("O celular recusou o comando", tweaks.report());
            }
        });
    }

    // ---------------------------------------------------------------- Ações

    private boolean ready() {
        if (Shell.allowed()) return true;
        askShizuku();
        return false;
    }

    private void restore() {
        if (!ready()) return;
        job(tweaks::restoreAll, ok -> {
            if (ok) {
                toast("Padrão restaurado.");
                build();
            } else {
                alert("Algo não foi restaurado", tweaks.report());
            }
        });
    }

    /** Roda o trabalho fora da interface, um de cada vez. */
    private void job(Supplier<Boolean> work, Consumer<Boolean> done) {
        if (busy) return;
        busy = true;
        tweaks.clearReport();
        toast("Aplicando…");
        worker.execute(() -> {
            boolean ok;
            try {
                ok = work.get();
            } catch (Exception e) {
                ok = false;
            }
            boolean result = ok;
            main.post(() -> {
                busy = false;
                if (!isDestroyed()) done.accept(result);
            });
        });
    }

    private void launchGame() {
        Intent i = getPackageManager().getLaunchIntentForPackage(Tweaks.FORTNITE);
        if (i == null) alert("Fortnite não encontrado", "Os ajustes foram aplicados, mas não achei o jogo instalado.");
        else startActivity(i);
    }

    private void alert(String title, String message) {
        if (!isFinishing()) {
            new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK", null).show();
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- Leituras

    private ActivityManager.MemoryInfo memory() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(m);
        return m;
    }

    private int battery(String extra) {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i == null ? 0 : i.getIntExtra(extra, 0);
    }

    private int batteryPercent() {
        return getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private Display display() {
        return getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
    }

    private static String gb(long bytes) {
        return String.format(new Locale("pt", "BR"), "%.1f GB", bytes / 1e9);
    }
}
