package com.neh.nexora;

import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.content.res.ColorStateList;
import android.widget.SeekBar;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Telas da biblioteca de jogos, do perfil de cada jogo e do histórico. */
final class GamingScreens {
    private static final int[] SCALES = {50, 55, 60, 65, 70, 75, 80, 85, 90, 100};
    private static final int[] FPS = {0, 30, 45, 60, 90, 120};

    private final MainActivity a;

    GamingScreens(MainActivity a) {
        this.a = a;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, int top) {
        return MainActivity.lp(w, h, top);
    }

    private void text(LinearLayout box, String s, float size, int color, int weight, int top) {
        box.addView(Ui.text(a, s, size, color, weight, 0), lp(-1, -2, a.dp(top)));
    }

    private void link(LinearLayout page, String name, Runnable click) {
        TextView t = Ui.label(a, name);
        t.setPadding(0, a.dp(18), 0, a.dp(8));
        t.setOnClickListener(v -> click.run());
        page.addView(t);
    }

    // ------------------------------------------------------------ Biblioteca

    void library(LinearLayout page) {
        a.title(page, "Jogos", "NEXORA GAMING");
        List<Games.Game> games = Games.list(a, true);
        if (games.isEmpty()) {
            LinearLayout box = a.card(page);
            text(box, "Nenhum jogo encontrado. Use \"Adicionar app\" abaixo.", 13, Ui.MUTED, 500, 12);
        }
        for (Games.Game g : games) {
            LinearLayout box = a.card(page);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, a.dp(8), 0, a.dp(6));
            ImageView icon = new ImageView(a);
            icon.setImageDrawable(g.icon);
            row.addView(icon, new LinearLayout.LayoutParams(a.dp(46), a.dp(46)));
            LinearLayout names = new LinearLayout(a);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(Ui.text(a, g.name, 15, Ui.TEXT, 700, 0));
            List<Session> past = Session.list(a, g.pkg);
            names.addView(Ui.text(a, past.isEmpty() ? "Sem partidas gravadas" : past.get(0).headline(),
                    12, Ui.MUTED, 500, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.leftMargin = a.dp(12);
            row.addView(names, p);
            TextView play = Ui.text(a, "▶", 16, Ui.TEXT, 700, 0);
            play.setGravity(Gravity.CENTER);
            play.setContentDescription("Jogar " + g.name);
            play.setOnClickListener(v -> play(g.pkg));
            row.addView(play, new LinearLayout.LayoutParams(a.dp(44), a.dp(44)));
            box.addView(row);
            box.setOnClickListener(v -> a.openGame(g.pkg));
        }
        link(page, "+ ADICIONAR APP", this::addApp);
        link(page, "DIAGNÓSTICO DO APARELHO", this::diagnose);
        link(page, "PROCESSOS QUE MAIS USAM MEMÓRIA", this::processes);
    }

    private void addApp() {
        List<Games.Game> others = Games.list(a, false);
        String[] names = new String[others.size()];
        for (int i = 0; i < names.length; i++) names[i] = others.get(i).name;
        new AlertDialog.Builder(a).setTitle("Adicionar à biblioteca").setItems(names, (d, i) -> {
            Games.set(a, others.get(i).pkg, true);
            a.rebuildHere();
        }).show();
    }

    // ------------------------------------------------------------ Perfil do jogo

    private String key(String pkg, String name) {
        return "g:" + pkg + ":" + name;
    }

    void detail(LinearLayout page, String pkg) {
        boolean fortnite = pkg.equals(Tweaks.FORTNITE);
        a.title(page, Games.name(a, pkg), fortnite ? "DESEMPENHO E HISTÓRICO" : "PERFIL DO JOGO");
        SharedPreferences p = a.tweaks.prefs;
        page.addView(Ui.button(a, "JOGAR", v -> {
            if (fortnite) a.applyAll();
            else play(pkg);
        }));

        if (fortnite) {
            TextView note = Ui.label(a, "O perfil do Fortnite é o da aba Fortnite.");
            note.setPadding(0, a.dp(10), 0, 0);
            page.addView(note);
        } else {
            LinearLayout box = a.card(page);
            a.option(box, "Resolução interna", key(pkg, "scale"), SCALES, 100, v -> v + "%", () -> {});
            a.option(box, "Limite de FPS", key(pkg, "fps"), FPS, 0, v -> v == 0 ? "Livre" : String.valueOf(v), () -> {});
            a.toggle(box, "Modo performance do Android", "Substitui os dois ajustes acima", key(pkg, "perf"), on -> {});
            a.toggle(box, "Taxa de atualização máxima", "Fica ligada até restaurar. Gasta mais bateria", key(pkg, "hz"), on -> {});
            a.toggle(box, "Não perturbe durante a sessão", "Volta ao normal quando a sessão acaba", key(pkg, "dnd"),
                    on -> { if (on) askDnd(); });
            a.toggle(box, "Limpar RAM antes de abrir", "Precisa do Shizuku", key(pkg, "clean"), on -> {});
            if (!p.contains(key(pkg, "record"))) p.edit().putBoolean(key(pkg, "record"), true).apply();
            a.toggle(box, "Gravar a sessão", "Para comparar depois", key(pkg, "record"), on -> {});
            a.toggle(box, "Monitor flutuante", "Personalize em Ajustes", key(pkg, "hud"), on -> {});
            TextView mode = Ui.label(a, Shell.allowed() ? "Shizuku conectado: ajustes e FPS disponíveis"
                    : "Sem Shizuku: só Não perturbe, monitor e sessão. Sem FPS.");
            mode.setPadding(0, a.dp(10), 0, 0);
            page.addView(mode);
        }

        if (!fortnite) link(page, "LABORATÓRIO DA LULI", () -> a.openLab(pkg));
        history(page, pkg);
        if (!fortnite) {
            link(page, "VER RELATÓRIO", () -> a.alert("Relatório", a.tweaks.report().isEmpty()
                    ? "Nada foi aplicado desde que o app abriu." : a.tweaks.report()));
            link(page, "REMOVER DA BIBLIOTECA", () -> {
                Games.set(a, pkg, false);
                a.openGame(null);
            });
        }
        link(page, "VOLTAR", () -> a.openGame(null));
    }

    /** Aplica o perfil do jogo, abre e começa a sessão. */
    private void play(String pkg) {
        if (pkg.equals(Tweaks.FORTNITE)) {
            a.applyAll();
            return;
        }
        a.checkup(() -> open(pkg));
    }

    private void open(String pkg) {
        SharedPreferences p = a.tweaks.prefs;
        int scale = p.getInt(key(pkg, "scale"), 100), fps = p.getInt(key(pkg, "fps"), 0);
        boolean perf = p.getBoolean(key(pkg, "perf"), false), hz = p.getBoolean(key(pkg, "hz"), false);
        boolean clean = p.getBoolean(key(pkg, "clean"), false);
        boolean wantsShell = scale < 100 || fps > 0 || perf || hz || clean;
        boolean hud = p.getBoolean(key(pkg, "hud"), false);
        String custom = "interna " + scale + "% · " + (fps == 0 ? "FPS livre" : fps + " FPS");
        Runnable open = () -> {
            boolean android = perf && !a.tweaks.performanceRefused;
            String profile = !Shell.allowed() ? "sem ajustes" : android ? "Performance do Android" : custom;
            a.startSession(pkg, profile, Shell.allowed() && !android ? fps : 0, p.getBoolean(key(pkg, "dnd"), false),
                    hud, p.getBoolean(key(pkg, "record"), true), true);
        };
        if (!Shell.allowed()) {
            if (wantsShell) a.toast("Sem Shizuku: abrindo sem os ajustes do sistema.");
            open.run();
            return;
        }
        float max = a.maxHz();
        boolean[] ok = {true};
        a.job(() -> {
            ok[0] = a.tweaks.applyProfile(pkg, scale, fps, perf);
            if (hz) ok[0] &= a.tweaks.maxRefresh(true, max);
            if (clean) a.tweaks.cleanRam();
            if (hud) a.tweaks.allowOverlay(a.getPackageName());
            return true;
        }, done -> {
            if (!ok[0]) a.toast("Parte do perfil foi recusada. Veja o relatório no perfil do jogo.");
            else if (a.tweaks.performanceRefused) {
                a.toast("Este jogo não aceita o modo performance. Usei os ajustes personalizados.");
            }
            open.run();
        });
    }

    private void askDnd() {
        if (a.getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted()) return;
        if (Shell.allowed()) {
            a.job(() -> Shell.run("cmd notification allow_dnd " + a.getPackageName()).ok(), ok -> {});
        } else {
            a.toast("Permita o Nexora controlar o Não perturbe.");
            a.startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
    }

    // ------------------------------------------------------------ Histórico

    private void history(LinearLayout page, String pkg) {
        List<Session> past = Session.list(a, pkg);
        a.section(page, "RECOMENDAÇÕES");
        LinearLayout tips = a.card(page);
        for (String t : Advisor.tips(past.isEmpty() ? null : past.get(0))) text(tips, "• " + t, 13, Ui.TEXT, 500, 8);
        if (pkg.equals(Tweaks.FORTNITE)) text(tips, Advisor.FORTNITE_GRAPHICS, 12, Ui.MUTED, 500, 12);

        a.section(page, "PARTIDAS");
        LinearLayout box = a.card(page);
        if (past.isEmpty()) text(box, "Nenhuma partida gravada ainda (mínimo de 20 segundos).", 13, Ui.MUTED, 500, 10);
        for (int i = 0; i < Math.min(8, past.size()); i++) {
            Session s = past.get(i);
            TextView row = Ui.text(a, s.headline() + "\n" + s.profile, 13, Ui.TEXT, 500, 0);
            row.setPadding(0, a.dp(12), 0, a.dp(12));
            row.setOnClickListener(v -> show(s));
            box.addView(row);
            box.addView(Ui.line(a));
        }
        if (past.size() >= 2) link(page, "COMPARAR DUAS PARTIDAS", () -> pickTwo(past));
    }

    private static String num(double v, int digits) {
        return v > 0 ? String.format(new Locale("pt", "BR"), "%." + digits + "f", v) : "–";
    }

    private void show(Session s) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(22), a.dp(8), a.dp(22), a.dp(8));
        String source = FpsEngine.REAL.equals(s.method) ? "medido quadro a quadro"
                : FpsEngine.ESTIMATED.equals(s.method) ? "estimado pelo sistema" : "não disponível";
        String info = "FPS médio: " + num(s.fps, 1) + " (" + source + ")";
        if (s.frames > 0) {
            info += "\nTempo de quadro P50 / P90 / P99: " + num(s.p50, 1) + " / " + num(s.p90, 1) + " / "
                    + num(s.p99, 1) + " ms"
                    + "\n1% mais lento: " + num(s.low1(), 0) + " FPS"
                    + "\nEstabilidade: " + num(s.stability, 0) + "% · engasgos: " + s.stutters;
        }
        info += "\nTemperatura máxima: " + num(s.maxTemp, 1) + " °C · térmico " + Monitor.thermalName(s.maxThermal)
                + "\nMenor RAM livre: " + (s.minRamMb < 0 ? "–" : s.minRamMb + " MB")
                + "\nDuração: " + s.duration() + "\nPerfil: " + s.profile;
        if (s.batteryUsed() != null) info += "\nBateria gasta: " + s.batteryUsed();
        else if (s.charged) info += "\nBateria gasta: não medida (estava carregando)";
        if (s.ping > 0) info += "\nPing médio da internet: " + s.ping + " ms";
        if (s.dropsHeat + s.dropsRam + s.dropsOther > 0) {
            info += "\n\nSegundos com queda de FPS:\n• junto com aquecimento: " + s.dropsHeat
                    + "\n• junto com pouca RAM: " + s.dropsRam + "\n• sem causa identificada: " + s.dropsOther;
        }
        box.addView(Ui.text(a, info, 13, Ui.TEXT, 500, 0));
        if (s.series.size() > 1) box.addView(new FpsGraph(a, s.series), lp(-1, a.dp(110), a.dp(14)));
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.addView(box);
        new AlertDialog.Builder(a).setTitle(s.when()).setView(scroll)
                .setPositiveButton("Cartão da Luli", (d, w) -> ResultCard.show(a, s))
                .setNegativeButton("OK", null)
                .setNeutralButton("Apagar", (d, w) -> {
                    if (s.file != null && s.file.delete()) a.rebuildHere();
                }).show();
    }

