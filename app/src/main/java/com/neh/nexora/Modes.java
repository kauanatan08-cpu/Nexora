package com.neh.nexora;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Botões e avisos dos modos Competição e Extremo. */
final class Modes {
    private static final String[] ITEMS = {
            "Congelar os outros apps que você instalou",
            "Tela inteira em 480p",
            "Desligar localização, Bluetooth (fones caem), NFC e sincronização",
            "Desligar dados móveis, se estiver no Wi-Fi",
            "Apps de castigo: menos tempo em segundo plano",
            "Desativar o Google Play Services (login e compras podem falhar)"};
    private static final boolean[] DEFAULTS = {true, true, true, true, true, false};

    private final MainActivity a;

    Modes(MainActivity activity) {
        a = activity;
    }

    /** Cartão fixo enquanto houver algo para desfazer. */
    void banner(LinearLayout page) {
        Boost boost = new Boost(a);
        String mode = boost.active();
        if (mode.isEmpty()) return;
        LinearLayout box = a.card(page);
        TextView name = Ui.text(a, mode + " ligado", 18, Ui.TEXT, 700, 0);
        box.addView(name, MainActivity.lp(-1, -2, a.dp(10)));
        int n = boost.frozen();
        box.addView(Ui.text(a, (n > 0 ? n + " app(s) pausado(s), sem notificações. " : "")
                + "Toque abaixo quando terminar de jogar. Não desinstale o Nexora antes disso.",
                13, Ui.MUTED, 500, 0), MainActivity.lp(-1, -2, a.dp(4)));
        box.addView(Ui.button(a, n > 0 ? "DESCONGELAR E VOLTAR TUDO" : "VOLTAR TUDO", v -> restore()));
        box.addView(new android.view.View(a), MainActivity.lp(-1, a.dp(12), 0));
    }

    void restore() {
        if (!Shell.allowed()) {
            new AlertDialog.Builder(a).setTitle("Ligue o Shizuku")
                    .setMessage("Para desfazer, o Nexora precisa do Shizuku ligado.")
                    .setPositiveButton("Reativar", (d, w) -> a.reactivate())
                    .setNegativeButton("Fechar", null).show();
            return;
        }
        Boost boost = new Boost(a);
        a.job(boost::restore, ok -> {
            if (ok) a.toast("Tudo voltou ao normal.");
            else a.alert("Faltou desfazer algo", "Toque no botão de novo. Se continuar, reinicie o celular e tente outra vez.");
            a.rebuildHere();
        });
    }

