package com.neh.nexora;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Laboratório da Luli: joga o mesmo jogo em vários ajustes e compara o que foi medido. */
final class Lab {
    private static final int RESOLUTION = 0, CAP = 1, FIXED = 2, LONG = 3;
    private static final int KEEP = -1;
    private static final int MIN_SECONDS = 120, LONG_SECONDS = 540;

    private static final class Test {
        final int group, scale, fps;
        /** O nome também identifica as partidas gravadas deste teste. */
        final String name;
        final Boolean fixed;
        final boolean extreme;

        Test(int group, String name, int scale, int fps, Boolean fixed, boolean extreme) {
            this.group = group;
            this.name = name;
            this.scale = scale;
            this.fps = fps;
            this.fixed = fixed;
            this.extreme = extreme;
        }
    }

    private static final Test[] TESTS = {
            new Test(RESOLUTION, "Interna 50%", 50, 0, null, false),
            new Test(RESOLUTION, "Interna 70%", 70, 0, null, false),
            new Test(RESOLUTION, "Interna 85%", 85, 0, null, false),
            new Test(RESOLUTION, "70% + Modo Extremo", 70, 0, null, true),
            new Test(CAP, "30 FPS", KEEP, 30, null, false),
            new Test(CAP, "45 FPS", KEEP, 45, null, false),
            new Test(CAP, "60 FPS", KEEP, 60, null, false),
            new Test(FIXED, "Performance fixa desligada", KEEP, KEEP, false, false),
            new Test(FIXED, "Performance fixa ligada", KEEP, KEEP, true, false),
            new Test(LONG, "10 minutos", KEEP, KEEP, null, false)};

    private static final String[] TITLES = {"RESOLUÇÃO", "LIMITE DE FPS", "PERFORMANCE FIXA", "AGUENTA 10 MINUTOS?"};
    private static final String[] HELP = {
            "Qual resolução interna vale mais a pena.",
            "Qual limite o celular sustenta. Deixe o FPS dentro do jogo em 60 ou mais.",
            "Se ligar ajuda ou só esquenta.",
            "Joga com o ajuste atual por 10 minutos ou mais. A Luli compara o começo com o fim."};

    private final MainActivity a;

    Lab(MainActivity activity) {
        a = activity;
    }

    void screen(LinearLayout page, String pkg) {
        boolean fortnite = pkg.equals(Tweaks.FORTNITE);
        releaseFixed();
        a.title(page, "Laboratório", "DA LULI · "
                + (fortnite ? "Fortnite" : Games.name(a, pkg)).toUpperCase(Locale.ROOT));
        new Modes(a).banner(page);
        LinearLayout intro = a.card(page);
        intro.addView(Ui.text(a, "Jogue uma partida em cada teste, parecida e com pelo menos 2 minutos, e volte "
                        + "ao Nexora. Dentro do mesmo grupo, não mude outros ajustes entre um teste e outro.\n\n"
                        + "Precisa do Shizuku ligado. Nos testes a depuração não é desligada.",
                13, Ui.TEXT, 500, 0), MainActivity.lp(-1, -2, a.dp(12)));
        intro.addView(new View(a), MainActivity.lp(-1, a.dp(10), 0));

        Session[] results = new Session[TESTS.length];
        for (int i = 0; i < TESTS.length; i++) results[i] = result(pkg, i);

        for (int group = RESOLUTION; group <= LONG; group++) {
            // Performance fixa é um ajuste do perfil do Fortnite.
            if (group == FIXED && !fortnite) continue;
            a.section(page, TITLES[group]);
            TextView help = Ui.label(a, HELP[group]);
            page.addView(help, MainActivity.lp(-1, -2, a.dp(6)));
            int winner = group == LONG ? -1 : winner(group, results);
            for (int i = 0; i < TESTS.length; i++) {
                if (TESTS[i].group == group) card(page, pkg, i, results[i], i == winner);
            }
            verdict(page, pkg, group, winner, results);
        }

        TextView clear = Ui.label(a, "APAGAR RESULTADOS");
        clear.setPadding(0, a.dp(24), 0, a.dp(6));
        clear.setOnClickListener(v -> {
            a.tweaks.prefs.edit().putLong("lab_since:" + pkg, System.currentTimeMillis()).apply();
            a.rebuildHere();
        });
        page.addView(clear);
        TextView back = Ui.label(a, "VOLTAR");
        back.setPadding(0, a.dp(14), 0, a.dp(6));
        back.setOnClickListener(v -> a.openLab(null));
        page.addView(back);
    }

