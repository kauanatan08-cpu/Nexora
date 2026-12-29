package com.neh.nexora;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Todos os comandos que mexem no celular ficam aqui. Os métodos devem rodar fora da thread da interface. */
final class Tweaks {
    static final String FORTNITE = "com.epicgames.fortnite";
    private static final String GMS = "com.google.android.gms";

    final SharedPreferences prefs;
    private final StringBuilder log = new StringBuilder();
    /** O último jogo recusou o modo performance e recebeu os ajustes personalizados. */
    boolean performanceRefused;

    Tweaks(Context c) {
        prefs = c.getSharedPreferences("nexora", Context.MODE_PRIVATE);
    }

    void clearReport() {
        log.setLength(0);
    }

    String report() {
        return log.toString().trim();
    }

    private Shell.Result sh(String command) {
        Shell.Result r = Shell.run(command);
        log.append("$ ").append(command).append('\n');
        if (!r.out.isEmpty()) log.append(r.out).append('\n');
        if (!r.ok()) log.append("(falhou: código ").append(r.code).append(")\n");
        return r;
    }

    /** Guarda o valor de antes, só na primeira vez. */
    private void remember(String key, String command) {
        if (prefs.contains(key)) return;
        String original = beforeBoost(command);
        if (original != null) {
            prefs.edit().putString(key, original).apply();
            return;
        }
        Shell.Result r = sh(command);
        if (r.ok()) prefs.edit().putString(key, r.out.trim()).apply();
    }

    /** Se um modo ligado já mudou este valor, devolve o que ele era antes do modo; senão null. */
    private String beforeBoost(String command) {
        if (!command.startsWith("settings get ")) return null;
        String name = command.substring("settings get ".length());
        String undo = prefs.getString("boost_undo", "");
        if (name.equals("global zen_mode")) return undo.contains("cmd notification set_dnd off") ? "0" : null;
        if (undo.contains("settings delete " + name + "\"")) return "null";
        String found = match(undo, "settings put " + Pattern.quote(name) + " ([0-9.]+)\"");
        return found.isEmpty() ? null : found;
    }

    private static String match(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : "";
    }

