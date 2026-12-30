package com.neh.nexora;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.nfc.NfcAdapter;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Modos Competição e Extremo. Antes de cada mudança, o comando que desfaz é gravado no aparelho;
 * assim dá para voltar tudo mesmo se o app fechar no meio. Os métodos que usam o Shizuku rodam fora da
 * thread da interface.
 */
final class Boost {
    static final String COMPETITION = "Modo Competição", EXTREME = "Modo Extremo";
    private static final String UNDO = "boost_undo", MODE = "boost_mode", SCREEN = "boost_screen";
    private static final String SYNC = "@sync";
    private static final String GMS = "com.google.android.gms";

    /** Itens do Modo Extremo, na ordem da lista. */
    static final int FREEZE = 0, SMALL_SCREEN = 1, RADIOS = 2, MOBILE = 3, BUCKET = 4, NO_GMS = 5;

    private final Context c;
    private final SharedPreferences p;
    private final List<String> refused = new ArrayList<>();

    Boost(Context context) {
        c = context;
        p = context.getSharedPreferences("nexora", Context.MODE_PRIVATE);
    }

    /** Nome do modo ligado, ou "" se não houver nada para desfazer. */
    String active() {
        return undo().length() == 0 ? "" : p.getString(MODE, COMPETITION);
    }

    /** O Modo Extremo está segurando a resolução em 480p. */
    boolean screenLocked() {
        return !active().isEmpty() && p.getBoolean(SCREEN, false);
    }

    int frozen() {
        JSONArray a = undo();
        int n = 0;
        for (int i = 0; i < a.length(); i++) if (a.optString(i).startsWith("pm unsuspend")) n++;
        return n;
    }

    /** O que o celular não deixou fazer na última ativação. */
    List<String> refused() {
        return refused;
    }