    void section(LinearLayout page) {
        a.section(page, "MODOS");
        LinearLayout box = a.card(page);
        box.addView(Ui.text(a, "Competição pausa só os apps que você escolher. Extremo desliga quase tudo. "
                + "Os dois têm botão para voltar.", 13, Ui.MUTED, 500, 0), MainActivity.lp(-1, -2, a.dp(10)));
        TextView comp = Ui.button(a, "MODO COMPETIÇÃO", v -> competition());
        box.addView(comp);
        TextView extreme = Ui.button(a, "MODO EXTREMO", v -> extreme());
        android.graphics.drawable.GradientDrawable red = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF5A5A, 0xFFD6202A, 0xFF6E0712});
        red.setCornerRadius(a.dp(30));
        red.setStroke(a.dp(1), 0x66FFFFFF);
        extreme.setBackground(red);
        ((LinearLayout.LayoutParams) extreme.getLayoutParams()).topMargin = a.dp(12);
        box.addView(extreme);
        box.addView(new android.view.View(a), MainActivity.lp(-1, a.dp(12), 0));
    }

    private void competition() {
        if (!a.ready()) return;
        PackageManager pm = a.getPackageManager();
        Set<String> keep = new Boost(a).protectedApps();
        Map<String, String> apps = new LinkedHashMap<>();
        List<ResolveInfo> found = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        found.sort((x, y) -> x.loadLabel(pm).toString().compareToIgnoreCase(y.loadLabel(pm).toString()));
        for (ResolveInfo r : found) {
            android.content.pm.ApplicationInfo info = r.activityInfo.applicationInfo;
            // Só apps instalados por você.
            if ((info.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    || keep.contains(info.packageName)) continue;
            apps.put(info.packageName, r.loadLabel(pm).toString());
        }
        List<String> packages = new ArrayList<>(apps.keySet());
        Set<String> chosen = new HashSet<>(a.tweaks.prefs.getStringSet("comp_apps", new HashSet<>()));
        boolean[] marked = new boolean[packages.size()];
        for (int i = 0; i < marked.length; i++) marked[i] = chosen.contains(packages.get(i));
        AlertDialog.Builder d = new AlertDialog.Builder(a).setTitle("Pausar quais apps?")
                .setPositiveButton("Ativar", (dialog, w) -> {
                    Set<String> now = packages.stream().filter(chosen::contains).collect(Collectors.toSet());
                    a.tweaks.prefs.edit().putStringSet("comp_apps", now).apply();
                    start(Boost.COMPETITION, boost -> boost.competition(now, a.maxHz()));
                })
                .setNegativeButton("Cancelar", null);
        if (packages.isEmpty()) {
            d.setMessage("Nenhum app para pausar. O modo ainda limpa a RAM, fixa o Hz no máximo e liga o Não perturbe.");
        } else {
            d.setMultiChoiceItems(apps.values().toArray(new String[0]), marked, (dialog, i, on) -> {
                if (on) chosen.add(packages.get(i));
                else chosen.remove(packages.get(i));
            });
        }
        d.show();
    }

    private void extreme() {
        if (!a.ready()) return;
        boolean[] on = new boolean[ITEMS.length];
        for (int i = 0; i < on.length; i++) on[i] = a.tweaks.prefs.getBoolean("extreme_" + i, DEFAULTS[i]);
        new AlertDialog.Builder(a).setTitle("Modo Extremo: o que ligar?")
                .setMultiChoiceItems(ITEMS, on, (d, i, value) -> on[i] = value)
                .setPositiveButton("Continuar", (d, w) -> {
                    android.content.SharedPreferences.Editor e = a.tweaks.prefs.edit();
                    for (int i = 0; i < on.length; i++) e.putBoolean("extreme_" + i, on[i]);
                    e.apply();
                    confirm(on);
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void confirm(boolean[] on) {
        new AlertDialog.Builder(a).setTitle("Atenção")
                .setMessage("Os apps pausados não mandam notificação nem tocam alarme até você descongelar. "
                        + "A tela fica borrada em 480p.\n\nPara voltar: abra o Nexora e toque em Descongelar "
                        + "(precisa do Shizuku). Não desinstale o Nexora com o modo ligado.\n\n"
                        + "Se o Android avisar que a localização foi desligada, toque em Fechar.\n\n"
                        + "Pode não dar ganho nenhum. Use o Laboratório da Luli para medir.")
                .setPositiveButton("Ligar", (d, w) -> start(Boost.EXTREME, boost -> boost.extreme(on, a.maxHz())))
                .setNegativeButton("Cancelar", null).show();
    }

    private interface Work {
        boolean run(Boost boost);
    }

    private void start(String name, Work work) {
        if (!a.ready()) return;
        Boost boost = new Boost(a);
        a.job(() -> work.run(boost), ok -> {
            a.rebuildHere();
            if (!ok) {
                a.alert(name, "Não consegui desfazer o modo anterior, então não liguei este. Toque em Voltar tudo.");
                return;
            }
            Set<String> refused = new java.util.LinkedHashSet<>(boost.refused());
            a.alert(name + " ligado", (boost.frozen() > 0 ? boost.frozen() + " app(s) pausado(s). " : "")
                    + (refused.isEmpty() ? "Agora é só abrir o jogo."
                    : "O celular não deixou mexer em: " + String.join(", ", refused) + "."));
        });
    }
}