    /** Tamanho físico da tela: {menor lado, maior lado}, ou null. */
    private int[] physicalSize() {
        String s = match(sh("wm size").out, "Physical size: (\\d+x\\d+)");
        if (s.isEmpty()) return null;
        String[] p = s.split("x");
        return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])};
    }

    /** width = 0 mantém a resolução original; dpi = 0 calcula sozinho. */
    boolean applyScreen(int width, int dpi) {
        remember("old_size", "wm size | grep Override | cut -d: -f2 | tr -d ' '");
        remember("old_density", "wm density | grep Override | cut -d: -f2 | tr -d ' '");
        int[] phys = physicalSize();
        String density = match(sh("wm density").out, "Physical density: (\\d+)");
        if (phys == null || density.isEmpty()) return false;

        int w = width > 0 && width < phys[0] ? width : phys[0];
        boolean ok;
        if (w == phys[0]) {
            ok = sh("wm size reset").ok();
        } else {
            int h = Math.round(phys[1] * (w / (float) phys[0]) / 2f) * 2;
            ok = sh("wm size " + w + "x" + h).ok();
        }
        if (dpi == 0 && w == phys[0]) return sh("wm density reset").ok() && ok;
        int target = dpi > 0 ? dpi : Math.round(Integer.parseInt(density) * (w / (float) phys[0]));
        // Trava de segurança: a tela continua com 300 a 600 dp de largura.
        target = Math.max(w * 160 / 600, Math.min(w * 160 / 300, target));
        return sh("wm density " + target).ok() && ok;
    }

    /** percent = 100 desliga o downscale; fps = 0 não limita. */
    boolean applyGame(int percent, int fps, boolean androidPerformance) {
        return applyGame(FORTNITE, percent, fps, androidPerformance);
    }

    /** Perfil de outro jogo da biblioteca. Sem nada escolhido, desfaz o que este app tinha aplicado. */
    boolean applyProfile(String pkg, int percent, int fps, boolean androidPerformance) {
        if (!pkg.matches("[A-Za-z0-9_.]+")) return false;
        performanceRefused = false;
        java.util.Set<String> touched = new java.util.HashSet<>(prefs.getStringSet("touched", new java.util.HashSet<>()));
        boolean wants = percent < 100 || fps > 0 || androidPerformance;
        if (!wants && !touched.contains(pkg)) return true;
        if (!wants) {
            touched.remove(pkg);
            prefs.edit().putStringSet("touched", touched).apply();
            sh("am force-stop " + pkg);
            return resetGame(pkg);
        }
        touched.add(pkg);
        prefs.edit().putStringSet("touched", touched).apply();
        return applyGame(pkg, percent, fps, androidPerformance);
    }

    private boolean resetGame(String pkg) {
        Shell.Result r = sh("cmd game reset " + pkg);
        // Jogo desinstalado: não há o que desfazer.
        return accepted(r) || r.out.contains("is not found")
                || accepted(sh("cmd game downscale disable " + pkg));
    }

    private boolean applyGame(String pkg, int percent, int fps, boolean androidPerformance) {
        String scale = percent >= 100 ? "disable" : String.format(Locale.US, "%.2f", percent / 100f);
        sh("am force-stop " + pkg);
        sh("cmd game reset " + pkg);
        performanceRefused = false;
        if (androidPerformance) {
            // Modo do próprio Android: o fabricante/jogo decide o que muda.
            boolean ok = accepted(sh("cmd game mode performance " + pkg));
            sh("cmd game list-modes " + pkg);
            if (ok) return true;
            // Muitos jogos não têm esse modo: segue com os ajustes personalizados.
            performanceRefused = true;
            if (percent >= 100 && fps == 0) return true;
        }
        String fpsArg = fps > 0 ? " --fps " + fps : "";
        // Android 14 ou mais novo.
        if (accepted(sh("cmd game mode custom " + pkg))) {
            boolean ok = accepted(sh("cmd game set --downscale " + scale + fpsArg + " " + pkg));
            sh("cmd game list-configs " + pkg);
            return ok;
        }
        // Android 13: os ajustes ficam dentro do modo "performance".
        if (accepted(sh("cmd game set --mode performance --downscale " + scale + fpsArg + " " + pkg))) {
            return accepted(sh("cmd game mode performance " + pkg));
        }
        // Android 12: só existe a resolução interna, sem limite de FPS.
        return accepted(sh("cmd game downscale " + scale + " " + pkg)) && fps == 0;
    }

    /** O "cmd game" nem sempre devolve código de erro, então também olha o texto. */
    private static boolean accepted(Shell.Result r) {
        String out = r.out.toLowerCase(Locale.ROOT);
        return r.ok() && !out.contains("error") && !out.contains("exception") && !out.contains("invalid")
                && !out.contains("unknown command") && !out.contains("not supported");
    }

    /**
     * Aplica ou desfaz cada extra conforme a chave ligada nas preferências.
     * Devolve false se o celular recusar algum.
     */
    boolean applyExtras() {
        boolean ok = fixedPerformance(prefs.getBoolean("fixed", false));
        ok &= dim(prefs.getBoolean("dim", false));
        ok &= doNotDisturb(prefs.getBoolean("dnd", false));
        ok &= noScans(prefs.getBoolean("scans", false));
        ok &= noAnimations(prefs.getBoolean("anim", false));
        ok &= prefs.getBoolean("nosaver", false)
                ? putSetting("global", "low_power", "0") : restoreSetting("global", "low_power");
        if (prefs.getBoolean("aot", false)) {
            ok &= sh("cmd package compile -m speed -f " + FORTNITE).out.contains("Success");
        }
        return ok;
    }

    private boolean fixedPerformance(boolean on) {
        if (!on && !prefs.getBoolean("fixed_on", false)) return true;
        boolean ok = sh("cmd power set-fixed-performance-mode-enabled " + on).ok();
        if (ok) prefs.edit().putBoolean("fixed_on", on).apply();
        return ok;
    }

    private boolean dim(boolean on) {
        if (!on) {
            return restoreSetting("system", "screen_brightness")
                    & restoreSetting("system", "screen_brightness_mode");
        }
        boolean ok = putSetting("system", "screen_brightness_mode", "0");
        remember("old_screen_brightness", "settings get system screen_brightness");
        String old = prefs.getString("old_screen_brightness", "");
        // Metade do brilho que estava antes (sempre a partir do original).
        if (!old.matches("\\d+")) return false;
        return sh("settings put system screen_brightness " + Math.max(8, Integer.parseInt(old) / 2)).ok() && ok;
    }

    private boolean doNotDisturb(boolean on) {
        if (on) {
            remember("old_zen", "settings get global zen_mode");
            return sh("cmd notification set_dnd priority").ok();
        }
        String old = prefs.getString("old_zen", null);
        if (old == null) return true;
        String mode = old.equals("1") ? "priority" : old.equals("2") ? "none" : old.equals("3") ? "alarms" : "off";
        boolean ok = sh("cmd notification set_dnd " + mode).ok();
        if (ok) prefs.edit().remove("old_zen").apply();
        return ok;
    }

    private boolean noScans(boolean on) {
        String[] keys = {"wifi_scan_always_enabled", "ble_scan_always_enabled"};
        boolean ok = true;
        for (String k : keys) ok &= on ? putSetting("global", k, "0") : restoreSetting("global", k);
        return ok;
    }

    private boolean noAnimations(boolean on) {
        String[] keys = {"window_animation_scale", "transition_animation_scale", "animator_duration_scale"};
        boolean ok = true;
        for (String k : keys) ok &= on ? putSetting("global", k, "0") : restoreSetting("global", k);
        return ok;
    }

    /** Fecha à força os apps instalados por você, menos os essenciais. */
    void deepClean(java.util.Set<String> keep) {
        String keyboard = sh("settings get secure default_input_method").out.split("/")[0].trim();
        String access = sh("settings get secure enabled_accessibility_services").out;
        Shell.Result list = sh("pm list packages -3");
        if (!list.ok()) return;
        for (String line : list.out.split("\n")) {
            String name = line.replace("package:", "").trim();
            if (!name.matches("[A-Za-z0-9_.]+") || keep.contains(name) || name.equals(keyboard)
                    || access.contains(name + "/")) continue;
            Shell.run("am force-stop " + name);
        }
    }

    /**
     * Desliga a depuração por Wi-Fi e por USB. O Shizuku costuma parar junto, por isso é um comando só
     * e o resultado é conferido por quem chama, direto nas configurações.
     */
    void debugOff() {
        sh("settings put global adb_wifi_enabled 0; settings put global adb_enabled 0");
    }

    boolean allowOverlay(String pkg) {
        return sh("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow").ok();
    }

    void cleanRam() {
        sh("am kill-all");
    }

    boolean maxRefresh(boolean on, float max) {
        if (!on) return restoreSetting("system", "min_refresh_rate") & restoreSetting("system", "peak_refresh_rate");
        String v = String.format(Locale.US, "%.1f", max);
        return putSetting("system", "min_refresh_rate", v) & putSetting("system", "peak_refresh_rate", v);
    }

    boolean noBlur(boolean on) {
        return on ? putSetting("global", "disable_window_blur", "1") : restoreSetting("global", "disable_window_blur");
    }

    boolean disableGms(boolean on) {
        return sh(on ? "pm disable-user --user 0 " + GMS : "pm enable " + GMS).ok();
    }

    private boolean putSetting(String space, String key, String value) {
        remember("old_" + key, "settings get " + space + " " + key);
        return sh("settings put " + space + " " + key + " " + value).ok();
    }

    private boolean restoreSetting(String space, String key) {
        String old = prefs.getString("old_" + key, null);
        if (old == null) return true;
        boolean ok = old.equals("null") || !old.matches("[0-9.]+")
                ? sh("settings delete " + space + " " + key).ok()
                : sh("settings put " + space + " " + key + " " + old).ok();
        if (ok) prefs.edit().remove("old_" + key).apply();
        return ok;
    }

    boolean restoreAll() {
        String size = prefs.getString("old_size", "");
        String density = prefs.getString("old_density", "");
        boolean ok = sh(size.matches("\\d+x\\d+") ? "wm size " + size : "wm size reset").ok();
        ok &= sh(density.matches("\\d+") ? "wm density " + density : "wm density reset").ok();
        ok &= resetGame(FORTNITE);
        for (String pkg : prefs.getStringSet("touched", new java.util.HashSet<>())) ok &= resetGame(pkg);
        ok &= restoreSetting("system", "min_refresh_rate");
        ok &= restoreSetting("system", "peak_refresh_rate");
        ok &= restoreSetting("global", "disable_window_blur");
        ok &= fixedPerformance(false);
        ok &= dim(false);
        ok &= doNotDisturb(false);
        ok &= noScans(false);
        ok &= noAnimations(false);
        ok &= restoreSetting("global", "low_power");
        if (prefs.getBoolean("gms", false)) ok &= disableGms(false);
        if (ok) {
            prefs.edit().remove("old_size").remove("old_density").remove("touched")
                    .putBoolean("gms", false).putBoolean("hz", false).putBoolean("blur", false).apply();
        }
        return ok;
    }
}