    private void pickTwo(List<Session> past) {
        int n = Math.min(8, past.size());
        String[] names = new String[n];
        boolean[] checked = new boolean[n];
        for (int i = 0; i < n; i++) names[i] = past.get(i).headline();
        new AlertDialog.Builder(a).setTitle("Marque duas partidas")
                .setMultiChoiceItems(names, checked, (d, i, on) -> checked[i] = on)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Comparar", (d, w) -> {
                    List<Session> two = new ArrayList<>();
                    for (int i = 0; i < n; i++) if (checked[i]) two.add(past.get(i));
                    if (two.size() == 2) compare(two.get(1), two.get(0));
                    else a.toast("Marque exatamente duas.");
                }).show();
    }

    private static String change(String name, double before, double after, int digits, String unit) {
        if (before <= 0 || after <= 0) return name + ": sem dado nas duas\n";
        return String.format(new Locale("pt", "BR"), "%s: %." + digits + "f → %." + digits + "f%s (%+." + digits + "f)\n",
                name, before, after, unit, after - before);
    }

    /** before = a mais antiga. */
    private void compare(Session before, Session after) {
        String text = "Antes: " + before.when() + " · " + before.profile + "\nDepois: " + after.when() + " · "
                + after.profile + "\n\n"
                + change("FPS médio", before.fps, after.fps, 1, "")
                + change("1% mais lento", before.low1(), after.low1(), 0, " FPS")
                + change("Quadro P90", before.p90, after.p90, 1, " ms")
                + change("Estabilidade", before.stability, after.stability, 0, "%")
                + change("Temp. máxima", before.maxTemp, after.maxTemp, 1, " °C");
        if (before.seconds < 180 || after.seconds < 180) {
            text += "\nAtenção: uma das partidas tem menos de 3 minutos. A diferença pode ser acaso.";
        }
        text += "\nMapa, modo de jogo e temperatura inicial também mudam o resultado. Repita antes de concluir.";
        a.alert("Comparação", text);
    }

    // ------------------------------------------------------------ Ferramentas

    private void diagnose() {
        Monitor m = new Monitor(a);
        StringBuilder out = new StringBuilder();
        a.job(() -> {
            m.cpuUsage();
            android.os.SystemClock.sleep(700);
            int cpu = m.cpuUsage(), mhz = Monitor.cpuMhz();
            android.app.ActivityManager.MemoryInfo ram = m.memory();
            out.append(String.format(new Locale("pt", "BR"), "RAM livre: %.1f de %.1f GB%s\n", ram.availMem / 1e9,
                    ram.totalMem / 1e9, ram.lowMemory ? " (baixa)" : ""));
            out.append("Uso de CPU: ").append(cpu < 0 ? "precisa do Shizuku" : cpu + "%").append('\n');
            out.append("Núcleo mais rápido: ").append(mhz < 0 ? "não informado" : mhz + " MHz").append('\n');
            out.append("Bateria: ").append(String.format(new Locale("pt", "BR"), "%.1f", m.batteryTemp())).append(" °C\n");
            out.append("Estado térmico: ").append(Monitor.thermalName(m.thermalStatus())).append('\n');
            float h = m.headroom();
            if (h >= 0) out.append(String.format(new Locale("pt", "BR"), "Próximo do limite térmico: %.0f%%\n", h * 100));
            out.append("Tela: ").append(Math.round(a.display().getRefreshRate())).append(" Hz (não é o FPS do jogo)\n");
            String sensors = Monitor.sensors();
            if (!sensors.isEmpty()) out.append("\nSensores:\n").append(sensors);
            return true;
        }, ok -> a.alert("Diagnóstico", out.toString().trim()));
    }

    private void processes() {
        if (!Shell.allowed()) {
            new AlertDialog.Builder(a).setTitle("Precisa do Shizuku")
                    .setMessage("Sem ele o Android não deixa um app ver o consumo dos outros.")
                    .setPositiveButton("Abrir apps do sistema", (d, w) ->
                            a.startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS)))
                    .setNegativeButton("Fechar", null).show();
            return;
        }
        List<String> names = new ArrayList<>(), packages = new ArrayList<>();
        a.job(() -> {
            for (Games.Memory m : Games.memory()) {
                if (packages.size() >= 10) break;
                if (m.pkg.equals(a.getPackageName()) || m.pkg.startsWith("moe.shizuku")) continue;
                packages.add(m.pkg);
                names.add(Games.name(a, m.pkg) + " · " + m.mb + " MB");
            }
            return !packages.isEmpty();
        }, ok -> {
            if (!ok) {
                a.alert("Processos", "Nenhum app seu apareceu usando memória de forma relevante.");
                return;
            }
            new AlertDialog.Builder(a).setTitle("Toque para fechar um app")
                    .setItems(names.toArray(new String[0]), (d, i) -> new AlertDialog.Builder(a)
                            .setTitle("Fechar " + names.get(i) + "?")
                            .setMessage("Alarmes e avisos dele param até abrir de novo.")
                            .setPositiveButton("Fechar", (x, y) -> a.job(
                                    () -> Shell.run("am force-stop " + packages.get(i)).ok(),
                                    done -> a.toast(done ? "App fechado." : "O celular recusou.")))
                            .setNegativeButton("Cancelar", null).show())
                    .setNegativeButton("Voltar", null).show();
        });
    }

    // ------------------------------------------------------------ Monitor (Ajustes)

    void hudSettings(LinearLayout page) {
        a.section(page, "MONITOR FLUTUANTE");
        LinearLayout box = a.card(page);
        for (String[] item : new String[][]{{"hud_fps", "FPS"}, {"hud_temp", "Temperatura da bateria"},
                {"hud_ping", "Ping da internet"}, {"hud_ft", "Tempo de quadro"}, {"hud_ram", "RAM livre"}}) {
            if (!a.tweaks.prefs.contains(item[0])) {
                a.tweaks.prefs.edit().putBoolean(item[0], !item[0].equals("hud_ft") && !item[0].equals("hud_ram")).apply();
            }
            a.toggle(box, item[1], null, item[0], on -> {});
        }
        if (!a.tweaks.prefs.contains("hud_menu")) a.tweaks.prefs.edit().putBoolean("hud_menu", true).apply();
        if (!a.tweaks.prefs.contains("mascot")) a.tweaks.prefs.edit().putBoolean("mascot", true).apply();
        a.toggle(box, "Luli", "A mascote: FPS na testa e temperatura no peito. Desligada, volta o contador", "mascot",
                on -> {});
        a.toggle(box, "Luli animada no jogo", "Piscar e flutuar gasta um pouco mais", "mascot_anim", on -> {});
        a.toggle(box, "Menu ao tocar no monitor", "Memória, recomendações e atalhos", "hud_menu", on -> {});
        mascotSize(box);
        chips(box, "Tamanho do contador", new String[]{"Pequeno", "Médio", "Grande"}, "hud_size");
        chips(box, "Fundo", new String[]{"Claro", "Normal", "Sólido"}, "hud_alpha");
        box.addView(new View(a), lp(-1, a.dp(10), 0));
        link(page, "PERMITIR O MONITOR SOBRE OUTROS APPS", () -> a.startActivity(
                new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName()))));
    }

    /** De 28 a 260 dp de largura, com a Luli de exemplo no tamanho escolhido. */
    private void mascotSize(LinearLayout box) {
        int min = 28, max = 260;
        int chosen = Math.max(min, Math.min(max, a.tweaks.prefs.getInt("mascot_dp", 64)));
        text(box, "Tamanho da Luli", 15, Ui.TEXT, 500, 14);
        MascotView preview = new MascotView(a, a.dp(chosen));
        preview.set("60", "36°", 36, false);
        SeekBar bar = new SeekBar(a);
        bar.setMax(max - min);
        bar.setProgress(chosen - min);
        bar.setContentDescription("Tamanho da Luli");
        bar.setProgressTintList(ColorStateList.valueOf(Ui.MAIN));
        bar.setThumbTintList(ColorStateList.valueOf(Ui.MAIN));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                if (!fromUser) return;
                a.tweaks.prefs.edit().putInt("mascot_dp", min + value).apply();
                preview.resize(a.dp(min + value));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                a.toast("Vale a partir da próxima partida.");
            }
        });
        box.addView(bar, lp(-1, -2, a.dp(8)));
        LinearLayout.LayoutParams center = new LinearLayout.LayoutParams(-2, -2);
        center.gravity = Gravity.CENTER_HORIZONTAL;
        center.topMargin = a.dp(8);
        box.addView(preview, center);
    }

    private void chips(LinearLayout box, String name, String[] options, String key) {
        text(box, name, 15, Ui.TEXT, 500, 14);
        box.addView(new Ui.Chips(a, options, a.tweaks.prefs.getInt(key, 1),
                i -> a.tweaks.prefs.edit().putInt(key, i).apply()), lp(-1, -2, a.dp(8)));
    }
}
