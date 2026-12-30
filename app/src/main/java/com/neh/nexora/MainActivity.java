package com.neh.nexora;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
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
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final int PICK = 7;
    private static final String[] TABS = {"Início", "Fortnite", "Jogos", "Celular", "Ajustes"};
    private static final int[] SCALES = {30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 100};
    private static final int[] FPS = {0, 30, 40, 45, 60, 90, 120};
    private static final int[] WIDTHS = {540, 600, 720, 900, 0};
    private static final int[] SECONDS = {3, 5, 10, 15, 20, 30};

    // Presets: os mesmos valores de resolução, downscale e FPS do app antigo.
    private static final String[] PRESET_IDS = {"recommended", "performance", "balanced", "custom"};
    private static final String[] PRESET_NAMES = {"Recomendado", "Performance", "Equilíbrio", "Manual"};
    private static final String[] PRESET_HINTS = {
            "600p · 30 FPS · resolução interna 30%",
            "540p · 30 FPS · resolução interna 30%",
            "720p · 30 FPS · resolução interna 50%",
            "Personalizado: ajuste cada detalhe."};
    private static final int[] DPIS = {0, 240, 280, 320, 360, 400, 440, 480};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    Tweaks tweaks;
    private GamingScreens gaming;
    /** Jogo aberto na aba Jogos, ou null. */
    private String openPackage;
    /** Jogo do Laboratório aberto, ou null. */
    private String labPackage;
    private int tab;
    private boolean busy;
    /** Página do tutorial; -1 quando ele está fechado. */
    private int step = -1;
    private ScrollView scroller;
    private AlertDialog countdown;
    private Runnable countStep;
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
        gaming = new GamingScreens(this);
        if (!tweaks.prefs.getBoolean("tutorial_done", false)) step = 0;
        if (state != null) {
            tab = state.getInt("tab");
            step = state.getInt("step", step);
            openPackage = state.getString("game");
            labPackage = state.getString("lab");
        }
        Shell.onChange = () -> main.post(() -> {
            refresh.run();
            if (!isDestroyed()) worker.execute(() -> Reactivate.grant(this));
        });
        Shizuku.addBinderReceivedListenerSticky(binder);
        Shizuku.addBinderDeadListener(dead);
        Shizuku.addRequestPermissionResultListener(permission);
        build();
        if (step < 0 && tweaks.prefs.getInt("seen_version", 0) != BuildConfig.VERSION_CODE) news();
    }

    private void news() {
        NewsDialog.show(this, () -> tweaks.prefs.edit().putInt("seen_version", BuildConfig.VERSION_CODE).apply());
    }

    private static final int PICK_MODEL = 7;
    private LuliChat chat;

    void openChat() {
        chat = new LuliChat(this);
        chat.show();
    }

    /** O modelo sai da memória quando o app vai para trás, para não disputar com o jogo. */
    @Override
    protected void onStop() {
        super.onStop();
        if (chat != null) chat.dismiss();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_MODEL || result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        toast("Copiando o modelo, espere…");
        java.io.File target = LuliAi.model(this);
        new Thread(() -> {
            java.io.File part = new java.io.File(target.getPath() + ".parte");
            boolean ok = false;
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                java.nio.file.Files.copy(in, part.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                // Menor que isso não é o modelo (página de erro ou download pela metade).
                ok = part.length() > 200_000_000L && part.renameTo(target);
            } catch (Exception ignored) {
            }
            if (!ok) part.delete();
            boolean done = ok;
            main.post(() -> {
                if (isDestroyed()) return;
                alert("IA da Luli", done ? "Modelo instalado. Pode apagar o arquivo dos Downloads para liberar espaço."
                        : "Não deu para usar esse arquivo. Confira se o download terminou e se há espaço livre.");
                rebuildHere();
            });
        }).start();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        out.putInt("step", step);
        out.putString("game", openPackage);
        out.putString("lab", labPackage);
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
        stopCountdown();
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

    int dp(float v) {
        return Ui.dp(this, v);
    }

    static LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = top;
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    private void build() {
        getWindow().setDecorFitsSystemWindows(false);
        android.graphics.Rect screen = getWindowManager().getMaximumWindowMetrics().getBounds();
        Wall.load(this, screen.width(), screen.height(),
                tweaks.prefs.getInt("theme", 0), tweaks.prefs.getInt("frost", 1));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Wall.background());
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(18) + i.left, dp(12) + i.top, dp(18) + i.right, dp(10) + i.bottom);
            return WindowInsets.CONSUMED;
        });

        // Topo
        FrameLayout top = new FrameLayout(this);
        ImageView logo = new ImageView(this);
        logo.setImageBitmap(themedLogo());
        top.addView(logo, new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER_VERTICAL));
        top.addView(Ui.text(this, getString(R.string.app_name).toUpperCase(Locale.ROOT), 14, Ui.TEXT, 500, .65f),
                new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        top.addView(Ui.label(this, BuildConfig.VERSION_NAME.replace("-beta", "")),
                new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        root.addView(top, lp(-1, dp(46), 0));

        ScrollView scroll = new ScrollView(this);
        scroller = scroll;
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 0, 0, dp(20));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // Menu de baixo, em vidro
        Glass nav = new Glass(this, 32);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            TextView item = Ui.text(this, TABS[i], 12, i == tab ? Ui.TEXT : Ui.MUTED, i == tab ? 700 : 600, 0);
            item.setGravity(Gravity.CENTER);
            if (i == tab) {
                GradientDrawable pill = new GradientDrawable();
                pill.setColor((Ui.MAIN & 0x00FFFFFF) | 0x99000000);
                pill.setCornerRadius(dp(26));
                pill.setStroke(dp(1), 0x66FFFFFF);
                item.setBackground(pill);
            }
            item.setOnClickListener(v -> {
                if (tab != index || openPackage != null || labPackage != null) {
                    tab = index;
                    openPackage = null;
                    labPackage = null;
                    build();
                }
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(44), 1));
        }
        if (step < 0) root.addView(nav);

        refresh = () -> {};
        if (step >= 0) tutorial(page);
        else if (labPackage != null) new Lab(this).screen(page, labPackage);
        else if (tab == 0) home(page);
        else if (tab == 1) game(page);
        else if (tab == 2 && openPackage != null) gaming.detail(page, openPackage);
        else if (tab == 2) gaming.library(page);
        else if (tab == 3) device(page);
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

    // ---------------------------------------------------------------- Tutorial

    /** Cada página: título e textos em pares {nome, explicação}. Para mudar o tutorial, edite aqui. */
    private static final String[][] TUTORIAL = {
            {"Bem-vindo",
                    "O que é", "O Nexora ajusta e mede o desempenho dos seus jogos, com foco no Fortnite.",
                    "Precisa do Shizuku", "É ele que deixa o app mudar essas configurações, sem root.",
                    "Dá para desfazer", "O botão Restaurar volta o celular ao normal."},
            {"Shizuku",
                    "1. Instalar", "Baixe o app Shizuku.",
                    "2. Opções do desenvolvedor", "Em Configurações > Sobre o telefone, toque 7 vezes em Número da versão.",
                    "3. Iniciar", "Com Wi-Fi ligado, ative a Depuração sem fio. No Shizuku, faça o pareamento e toque em Iniciar.",
                    "4. Permitir", "Volte aqui e toque em Permitir. Depois de reiniciar o celular, inicie o Shizuku de novo."},
            {"Aba Fortnite",
                    "Presets", "Recomendado, Performance e Equilíbrio já vêm prontos. Manual deixa você escolher.",
                    "Resolução interna", "Quanto menor, mais leve e mais borrado.",
                    "Limite de FPS", "Um número que o celular mantém é melhor que um alto que oscila.",
                    "Resolução da tela e DPI", "Mudam o celular inteiro. Continuam até você restaurar.",
                    "Aplicar e jogar", "Os ajustes só valem depois de tocar neste botão."},
            {"Aba Jogos",
                    "Biblioteca", "Mostra seus jogos. Se faltar algum, use Adicionar app.",
                    "Perfil e partidas", "Cada jogo tem o próprio perfil, histórico e comparação.",
                    "Sem Shizuku", "Grava temperatura, RAM e duração. FPS só com Shizuku.",
                    "Encerrar a partida", "Volte ao Nexora ou segure no monitor."},
            {"Extras",
                    "Medidor de FPS", "Mostra FPS no jogo. Toque para o menu, arraste para mover, segure para encerrar.",
                    "Limpeza profunda", "Atenção: alarmes e avisos dos apps fechados param até abrir de novo.",
                    "Compilação AOT", "Pode demorar alguns minutos para aplicar."},
            {"Pronto",
                    "Deu algo errado?", "Toque em Restaurar padrão. Ver relatório mostra o que o celular aceitou.",
                    "Fortnite reclamou da depuração?", "O Nexora desliga a depuração depois de aplicar. Os ajustes ficam, mas o medidor de FPS para.",
                    "Do seu jeito", "Em Ajustes você troca o papel de parede, a cor e o vidro."}};

    private void tutorial(LinearLayout page) {
        int current = Math.min(step, TUTORIAL.length - 1);
        String[] content = TUTORIAL[current];
        title(page, content[0], "PASSO " + (current + 1) + " DE " + TUTORIAL.length);
        LinearLayout box = card(page);
        for (int i = 1; i < content.length; i += 2) {
            box.addView(Ui.text(this, content[i], 15, Ui.TEXT, 700, 0), lp(-1, -2, dp(12)));
            box.addView(Ui.text(this, content[i + 1], 13, Ui.MUTED, 500, 0), lp(-1, -2, dp(3)));
        }
        box.addView(new View(this), lp(-1, dp(10), 0));

        if (current == 1) {
            page.addView(new Ui.Chips(this, new String[]{"Abrir o Shizuku", "Permitir"}, -1, i -> {
                if (i == 0) openShizuku();
                else askShizuku();
            }), lp(-1, -2, dp(14)));
            TextView status = shizukuLine();
            page.addView(status);
            refresh = () -> status.setText(Shell.status());
        }

        page.addView(Ui.button(this, current == TUTORIAL.length - 1 ? "COMEÇAR" : "PRÓXIMO", v -> {
            if (step >= TUTORIAL.length - 1) closeTutorial();
            else {
                step++;
                build();
            }
        }));
        LinearLayout links = new LinearLayout(this);
        TextView back = Ui.label(this, current > 0 ? "VOLTAR" : "");
        back.setPadding(0, dp(18), 0, dp(10));
        back.setOnClickListener(v -> {
            if (step > 0) {
                step--;
                build();
            }
        });
        TextView skip = Ui.label(this, "PULAR");
        skip.setPadding(0, dp(18), 0, dp(10));
        skip.setOnClickListener(v -> closeTutorial());
        links.addView(back, new LinearLayout.LayoutParams(0, -2, 1));
        links.addView(skip, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(links);
    }

    private void closeTutorial() {
        tweaks.prefs.edit().putBoolean("tutorial_done", true)
                .putInt("seen_version", BuildConfig.VERSION_CODE).apply();
        step = -1;
        tab = 0;
        build();
    }

    private void openShizuku() {
        Intent i = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (i == null) alert("Shizuku não instalado", "Procure por Shizuku na Play Store e instale.");
        else startActivity(i);
    }

    /** Grupo de itens dentro de um cartão de vidro. */
    LinearLayout card(LinearLayout page) {
        Glass g = new Glass(this, 28);
        g.setPadding(dp(18), dp(6), dp(18), dp(8));
        page.addView(g, lp(-1, -2, dp(14)));
        return g;
    }

    private android.graphics.Bitmap themedLogo() {
        android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeResource(getResources(), R.mipmap.logo)
                .copy(android.graphics.Bitmap.Config.ARGB_8888, true);
        float[] hsv = new float[3];
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                int p = b.getPixel(x, y);
                if (Color.alpha(p) == 0) continue;
                Color.colorToHSV(p, hsv);
                hsv[0] = Theme.hue;
                hsv[1] *= Theme.saturation;
                b.setPixel(x, y, Color.HSVToColor(Color.alpha(p), hsv));
            }
        }
        return b;
    }

    void title(LinearLayout page, String name, String sub) {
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
        new Modes(this).banner(page);
        page.addView(new Ui.Chips(this, new String[]{"Falar com a Luli"}, -1, i -> openChat()), lp(-1, -2, dp(14)));
        FrameLayout center = new FrameLayout(this);
        Glass lens = new Glass(this, 130);
        FrameLayout.LayoutParams lensSize = new FrameLayout.LayoutParams(dp(222), dp(222), Gravity.CENTER);
        center.addView(lens, lensSize);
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

        LinearLayout stats = card(page);
        LinearLayout row = new LinearLayout(this);
        TextView temp = stat(row, "TEMP.");
        TextView battery = stat(row, "BATERIA");
        TextView hz = stat(row, "HZ");
        stats.addView(row);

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
        page.addView(new Ui.Chips(this, new String[]{"Reativar Shizuku"}, -1, i -> reactivate()),
                lp(-1, -2, dp(14)));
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

    @android.annotation.TargetApi(33)
    private void addTile() {
        getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                new android.content.ComponentName(this, ShizukuTile.class), "Reativar Shizuku",
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile), getMainExecutor(),
                result -> {
                    if (result == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                        toast("O atalho já está lá.");
                    }
                });
    }

    /** Um toque: liga a depuração e manda o Shizuku iniciar. */
    void reactivate() {
        String token = tweaks.prefs.getString(Reactivate.TOKEN, "");
        if (token.isEmpty()) {
            askToken();
        } else if (!Reactivate.permitted(this) && !Shell.allowed()) {
            alert("Falta uma vez", "Ligue o Shizuku manualmente e abra o Nexora. Ele pega a permissão sozinho e, "
                    + "daí em diante, este botão funciona.");
        } else if (busy) {
            toast("Ainda aplicando, espere um pouco.");
        } else {
            busy = true;
            toast("Ligando o Shizuku…");
            worker.execute(() -> {
                Reactivate.grant(this);
                String result = Reactivate.run(this, token);
                main.post(() -> {
                    busy = false;
                    if (isDestroyed()) return;
                    Shell.connect();
                    refresh.run();
                    alert("Shizuku", result);
                });
            });
        }
    }

    private void askToken() {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setHint("Cole a senha (auth)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle("Senha do Shizuku")
                .setMessage("No Shizuku do thedjchi, toque em View intents e copie o valor de auth. "
                        + "Ela fica só neste aparelho.")
                .setView(input)
                .setPositiveButton("Salvar", (d, w) -> {
                    tweaks.prefs.edit().putString(Reactivate.TOKEN, input.getText().toString().trim()).apply();
                    toast("Senha salva.");
                })
                .setNegativeButton("Cancelar", null).show();
    }

    // ---------------------------------------------------------------- Jogo

    private void game(LinearLayout page) {
        title(page, "Fortnite", "PERFIL E DESEMPENHO");
        Modes modes = new Modes(this);
        modes.banner(page);
        int preset = presetIndex();
        TextView hint = Ui.label(this, PRESET_HINTS[preset]);
        Ui.Chips chips = new Ui.Chips(this, PRESET_NAMES, preset, i -> {
            applyPreset(i);
            rebuildHere();
        });
        page.addView(chips, lp(-1, -2, dp(16)));
        hint.setPadding(0, dp(10), 0, 0);
        page.addView(hint);

        // Mexer em qualquer ajuste muda para "Manual".
        Runnable manual = () -> {
            tweaks.prefs.edit().putString("preset", "custom").apply();
            chips.select(3);
            hint.setText(PRESET_HINTS[3]);
        };

        section(page, "MODO DE JOGO");
        boolean android = tweaks.prefs.getBoolean("android_mode", false);
        page.addView(new Ui.Chips(this, new String[]{"Meus ajustes", "Performance do Android"}, android ? 1 : 0, i -> {
            tweaks.prefs.edit().putBoolean("android_mode", i == 1).apply();
            rebuildHere();
        }), lp(-1, -2, dp(10)));
        if (android) {
            TextView note = Ui.label(this, "Resolução interna e FPS abaixo ficam sem efeito neste modo. Nem todo jogo aceita.");
            note.setPadding(0, dp(8), 0, 0);
            page.addView(note);
        }

        LinearLayout tune = card(page);
        option(tune, "Resolução interna", "scale", SCALES, 100, v -> v + "%", manual);
        option(tune, "Limite de FPS", "fps", FPS, 0, v -> v == 0 ? "Livre" : String.valueOf(v), manual);
        option(tune, "Resolução da tela", "width", WIDTHS, 0, v -> v == 0 ? "Nativa" : v + "p", manual);
        option(tune, "DPI", "dpi", DPIS, 0, v -> v == 0 ? "Auto" : String.valueOf(v), manual);

        section(page, "EXTRAS");
        LinearLayout extra = card(page);
        toggle(extra, "Monitor flutuante", "Toque nele para abrir o menu, segure para encerrar", "meter", on -> {});
        if (!tweaks.prefs.contains("record")) tweaks.prefs.edit().putBoolean("record", true).apply();
        toggle(extra, "Gravar a partida", "Para o histórico e o diagnóstico", "record", on -> {});
        toggle(extra, "Limpeza profunda", "Fecha seus apps. Alarmes e avisos deles param até abrir de novo", "deep", on -> {});
        toggle(extra, "Desligar economia de bateria", "A economia reduz o desempenho", "nosaver", on -> {});
        toggle(extra, "Limpar RAM antes de abrir", "Fecha apps em segundo plano", "clean", on -> manual.run());
        toggle(extra, "Performance fixa", "Desempenho estável, se o aparelho aceitar", "fixed", on -> manual.run());
        toggle(extra, "Não perturbe", "Menos interrupções na partida", "dnd", on -> {});
        toggle(extra, "Pausar buscas de Wi-Fi e Bluetooth", "Pode ajudar a evitar picos de ping", "scans", on -> {});
        toggle(extra, "Brilho reduzido", "Metade do brilho: menos calor", "dim", on -> {});
        toggle(extra, "Desligar animações do sistema", "Deixa o celular mais ágil fora do jogo", "anim", on -> {});
        toggle(extra, "Compilação AOT", "O jogo pode abrir mais rápido. Demora ao aplicar", "aot", on -> {});

        section(page, "DEPOIS DE APLICAR");
        LinearLayout after = card(page);
        if (!tweaks.prefs.contains("debugoff")) tweaks.prefs.edit().putBoolean("debugoff", true).apply();
        toggle(after, "Desligar a depuração", "USB e Wi-Fi. O Shizuku e o FPS param até você ligar de novo", "debugoff",
                on -> {});

        modes.section(page);

        section(page, "DESCOBRIR O MELHOR AJUSTE");
        page.addView(new Ui.Chips(this, new String[]{"Laboratório da Luli"}, -1, i -> openLab(Tweaks.FORTNITE)),
                lp(-1, -2, dp(10)));

        section(page, "ABRIR O FORTNITE");
        int mode = tweaks.prefs.getInt("launch", 1);
        page.addView(new Ui.Chips(this, new String[]{"Manual", "Imediato", "Contagem"}, mode, i -> {
            tweaks.prefs.edit().putInt("launch", i).apply();
            rebuildHere();
        }), lp(-1, -2, dp(10)));
        if (mode == 2) {
            option(page, "Tempo de contagem", "seconds", SECONDS, 10, v -> v + " s", () -> {});
        }

        page.addView(Ui.button(this, mode == 0 ? "APLICAR" : "APLICAR E JOGAR", v -> applyAll()));
        List<Session> past = Session.list(this, Tweaks.FORTNITE);
        TextView last = Ui.label(this, (past.isEmpty() ? "" : past.get(0).headline() + "\n") + "HISTÓRICO E DIAGNÓSTICO ›");
        last.setPadding(0, dp(18), 0, dp(6));
        last.setOnClickListener(v -> {
            tab = 2;
            openGame(Tweaks.FORTNITE);
        });
        page.addView(last);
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

    void section(LinearLayout page, String name) {
        TextView t = Ui.label(this, name);
        t.setGravity(Gravity.START);
        page.addView(t, lp(-1, -2, dp(28)));
    }

    private int presetIndex() {
        String id = tweaks.prefs.getString("preset", "custom");
        for (int i = 0; i < PRESET_IDS.length; i++) if (PRESET_IDS[i].equals(id)) return i;
        return 3;
    }

    private void applyPreset(int i) {
        SharedPreferences.Editor e = tweaks.prefs.edit().putString("preset", PRESET_IDS[i]);
        if (i == 0) preset(e, 600, 30, 30, true, false);
        if (i == 1) preset(e, 540, 30, 30, true, false);
        if (i == 2) preset(e, 720, 50, 30, false, false);
        e.apply();
    }

    private static void preset(SharedPreferences.Editor e, int width, int scale, int fps,
                               boolean clean, boolean fixed) {
        e.putInt("width", width).putInt("scale", scale).putInt("fps", fps).putInt("dpi", 0)
                .putBoolean("clean", clean).putBoolean("fixed", fixed);
    }

    /** Redesenha sem voltar para o topo. */
    void rebuildHere() {
        int y = scroller.getScrollY();
        build();
        ScrollView now = scroller;
        now.post(() -> now.scrollTo(0, y));
    }

    void applyAll() {
        if (!ready()) return;
        // Só faz sentido checar quando o jogo vai abrir em seguida.
        if (tweaks.prefs.getInt("launch", 1) == 0) apply();
        else checkup(this::apply);
    }

    private void apply() {
        // Com o Modo Extremo segurando a tela em 480p, o perfil não mexe nela.
        boolean locked = new Boost(this).screenLocked();
        int scale = locked && Boost.EXTREME.equals(new Boost(this).active()) ? Math.min(50, tweaks.prefs.getInt("scale", 100)) : tweaks.prefs.getInt("scale", 100), fps = tweaks.prefs.getInt("fps", 0);
        int width = tweaks.prefs.getInt("width", 0), dpi = tweaks.prefs.getInt("dpi", 0);
        boolean clean = tweaks.prefs.getBoolean("clean", false);
        boolean[] extras = {true};
        boolean[] gameOk = {true};
        boolean android = tweaks.prefs.getBoolean("android_mode", false);
        boolean deep = tweaks.prefs.getBoolean("deep", false);
        boolean meter = tweaks.prefs.getBoolean("meter", false);
        boolean record = tweaks.prefs.getBoolean("record", true);
        String profile = android ? "Performance do Android" : (locked ? "tela reduzida" : width == 0 ? "tela nativa" : width + "p")
                + " · interna " + scale + "% · " + (fps == 0 ? "FPS livre" : fps + " FPS");
        Set<String> keep = essentialApps();
        stopService(new Intent(this, MeterService.class));
        job(() -> {
            boolean screen = locked || tweaks.applyScreen(width, dpi);
            gameOk[0] = tweaks.applyGame(scale, fps, android);
            extras[0] = tweaks.applyExtras();
            if (deep) tweaks.deepClean(keep);
            if (clean || deep) tweaks.cleanRam();
            if (meter) {
                extras[0] &= tweaks.allowOverlay(getPackageName());
                SystemClock.sleep(500);
            }
            return screen;
        }, ok -> {
            if (!ok) {
                alert("O celular recusou um comando", tweaks.report());
                return;
            }
            if (android && tweaks.performanceRefused) {
                toast("O Fortnite não aceitou o modo performance. Usei os ajustes personalizados.");
            } else if (!gameOk[0]) {
                toast("Este Android recusou parte do ajuste do jogo. Veja o relatório.");
            } else if (!extras[0]) {
                toast("Algum extra foi recusado. Veja o relatório.");
            }
            int mode = tweaks.prefs.getInt("launch", 1);
            boolean used = android && !tweaks.performanceRefused;
            String shown = android && !used ? "interna " + scale + "% · " + (fps == 0 ? "FPS livre" : fps + " FPS")
                    : profile;
            int limit = used ? 0 : fps;
            Runnable open = () -> startSession(Tweaks.FORTNITE, shown, limit, false, meter, record, mode != 0);
            Runnable go = tweaks.prefs.getBoolean("debugoff", true) ? () -> debugOffThen(open) : open;
            if (mode == 2) startCountdown(tweaks.prefs.getInt("seconds", 10), go);
            else {
                go.run();
                if (mode == 0) toast("Aplicado. Abra o Fortnite quando quiser.");
            }
        });
    }

    /** Desliga a depuração (último comando, porque o Shizuku para) e só então segue. */
    private void debugOffThen(Runnable then) {
        busy = true;
        worker.execute(() -> {
            Reactivate.grant(this);
            tweaks.debugOff();
            SystemClock.sleep(800);
            boolean still = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) != 0;
            main.post(() -> {
                busy = false;
                if (isDestroyed()) return;
                toast(still ? "Não consegui desligar a depuração. Desligue manualmente."
                        : "Depuração desligada. Ligue de novo quando terminar de jogar.");
                then.run();
            });
        });
    }

    /** Começa a gravar (e mostrar o monitor) e, se pedido, abre o jogo. */
    void startSession(String pkg, String profile, int limit, boolean dnd, boolean hud, boolean record, boolean launch) {
        if (hud && !Settings.canDrawOverlays(this)) {
            toast("Para ver o monitor, permita em Ajustes › Monitor flutuante.");
        }
        stopService(new Intent(this, MeterService.class));
        if (record || hud || dnd) {
            Intent i = new Intent(this, MeterService.class)
                    .putExtra(MeterService.PACKAGE, pkg).putExtra(MeterService.PROFILE, profile)
                    .putExtra(MeterService.LIMIT, limit).putExtra(MeterService.DND, dnd)
                    .putExtra(MeterService.HUD, hud).putExtra(MeterService.RECORD, record);
            // Pequena espera para a sessão anterior terminar de salvar.
            main.postDelayed(() -> {
                startForegroundService(i);
                if (launch) launchGame(pkg);
            }, 250);
        } else if (launch) {
            launchGame(pkg);
        }
    }

    /** Voltar ao Nexora encerra a sessão. */
    @Override
    protected void onRestart() {
        super.onRestart();
        if (stopService(new Intent(this, MeterService.class))) {
            main.postDelayed(() -> {
                if (!isDestroyed() && step < 0) rebuildHere();
            }, 1200);
        }
    }

    void openLab(String pkg) {
        labPackage = pkg;
        build();
    }

    /** A Luli confere o celular antes da partida e avisa o que pode atrapalhar. */
    void checkup(Runnable then) {
        if (!tweaks.prefs.getBoolean("checkup", true)) {
            then.run();
            return;
        }
        List<String> problems = new java.util.ArrayList<>();
        float temp = battery(BatteryManager.EXTRA_TEMPERATURE) / 10f;
        if (temp >= 38) problems.add("Já está quente (" + Math.round(temp) + "°). Deixe esfriar um pouco.");
        BatteryManager power = getSystemService(BatteryManager.class);
        if (power.isCharging()) problems.add("Está carregando: isso esquenta mais.");
        else if (batteryPercent() < 20) problems.add("Bateria em " + batteryPercent() + "%.");
        ActivityManager.MemoryInfo m = memory();
        if (m.lowMemory || m.availMem < m.totalMem * .15) problems.add("Pouca memória livre. Use o OTIMIZAR.");
        if (problems.isEmpty()) {
            then.run();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(12), dp(22), 0);
        box.addView(MascotView.still(this, dp(96), temp >= 42 ? 3 : temp >= 40 ? 2 : temp >= 38 ? 1 : 0),
                lp(-2, -2, 0));
        box.addView(Ui.text(this, "• " + String.join("\n• ", problems), 14, Ui.TEXT, 500, 0), lp(-1, -2, dp(10)));
        new AlertDialog.Builder(this).setTitle("Check-up da Luli").setView(box)
                .setPositiveButton("Jogar assim mesmo", (d, w) -> then.run())
                .setNegativeButton("Cancelar", null).show();
    }

    void openGame(String pkg) {
        openPackage = pkg;
        labPackage = null;
        build();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (labPackage != null) openLab(null);
        else if (openPackage != null) openGame(null);
        else super.onBackPressed();
    }

    float maxHz() {
        float max = 60;
        for (Display.Mode m : display().getSupportedModes()) max = Math.max(max, m.getRefreshRate());
        return max;
    }

    private Set<String> essentialApps() {
        Set<String> keep = new HashSet<>();
        keep.add(getPackageName());
        keep.add(Tweaks.FORTNITE);
        keep.add("com.epicgames.portal");
        keep.add("moe.shizuku.privileged.api");
        ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        if (home != null) keep.add(home.activityInfo.packageName);
        return keep;
    }

    private void startCountdown(int seconds, Runnable then) {
        stopCountdown();
        countdown = new AlertDialog.Builder(this)
                .setTitle("Abrindo o Fortnite")
                .setMessage(seconds + " s")
                .setNegativeButton("Cancelar", (d, w) -> stopCountdown())
                .setCancelable(false)
                .show();
        int[] left = {seconds};
        countStep = new Runnable() {
            @Override
            public void run() {
                if (countdown == null) return;
                if (--left[0] <= 0) {
                    stopCountdown();
                    then.run();
                } else {
                    countdown.setMessage(left[0] + " s");
                    main.postDelayed(this, 1000);
                }
            }
        };
        main.postDelayed(countStep, 1000);
    }

    private void stopCountdown() {
        if (countStep != null) main.removeCallbacks(countStep);
        countStep = null;
        if (countdown != null) countdown.dismiss();
        countdown = null;
    }

    void option(LinearLayout page, String name, String key, int[] values, int def, IntFunction<String> show,
                        Runnable changed) {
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
            changed.run();
        }), lp(-1, -2, dp(2)));
        page.addView(Ui.line(this));
    }

    Switch toggle(LinearLayout page, String name, String hint, String key, Consumer<Boolean> change) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, dp(14));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, name, 15, Ui.TEXT, 500, 0));
        if (hint != null) texts.addView(Ui.text(this, hint, 12, Ui.MUTED, 500, 0));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{Color.WHITE, 0xFFD5D0DD}));
        s.setTrackTintList(new ColorStateList(states, new int[]{Ui.MAIN, 0x55FFFFFF}));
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
        LinearLayout box = card(page);
        info(box, sources, views, "Modelo", () -> Build.MANUFACTURER + " " + Build.MODEL);
        info(box, sources, views, "Android", () -> Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        info(box, sources, views, "Processador", () -> Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : Build.HARDWARE);
        info(box, sources, views, "Núcleos", () -> String.valueOf(Runtime.getRuntime().availableProcessors()));
        info(box, sources, views, "Tela em uso", () -> {
            android.graphics.Rect r = getWindowManager().getMaximumWindowMetrics().getBounds();
            return r.width() + " × " + r.height();
        });
        info(box, sources, views, "DPI", () -> String.valueOf(getResources().getConfiguration().densityDpi));
        info(box, sources, views, "Taxa de atualização", () -> Math.round(display().getRefreshRate()) + " Hz");
        info(box, sources, views, "RAM livre", () -> gb(memory().availMem) + " de " + gb(memory().totalMem));
        info(box, sources, views, "Armazenamento livre", () -> {
            StatFs s = new StatFs(Environment.getDataDirectory().getPath());
            return gb(s.getAvailableBytes()) + " de " + gb(s.getTotalBytes());
        });
        info(box, sources, views, "Bateria", () -> batteryPercent() + "%");
        info(box, sources, views, "Temperatura da bateria",
                () -> String.format(new Locale("pt", "BR"), "%.1f °C", battery(BatteryManager.EXTRA_TEMPERATURE) / 10f));
        info(box, sources, views, "Tensão da bateria",
                () -> String.format(new Locale("pt", "BR"), "%.2f V", battery(BatteryManager.EXTRA_VOLTAGE) / 1000f));
        info(box, sources, views, "Ligado há", () -> {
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
        title(page, "Ajustes", "APARÊNCIA");
        appearance(card(page));
        section(page, "SISTEMA");
        LinearLayout sys = card(page);
        toggle(sys, "Taxa de atualização máxima", "Gasta mais bateria", "hz", on -> {
            float max = 60;
            for (Display.Mode m : display().getSupportedModes()) max = Math.max(max, m.getRefreshRate());
            float rate = max;
            system("hz", on, () -> tweaks.maxRefresh(on, rate));
        });
        toggle(sys, "Desligar desfoque do sistema", "Alivia um pouco a GPU", "blur",
                on -> system("blur", on, () -> tweaks.noBlur(on)));
        toggle(sys, "Desativar Google Play Services",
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
        gaming.hudSettings(page);
        section(page, "PARTIDA");
        LinearLayout match = card(page);
        if (!tweaks.prefs.contains("checkup")) tweaks.prefs.edit().putBoolean("checkup", true).apply();
        toggle(match, "Check-up antes de jogar", "A Luli avisa se o celular não está bem", "checkup", on -> {});
        if (!tweaks.prefs.contains("heat_alert")) tweaks.prefs.edit().putBoolean("heat_alert", true).apply();
        toggle(match, "Alerta de calor", "Aviso na tela aos 40° e 42°", "heat_alert", on -> {});
        section(page, "IA DA LULI (OPCIONAL)");
        LinearLayout brain = card(page);
        boolean has = LuliAi.model(this).exists();
        brain.addView(Ui.text(this, has ? "Modelo instalado. A Luli já conversa no chat."
                : "Baixe o arquivo gemma3-1b-it-int4.task (529 MB) e escolha ele aqui. Roda no celular, sem internet.",
                13, Ui.MUTED, 500, 0), lp(-1, -2, dp(12)));
        brain.addView(new Ui.Chips(this, has ? new String[]{"Abrir o chat", "Apagar modelo"}
                : new String[]{"Página do download", "Escolher arquivo"}, -1, i -> {
            if (has && i == 0) openChat();
            else if (has) {
                LuliAi.model(this).delete();
                rebuildHere();
            } else if (i == 0) {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://huggingface.co/litert-community/Gemma3-1B-IT/tree/main")));
            } else {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_MODEL);
            }
        }), lp(-1, -2, dp(10)));
        brain.addView(new View(this), lp(-1, dp(10), 0));

        section(page, "REATIVAR SHIZUKU");
        page.addView(new Ui.Chips(this, new String[]{"Senha do Shizuku", "Reativar agora"}, -1, i -> {
            if (i == 0) askToken();
            else reactivate();
        }), lp(-1, -2, dp(10)));
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            page.addView(new Ui.Chips(this, new String[]{"Pôr atalho nas notificações"}, -1, i -> addTile()),
                    lp(-1, -2, dp(10)));
        } else {
            page.addView(Ui.label(this, "Atalho: edite o painel de notificações e arraste Reativar Shizuku."),
                    lp(-1, -2, dp(10)));
        }
        page.addView(new Ui.Chips(this, new String[]{"Ver o tutorial", "Ver novidades"}, -1, i -> {
            if (i == 1) {
                news();
                return;
            }
            step = 0;
            build();
        }), lp(-1, -2, dp(14)));
        page.addView(Ui.button(this, "RESTAURAR TUDO", v -> restore()));
        page.addView(shizukuLine());
        TextView credits = Ui.label(this, "Nexora " + BuildConfig.VERSION_NAME + "\ncriado por neh\nKauan Natan");
        credits.setPadding(0, dp(26), 0, 0);
        page.addView(credits);
    }

    private void appearance(LinearLayout box) {
        box.addView(Ui.text(this, "Papel de parede", 15, Ui.TEXT, 500, 0), lp(-1, -2, dp(10)));
        box.addView(new Ui.Chips(this, new String[]{"Escolher da galeria", "Remover"},
                Wall.custom(this) ? 0 : 1, i -> {
            if (i == 0) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK);
            } else {
                Wall.remove(this);
                rebuildHere();
            }
        }), lp(-1, -2, dp(10)));

        box.addView(Ui.text(this, "Cor do tema", 15, Ui.TEXT, 500, 0), lp(-1, -2, dp(18)));
        int chosen = tweaks.prefs.getInt("theme", 0);
        LinearLayout colors = new LinearLayout(this);
        for (int i = 0; i < Theme.NAMES.length; i++) {
            final int index = i;
            TextView dot = Ui.text(this, i == 0 ? "A" : "", 13, Ui.TEXT, 800, 0);
            dot.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(i == 0 ? Ui.MAIN : Theme.swatch(i));
            circle.setStroke(dp(i == chosen ? 3 : 1), i == chosen ? Color.WHITE : 0x55FFFFFF);
            dot.setBackground(circle);
            dot.setContentDescription(Theme.NAMES[i]);
            dot.setOnClickListener(v -> {
                tweaks.prefs.edit().putInt("theme", index).apply();
                rebuildHere();
            });
            FrameLayout cell = new FrameLayout(this);
            cell.addView(dot, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
            colors.addView(cell, new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        box.addView(colors, lp(-1, -2, dp(8)));
        TextView note = Ui.label(this, chosen == 0 ? "Automático: segue a cor do papel de parede" : Theme.NAMES[chosen]);
        box.addView(note, lp(-1, -2, dp(4)));

        box.addView(Ui.text(this, "Vidro", 15, Ui.TEXT, 500, 0), lp(-1, -2, dp(18)));
        box.addView(new Ui.Chips(this, new String[]{"Cristal", "Suave", "Fosco"},
                tweaks.prefs.getInt("frost", 1), i -> {
            tweaks.prefs.edit().putInt("frost", i).apply();
            rebuildHere();
        }), lp(-1, -2, dp(10)));
        box.addView(new View(this), lp(-1, dp(10), 0));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        job(() -> Wall.save(this, uri), ok -> {
            if (ok) {
                // Foto nova volta para a cor automática.
                tweaks.prefs.edit().putInt("theme", 0).apply();
                build();
            } else {
                toast("Não consegui abrir essa imagem.");
            }
        });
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

    boolean ready() {
        if (Shell.allowed()) return true;
        askShizuku();
        return false;
    }

    private void restore() {
        if (!ready()) return;
        stopService(new Intent(this, MeterService.class));
        Boost boost = new Boost(this);
        // O modo volta primeiro; depois o padrão original.
        job(() -> boost.restore() & tweaks.restoreAll(), ok -> {
            if (ok) {
                toast("Padrão restaurado.");
                build();
            } else {
                alert("Algo não foi restaurado", tweaks.report());
            }
        });
    }

    /** Roda o trabalho fora da interface, um de cada vez. */
    void job(Supplier<Boolean> work, Consumer<Boolean> done) {
        if (busy) {
            toast("Ainda aplicando, espere um pouco.");
            return;
        }
        busy = true;
        tweaks.clearReport();
        toast("Um instante…");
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

    private void launchGame(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) alert("Jogo não encontrado", "Não achei esse jogo instalado.");
        else startActivity(i);
    }

    void alert(String title, String message) {
        if (!isFinishing()) {
            new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK", null).show();
        }
    }

    void toast(String message) {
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

    Display display() {
        return getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
    }

    private static String gb(long bytes) {
        return String.format(new Locale("pt", "BR"), "%.1f GB", bytes / 1e9);
    }
}
