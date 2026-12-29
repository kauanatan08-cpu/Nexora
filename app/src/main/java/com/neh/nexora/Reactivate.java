package com.neh.nexora;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.provider.Settings;

/**
 * Religa a depuração e pede para o Shizuku iniciar (comando do Shizuku do thedjchi, veja em "View intents").
 * A senha é digitada pela pessoa e fica só no aparelho.
 */
final class Reactivate {
    static final String TOKEN = "shizuku_token";
    private static final String SHIZUKU = "moe.shizuku.privileged.api";
    private static final String SECURE = "android.permission.WRITE_SECURE_SETTINGS";

    static boolean permitted(Context c) {
        return c.checkSelfPermission(SECURE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Uma vez só, enquanto o Shizuku está ligado. Rodar fora da thread da interface. */
    static void grant(Context c) {
        if (!permitted(c) && Shell.allowed()) Shell.run("pm grant " + c.getPackageName() + " " + SECURE);
    }

    private static boolean wifi(Context c) {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        return n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    /** Devolve a mensagem do que aconteceu. Demora alguns segundos; rodar fora da thread da interface. */
    static String run(Context c, String token) {
        if (Shell.running()) return "O Shizuku já está ligado.";
        if (!wifi(c)) return "Ligue o Wi-Fi: a depuração sem fio só funciona com ele.";
        try {
            Settings.Global.putInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 1);
            Settings.Global.putInt(c.getContentResolver(), "adb_wifi_enabled", 1);
        } catch (SecurityException e) {
            return "O Android não deixou ligar a depuração. Ligue o Shizuku manualmente uma vez e tente de novo.";
        }
        SystemClock.sleep(2500);
        c.sendBroadcast(new Intent(SHIZUKU + ".START").setPackage(SHIZUKU).putExtra("auth", token)
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES));
        for (int i = 0; i < 50; i++) {
            if (Shell.running()) return "Shizuku ligado.";
            SystemClock.sleep(500);
        }
        return "Liguei a depuração, mas o Shizuku não respondeu. Confira a senha em Ajustes, se é o Shizuku do "
                + "thedjchi e se o Android pediu para permitir a rede Wi-Fi. Você também pode abrir o Shizuku e "
                + "tocar em Começar.";
    }
}
