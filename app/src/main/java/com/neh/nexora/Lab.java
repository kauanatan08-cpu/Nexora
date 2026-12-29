package com.neh.nexora;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Laboratório da Luli: joga o mesmo jogo em vários ajustes e compara o que foi medido. */
final class Lab {
    private static final String[] NAMES = {"Interna 50%", "Interna 70%", "Interna 85%", "70% + Modo Extremo"};
    private static final int[] SCALES = {50, 70, 85, 70};
    private static final int EXTREME = 3;
    /** Da preferida para a menos preferida quando dá empate: a imagem mais nítida ganha. */
    private static final int[] PREFERENCE = {2, 1, 0, 3};
    private static final int MIN_SECONDS = 120;

    private final MainActivity a;

    Lab(MainActivity activity) {
        a = activity;
    }

    void screen(LinearLayout page, String pkg) {
        a.title(page, "Laboratório", "DA LULI · " + (pkg.equals(Tweaks.FORTNITE) ? "Fortnite" : Games.name(a, pkg)).toUpperCase(Locale.ROOT));
        new Modes(a).banner(page);
        LinearLayout intro = a.card(page);
        intro.addView(Ui.text(a, "Jogue uma partida em cada teste, parecida e com pelo menos 2 minutos. Depois volte "
                        + "ao Nexora. A Luli compara FPS, estabilidade e calor e diz qual ganhou.\n\n"
                        + "Precisa do Shizuku ligado. Nos testes a depuração não é desligada.",
                13, Ui.TEXT, 500, 0), MainActivity.lp(-1, -2, a.dp(12)));
        intro.addView(new View(a), MainActivity.lp(-1, a.dp(10), 0));

        Session[] results = new Session[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) results[i] = result(pkg, i);
        int winner = winner(results);

        for (int i = 0; i < NAMES.length; i++) {
            final int index = i;
            LinearLayout box = a.card(page);
            box.addView(Ui.text(a, (i == winner ? "★ " : "") + NAMES[i], 17, i == winner ? Ui.LIGHT : Ui.TEXT, 700, 0),
                    MainActivity.lp(-1, -2, a.dp(10)));
            Session s = results[i];
            String info = "Ainda não testado.";
            if (s != null) {
                info = (s.fps > 0 ? Math.round(s.fps) + " FPS · estabilidade " + Math.round(ResultCard.steady(s)) + "% · "
                        : "") + Math.round(s.maxTemp) + "° · " + s.duration();
                if (s.seconds < MIN_SECONDS) info += "\nCurto demais: não entra na comparação.";
                else if (s.fps <= 0) info += "\nSem FPS medido: não entra na comparação.";
            }
            box.addView(Ui.text(a, info, 13, Ui.MUTED, 500, 0), MainActivity.lp(-1, -2, a.dp(4)));
            box.addView(new Ui.Chips(a, new String[]{s == null ? "Testar" : "Testar de novo"}, -1,
                    x -> start(pkg, index)), MainActivity.lp(-1, -2, a.dp(10)));
            box.addView(new View(a), MainActivity.lp(-1, a.dp(8), 0));
        }

        if (winner < 0) {
            TextView need = Ui.label(a, "Faça pelo menos 2 testes para sair um vencedor.");
            need.setPadding(0, a.dp(14), 0, 0);
            page.addView(need);
        } else {
            String verdict = "Ganhou: " + NAMES[winner] + ".";
            if (results[EXTREME] != null && winner != EXTREME) {
                verdict += " O Modo Extremo não compensou aqui: não precisa usar.";
            }
            TextView text = Ui.text(a, verdict + "\nUma partida varia da outra, repita se ficar na dúvida.",
                    14, Ui.TEXT, 600, 0);
            page.addView(text, MainActivity.lp(-1, -2, a.dp(18)));
            page.addView(Ui.button(a, "USAR O VENCEDOR", v -> use(pkg, winner)));
        }
        TextView clear = Ui.label(a, "APAGAR RESULTADOS");
        clear.setPadding(0, a.dp(20), 0, a.dp(6));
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

    /** A partida válida mais recente do teste; se não houver, a mais recente curta. */
    private Session result(String pkg, int i) {
        long since = a.tweaks.prefs.getLong("lab_since:" + pkg, 0);
        List<Session> past = Session.list(a, pkg);
        Session latest = null;
        for (Session s : past) {
            if (s.start < since || !s.profile.equals("Lab · " + NAMES[i])) continue;
            if (s.seconds >= MIN_SECONDS && s.fps > 0) return s;
            if (latest == null) latest = s;
        }
        return latest;
    }

    private static int winner(Session[] results) {
        double[] score = new double[results.length];
        double best = 0;
        int counted = 0;
        for (int i = 0; i < results.length; i++) {
            Session s = results[i];
            if (s == null || s.seconds < MIN_SECONDS || s.fps <= 0) continue;
            counted++;
            double heat = s.maxTemp >= 42 ? .9 : s.maxTemp >= 40 ? .95 : 1;
            score[i] = s.fps * (.5 + ResultCard.steady(s) / 200) * heat;
            best = Math.max(best, score[i]);
        }
        if (counted < 2) return -1;
        // Diferença de até 3% é empate.
        for (int i : PREFERENCE) if (score[i] >= best * .97) return i;
        return -1;
    }

    private void start(String pkg, int i) {
        if (!a.ready()) return;
        boolean fortnite = pkg.equals(Tweaks.FORTNITE);
        boolean[] extreme = new boolean[6];
        for (int k = 0; k < extreme.length; k++) extreme[k] = a.tweaks.prefs.getBoolean("extreme_" + k, k != 5);
        float max = a.maxHz();
        a.checkup(() -> a.job(() -> {
            Boost boost = new Boost(a);
            boolean ok;
            if (i == EXTREME) {
                ok = Boost.EXTREME.equals(boost.active()) || boost.extreme(extreme, max);
            } else {
                // Os outros testes não podem levar vantagem de um modo ligado.
                ok = boost.restore();
            }
            ok &= fortnite ? a.tweaks.applyGame(SCALES[i], 0, false)
                    : a.tweaks.applyProfile(pkg, SCALES[i], 0, false);
            a.tweaks.allowOverlay(a.getPackageName());
            return ok;
        }, ok -> {
            if (!ok) {
                String report = a.tweaks.report();
                a.alert("Não deu para preparar o teste", report.contains("not of game type")
                        ? "O Android não reconhece este app como jogo, então não dá para mudar a resolução interna dele."
                        : report.isEmpty() ? "Não consegui ligar ou desfazer um modo." : report);
                a.rebuildHere();
                return;
            }
            a.startSession(pkg, "Lab · " + NAMES[i], 0, false, true, true, true);
        }));
    }

    private void use(String pkg, int i) {
        SharedPreferences.Editor e = a.tweaks.prefs.edit();
        if (pkg.equals(Tweaks.FORTNITE)) {
            e.putInt("scale", SCALES[i]).putString("preset", "custom").putBoolean("android_mode", false);
        } else {
            e.putInt("g:" + pkg + ":scale", SCALES[i]).putBoolean("g:" + pkg + ":perf", false);
        }
        e.apply();
        a.alert("Pronto", "Resolução interna de " + SCALES[i] + "% salva no perfil."
                + (i == EXTREME ? " Ligue o Modo Extremo antes de jogar." : ""));
    }
}