    private void card(LinearLayout page, String pkg, int index, Session s, boolean won) {
        LinearLayout box = a.card(page);
        box.addView(Ui.text(a, (won ? "★ " : "") + TESTS[index].name, 16, won ? Ui.LIGHT : Ui.TEXT, 700, 0),
                MainActivity.lp(-1, -2, a.dp(10)));
        String info = "Ainda não testado.";
        if (s != null) {
            info = (s.fps > 0 ? Math.round(s.fps) + " FPS · estabilidade " + Math.round(ResultCard.steady(s)) + "% · "
                    : "") + Math.round(s.maxTemp) + "° · " + s.duration();
            if (s.seconds < minimum(index)) info += "\nCurto demais: não entra na comparação.";
            else if (s.fps <= 0) info += "\nSem FPS medido: não entra na comparação.";
        }
        box.addView(Ui.text(a, info, 13, Ui.MUTED, 500, 0), MainActivity.lp(-1, -2, a.dp(4)));
        box.addView(new Ui.Chips(a, new String[]{s == null ? "Testar" : "Testar de novo"}, -1,
                x -> start(pkg, index)), MainActivity.lp(-1, -2, a.dp(10)));
        box.addView(new View(a), MainActivity.lp(-1, a.dp(8), 0));
    }

    private void verdict(LinearLayout page, String pkg, int group, int winner, Session[] results) {
        String text = null;
        if (group == LONG) {
            for (int i = 0; i < TESTS.length; i++) if (TESTS[i].group == LONG) text = endurance(results[i]);
        } else if (winner >= 0) {
            text = "Ganhou: " + TESTS[winner].name + ".";
            if (group == RESOLUTION) {
                for (int i = 0; i < TESTS.length; i++) {
                    if (TESTS[i].extreme && results[i] != null && winner != i) {
                        text += " O Modo Extremo não compensou aqui.";
                    }
                }
            }
        } else if (group == CAP && valid(group, results) >= 2) {
            text = "Nenhum limite se sustentou. Fique no 30 FPS e teste uma resolução menor.";
        }
        if (text != null) {
            page.addView(Ui.text(a, text, 14, Ui.TEXT, 600, 0), MainActivity.lp(-1, -2, a.dp(12)));
        }
        if (winner >= 0) page.addView(Ui.button(a, "USAR O VENCEDOR", v -> use(pkg, winner)));
    }

    /** Compara o primeiro terço com o último, que é onde o calor aparece. */
    private static String endurance(Session s) {
        if (s == null || s.seconds < LONG_SECONDS || s.series.size() < 60) return null;
        int third = s.series.size() / 3;
        double first = average(s.series.subList(0, third));
        double last = average(s.series.subList(s.series.size() - third, s.series.size()));
        if (first <= 0) return null;
        String numbers = Math.round(first) + " FPS no começo, " + Math.round(last) + " no fim, máximo de "
                + Math.round(s.maxTemp) + "°.";
        return last < first * .85 ? "Desabou: " + numbers + " Tente limite de 30 FPS ou resolução menor."
                : "Segurou: " + numbers;
    }

    private static double average(List<Integer> values) {
        double sum = 0;
        for (int v : values) sum += v;
        return values.isEmpty() ? 0 : sum / values.size();
    }

    private static int minimum(int i) {
        return TESTS[i].group == LONG ? LONG_SECONDS : MIN_SECONDS;
    }

    /** A partida válida mais recente do teste; se não houver, a mais recente curta. */
    private Session result(String pkg, int i) {
        long since = a.tweaks.prefs.getLong("lab_since:" + pkg, 0);
        List<Session> past = Session.list(a, pkg);
        Session latest = null;
        for (Session s : past) {
            if (s.start < since || !s.profile.equals("Lab · " + TESTS[i].name)) continue;
            if (s.seconds >= minimum(i) && s.fps > 0) return s;
            if (latest == null) latest = s;
        }
        return latest;
    }

    private static boolean counts(Session s) {
        return s != null && s.seconds >= MIN_SECONDS && s.fps > 0;
    }

    private static int valid(int group, Session[] results) {
        int n = 0;
        for (int i = 0; i < TESTS.length; i++) if (TESTS[i].group == group && counts(results[i])) n++;
        return n;
    }