    private JSONArray undo() {
        try {
            return new JSONArray(p.getString(UNDO, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** commit() e não apply(): precisa estar gravado antes de a mudança acontecer. */
    private void save(JSONArray a) {
        p.edit().putString(UNDO, a.toString()).commit();
    }

    private void change(String what, String command, String back) {
        JSONArray a = undo();
        a.put(back);
        save(a);
        if (!Shell.run(command).ok()) {
            refused.add(what);
            a.remove(a.length() - 1);
            save(a);
        }
    }

    private static String value(String command) {
        Shell.Result r = Shell.run(command);
        return r.ok() ? r.out.trim() : "";
    }

    private static boolean safe(String pkg) {
        return pkg.matches("[A-Za-z0-9_.]+");
    }

    // ------------------------------------------------------------ Quem nunca é pausado

    Set<String> protectedApps() {
        Set<String> keep = new HashSet<>();
        keep.add(c.getPackageName());
        keep.add(Tweaks.FORTNITE);
        keep.add("com.epicgames.portal");
        keep.add("moe.shizuku.privileged.api");
        keep.add(GMS);
        ResolveInfo home = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        if (home != null) keep.add(home.activityInfo.packageName);
        for (Games.Game g : Games.list(c, true)) keep.add(g.pkg);
        return keep;
    }

    /** Teclados, leitores de tela, telefone e SMS: pausar qualquer um deixaria o celular difícil de usar. */
    private Set<String> protectedWithShell() {
        Set<String> keep = protectedApps();
        String lists = value("settings get secure enabled_input_methods") + ":"
                + value("settings get secure default_input_method") + ":"
                + value("settings get secure enabled_accessibility_services");
        for (String part : lists.split("[:;]")) {
            int slash = part.indexOf('/');
            if (slash > 0) keep.add(part.substring(0, slash));
        }
        for (String role : new String[]{"DIALER", "SMS", "HOME"}) {
            for (String pkg : value("cmd role get-role-holders android.app.role." + role).split("\\s+")) {
                keep.add(pkg);
            }
        }
        return keep;
    }

    private boolean alreadySuspended(String pkg) {
        try {
            return c.getPackageManager().isPackageSuspended(pkg);
        } catch (Exception e) {
            return false;
        }
    }

    private void suspend(String pkg) {
        // Quem já estava pausado (Bem-estar digital) fica como estava.
        if (!safe(pkg) || alreadySuspended(pkg)) return;
        change(Games.name(c, pkg), "pm suspend --user 0 " + pkg, "pm unsuspend --user 0 " + pkg);
    }

    // ------------------------------------------------------------ Modos

    boolean competition(Set<String> apps) {
        if (!restore()) return false;
        refused.clear();
        p.edit().putString(MODE, COMPETITION).putBoolean(SCREEN, false).commit();
        Set<String> keep = protectedWithShell();
        for (String pkg : apps) if (!keep.contains(pkg)) suspend(pkg);
        Shell.run("am kill-all");
        setting("60 Hz", "system", "min_refresh_rate", "60.0");
        setting("60 Hz", "system", "peak_refresh_rate", "60.0");
        silence();
        setting("Busca de Wi-Fi", "global", "wifi_scan_always_enabled", "0");
        setting("Busca Bluetooth", "global", "ble_scan_always_enabled", "0");
        return true;
    }

    boolean extreme(boolean[] on) {
        if (!restore()) return false;
        refused.clear();
        p.edit().putString(MODE, EXTREME).putBoolean(SCREEN, false).commit();
        Set<String> keep = protectedWithShell();
        List<String> others = new ArrayList<>();
        for (String line : value("pm list packages -3").split("\n")) {
            String pkg = line.replace("package:", "").trim();
            // O Shizuku tem versões com outros nomes; nenhuma pode ser pausada.
            if (safe(pkg) && !keep.contains(pkg) && !pkg.startsWith("moe.shizuku") && !pkg.contains("shizuku")) {
                others.add(pkg);
            }
        }
        if (on[BUCKET]) {
            for (String pkg : others) {
                String before = value("am get-standby-bucket " + pkg);
                if (before.matches("10|20|30|40")) {
                    change("Apps de castigo", "am set-standby-bucket " + pkg + " restricted",
                            "am set-standby-bucket " + pkg + " " + before);
                }
            }
        }
        if (on[FREEZE]) for (String pkg : others) suspend(pkg);
        Shell.run("am kill-all");
        silence();
        setting("Busca de Wi-Fi", "global", "wifi_scan_always_enabled", "0");
        setting("Busca Bluetooth", "global", "ble_scan_always_enabled", "0");
        setting("60 Hz", "system", "min_refresh_rate", "60.0");
        setting("60 Hz", "system", "peak_refresh_rate", "60.0");
        if (on[RADIOS]) radios();
        if (on[MOBILE] && onWifi() && "1".equals(value("settings get global mobile_data"))) {
            change("Dados móveis", "svc data disable", "svc data enable");
        }
        if (on[NO_GMS] && value("pm list packages -e " + GMS).contains("package:" + GMS)) {
            change("Google Play Services", "pm disable-user --user 0 " + GMS, "pm enable " + GMS);
        }
        // Por último, porque redesenha a tela.
        if (on[SMALL_SCREEN]) resize(480);
        return true;
    }

    private void radios() {
        if ("true".equals(value("cmd location is-location-enabled"))) {
            change("Localização", "cmd location set-location-enabled false",
                    "cmd location set-location-enabled true");
        }
        if ("1".equals(value("settings get global bluetooth_on"))) {
            change("Bluetooth", "cmd bluetooth_manager disable", "cmd bluetooth_manager enable");
        }
        NfcAdapter nfc = NfcAdapter.getDefaultAdapter(c);
        if (nfc != null && nfc.isEnabled()) change("NFC", "svc nfc disable", "svc nfc enable");
        if (ContentResolver.getMasterSyncAutomatically()) {
            JSONArray a = undo();
            a.put(SYNC);
            save(a);
            ContentResolver.setMasterSyncAutomatically(false);
        }
    }

    private boolean onWifi() {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        return n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    private void resize(int width) {
        String physical = find(value("wm size"), "Physical size: (\\d+x\\d+)");
        String density = find(value("wm density"), "Physical density: (\\d+)");
        String before = find(value("wm size"), "Override size: (\\d+x\\d+)");
        String beforeDensity = find(value("wm density"), "Override density: (\\d+)");
        if (physical.isEmpty() || density.isEmpty()) {
            refused.add("Tela em 480p");
            return;
        }
        String[] s = physical.split("x");
        int w = Integer.parseInt(s[0]), h = Integer.parseInt(s[1]);
        if (w <= width) return;
        int height = Math.round(h * (width / (float) w) / 2f) * 2;
        int dpi = Math.round(Integer.parseInt(density) * (width / (float) w));
        p.edit().putBoolean(SCREEN, true).commit();
        change("Tela em " + width + "p", "wm size " + width + "x" + height,
                before.isEmpty() ? "wm size reset" : "wm size " + before);
        change("DPI", "wm density " + dpi,
                beforeDensity.isEmpty() ? "wm density reset" : "wm density " + beforeDensity);
    }

    private static String find(String text, String regex) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : "";
    }

    private void setting(String what, String space, String key, String target) {
        String before = value("settings get " + space + " " + key);
        if (before.equals(target)) return;
        String back = before.matches("[0-9.]+") ? "settings put " + space + " " + key + " " + before
                : "settings delete " + space + " " + key;
        change(what, "settings put " + space + " " + key + " " + target, back);
    }

    private void silence() {
        String before = value("settings get global zen_mode");
        if (!before.equals("0")) return;
        change("Não perturbe", "cmd notification set_dnd priority", "cmd notification set_dnd off");
    }

    /** Um ajuste pedido à Luli. Entra na mesma lista de desfazer dos modos. */
    boolean luli(String id) {
        refused.clear();
        if (active().isEmpty()) p.edit().putString(MODE, "Ajustes da Luli").putBoolean(SCREEN, false).commit();
        if (Brain.HZ60.equals(id)) {
            setting("60 Hz", "system", "min_refresh_rate", "60.0");
            setting("60 Hz", "system", "peak_refresh_rate", "60.0");
        } else if (Brain.DIM.equals(id)) {
            String now = value("settings get system screen_brightness");
            setting("Brilho", "system", "screen_brightness_mode", "0");
            if (now.matches("\\d+")) {
                setting("Brilho", "system", "screen_brightness",
                        String.valueOf(Math.max(8, Integer.parseInt(now) / 2)));
            }
        } else if (Brain.DND.equals(id)) {
            silence();
        } else if (Brain.R720.equals(id)) {
            resize(720);
        } else if (Brain.R600.equals(id)) {
            resize(600);
        } else if (Brain.R540.equals(id)) {
            resize(540);
        } else {
            return false;
        }
        return refused.isEmpty();
    }

    // ------------------------------------------------------------ Voltar

    /** Desfaz na ordem contrária. O que falhar continua na lista para tentar de novo. */
    boolean restore() {
        JSONArray a = undo();
        for (int i = a.length() - 1; i >= 0; i--) {
            String command = a.optString(i);
            boolean done;
            if (SYNC.equals(command)) {
                ContentResolver.setMasterSyncAutomatically(true);
                done = true;
            } else {
                Shell.Result r = Shell.run(command);
                String out = r.out.toLowerCase(java.util.Locale.ROOT);
                // App desinstalado: não há o que desfazer.
                done = r.ok() || out.contains("unknown package") || out.contains("not found");
            }
            if (done) {
                a.remove(i);
                save(a);
            }
        }
        if (a.length() > 0) return false;
        p.edit().remove(UNDO).remove(MODE).remove(SCREEN).commit();
        return true;
    }
}
