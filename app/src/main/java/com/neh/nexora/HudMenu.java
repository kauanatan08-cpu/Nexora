package com.neh.nexora;

import android.app.ActivityManager;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Mini menu que abre ao tocar no monitor flutuante. */
final class HudMenu {
    private static final Locale BR = new Locale("pt", "BR");

    private final MeterService service;
    private final WindowManager windows;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService worker;
    private ScrollView view;
    private TextView now, apps, tips, dnd;

    HudMenu(MeterService service) {
        this.service = service;
        windows = service.getSystemService(WindowManager.class);
    }

    boolean open() {
        return view != null;
    }

    void toggle() {
        if (open()) close();
        else show();
    }

    /** Chamado a cada segundo com os números da sessão. */
    void update(String status, List<String> recommendations) {
        main.post(() -> {
            if (!open()) return;
            now.setText(status);
            tips.setText("• " + String.join("\n• ", recommendations));
        });
    }

    private void show() {
        worker = Executors.newSingleThreadExecutor();
        LinearLayout box = new LinearLayout(service);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(service, 16);
        box.setPadding(pad, pad, pad, pad);

        LinearLayout head = new LinearLayout(service);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(service, "NEXORA", 14, Ui.TEXT, 700, .4f), new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = Ui.text(service, "✕", 18, Ui.TEXT, 700, 0);
        x.setGravity(Gravity.CENTER);
        x.setContentDescription("Fechar menu");
        x.setOnClickListener(v -> close());
        head.addView(x, new LinearLayout.LayoutParams(Ui.dp(service, 40), Ui.dp(service, 32)));
        box.addView(head);

        section(box, "AGORA");
        now = body(box, "Lendo…");
        section(box, "MEMÓRIA EM USO");
        apps = body(box, "Lendo…");
        button(box, "Atualizar lista", this::readApps);
        section(box, "RECOMENDAÇÕES");
        tips = body(box, "Lendo…");

        section(box, "ATALHOS");
        if (Shell.allowed()) button(box, "Liberar RAM", this::freeRam);
        if (service.getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted()) {
            dnd = button(box, "", () -> {
                service.toggleDnd();
                dndLabel();
            });
            dndLabel();
        }
        button(box, "Encerrar sessão", service::stopSelf);

        view = new ScrollView(service);
        view.addView(box);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0090512);
        bg.setCornerRadius(Ui.dp(service, 22));
        bg.setStroke(Ui.dp(service, 1), (Ui.MAIN & 0x00FFFFFF) | 0xAA000000);
        view.setBackground(bg);
        view.setClipToOutline(true);

        DisplayMetrics screen = service.getResources().getDisplayMetrics();
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                Math.min(Ui.dp(service, 290), screen.widthPixels - Ui.dp(service, 32)),
                Math.min(Ui.dp(service, 500), screen.heightPixels * 3 / 4),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // Toques fora do menu continuam indo para o jogo.
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        p.x = Ui.dp(service, 16);
        windows.addView(view, p);
        readApps();
    }

    void close() {
        if (view == null) return;
        windows.removeView(view);
        view = null;
        dnd = null;
        worker.shutdown();
    }

    private void section(LinearLayout box, String name) {
        TextView t = Ui.label(service, name);
        t.setGravity(Gravity.START);
        t.setPadding(0, Ui.dp(service, 14), 0, Ui.dp(service, 4));
        box.addView(t);
    }

    private TextView body(LinearLayout box, String text) {
        TextView t = Ui.text(service, text, 12, Ui.TEXT, 500, 0);
        box.addView(t);
        return t;
    }

    private TextView button(LinearLayout box, String name, Runnable click) {
        TextView t = Ui.text(service, name, 12, Ui.TEXT, 700, 0);
        t.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x26FFFFFF);
        bg.setCornerRadius(Ui.dp(service, 16));
        t.setBackground(bg);
        t.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Ui.dp(service, 38));
        p.topMargin = Ui.dp(service, 8);
        box.addView(t, p);
        return t;
    }

    private void dndLabel() {
        boolean on = service.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
                != NotificationManager.INTERRUPTION_FILTER_ALL;
        if (dnd != null) dnd.setText(on ? "Não perturbe: ligado" : "Não perturbe: desligado");
    }

    /** A lista é pesada, por isso só é lida ao abrir o menu ou no botão. */
    private void readApps() {
        if (!Shell.allowed()) {
            apps.setText(String.format(BR, "Nexora: %d MB\nPara ver os outros apps, conecte o Shizuku.",
                    Debug.getPss() / 1024));
            return;
        }
        apps.setText("Lendo…");
        String game = service.gamePackage();
        worker.execute(() -> {
            StringBuilder out = new StringBuilder();
            int others = 0;
            for (Games.Memory m : Games.memory()) {
                boolean fixed = m.pkg.equals(game) || m.pkg.equals(service.getPackageName());
                if (!fixed && ++others > 5) continue;
                out.append(m.pkg.equals(game) ? "Jogo" : Games.name(service, m.pkg))
                        .append(": ").append(m.mb).append(" MB\n");
            }
            String text = out.length() == 0 ? "O celular não informou o uso de memória." : out.toString().trim();
            main.post(() -> {
                if (open()) apps.setText(text);
            });
        });
    }

    private void freeRam() {
        apps.setText("Liberando…");
        worker.execute(() -> {
            float before = available();
            boolean ok = Shell.run("am kill-all").ok();
            SystemClock.sleep(1500);
            String text = ok ? String.format(BR, "RAM livre: %.1f GB antes, %.1f GB agora.", before, available())
                    : "O celular recusou o comando.";
            main.post(() -> {
                if (open()) apps.setText(text);
            });
        });
    }

    private float available() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        service.getSystemService(ActivityManager.class).getMemoryInfo(m);
        return m.availMem / 1e9f;
    }
}