    private static int winner(int group, Session[] results) {
        if (valid(group, results) < 2) return -1;
        if (group == CAP) {
            // O maior limite que o celular sustentou: chegou perto dele, sem oscilar nem ferver.
            int best = -1;
            for (int i = 0; i < TESTS.length; i++) {
                Session s = results[i];
                if (TESTS[i].group == CAP && counts(s) && s.fps >= TESTS[i].fps * .85
                        && ResultCard.steady(s) >= 80 && s.maxTemp < 42) best = i;
            }
            return best;
        }
        double[] score = new double[results.length];
        double best = 0;
        for (int i = 0; i < results.length; i++) {
            Session s = results[i];
            if (TESTS[i].group != group || !counts(s)) continue;
            double heat = s.maxTemp >= 42 ? .9 : s.maxTemp >= 40 ? .95 : 1;
            score[i] = s.fps * (.5 + ResultCard.steady(s) / 200) * heat;
            best = Math.max(best, score[i]);
        }
        // Diferença de até 3% é empate: ganha a imagem mais nítida, ou a performance fixa desligada.
        int[] preference = group == RESOLUTION ? new int[]{2, 1, 0, 3} : new int[]{7, 8};
        for (int i : preference) if (score[i] > 0 && score[i] >= best * .97) return i;
        return -1;
    }

    private int current(String pkg, String key, int fallback) {
        return a.tweaks.prefs.getInt(pkg.equals(Tweaks.FORTNITE) ? key : "g:" + pkg + ":" + key, fallback);
    }

    /** Depois de um teste de performance fixa, volta ao que estava antes. */
    private void releaseFixed() {
        if (!a.tweaks.prefs.contains("lab_fixed_back") || !Shell.allowed()) return;
        boolean back = a.tweaks.prefs.getBoolean("lab_fixed_back", false);
        a.tweaks.prefs.edit().remove("lab_fixed_back").apply();
        new Thread(() -> new Tweaks(a.getApplicationContext()).fixedPerformance(back)).start();
    }

    private void start(String pkg, int i) {
        if (!a.ready()) return;
        Test t = TESTS[i];
        boolean fortnite = pkg.equals(Tweaks.FORTNITE);
        int scale = t.scale == KEEP ? current(pkg, "scale", 100) : t.scale;
        int fps = t.fps == KEEP ? current(pkg, "fps", 0) : t.fps;
        boolean[] extreme = new boolean[6];
        for (int k = 0; k < extreme.length; k++) extreme[k] = a.tweaks.prefs.getBoolean("extreme_" + k, k != 5);
        a.checkup(() -> a.job(() -> {
            Boost boost = new Boost(a);
            boolean ok;
            if (t.extreme) {
                ok = Boost.EXTREME.equals(boost.active()) || boost.extreme(extreme);
            } else {
                // Os outros testes não podem levar vantagem de um modo ligado.
                ok = boost.restore();
            }
            ok &= fortnite ? a.tweaks.applyGame(scale, fps, false) : a.tweaks.applyProfile(pkg, scale, fps, false);
            if (t.fixed != null) {
                if (!a.tweaks.prefs.contains("lab_fixed_back")) {
                    a.tweaks.prefs.edit().putBoolean("lab_fixed_back",
                            a.tweaks.prefs.getBoolean("fixed_on", false)).apply();
                }
                ok &= a.tweaks.fixedPerformance(t.fixed);
            }
            a.tweaks.allowOverlay(a.getPackageName());
            return ok;
        }, ok -> {
            if (!ok) {
                String report = a.tweaks.report();
                a.alert("Não deu para preparar o teste", report.contains("not of game type")
                        ? "O Android não reconhece este app como jogo, então não dá para mudar os ajustes dele."
                        : report.isEmpty() ? "Não consegui ligar ou desfazer um modo." : report);
                a.rebuildHere();
                return;
            }
            a.startSession(pkg, "Lab · " + t.name, fps, false, true, true, true);
        }));
    }

    private void use(String pkg, int i) {
        Test t = TESTS[i];
        boolean fortnite = pkg.equals(Tweaks.FORTNITE);
        String prefix = fortnite ? "" : "g:" + pkg + ":";
        SharedPreferences.Editor e = a.tweaks.prefs.edit();
        if (fortnite) e.putString("preset", "custom").putBoolean("android_mode", false);
        else e.putBoolean(prefix + "perf", false);
        if (t.scale != KEEP) e.putInt(prefix + "scale", t.scale);
        if (t.group == CAP) e.putInt(prefix + "fps", t.fps);
        if (t.fixed != null) e.putBoolean("fixed", t.fixed);
        e.apply();
        a.alert("Pronto", t.name + " salvo no perfil." + (t.extreme ? " Ligue o Modo Extremo antes de jogar." : ""));
    }
}
