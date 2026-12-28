package com.neh.nexora;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Leituras do aparelho. O que não dá para ler volta como -1. */
final class Monitor {
    private final Context context;
    private long lastTotal, lastIdle;

    Monitor(Context c) {
        context = c;
    }

    float batteryTemp() {
        Intent i = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i == null ? -1 : i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -10) / 10f;
    }

    /** 0 (normal) a 6 (desligando), informado pelo Android. */
    int thermalStatus() {
        return context.getSystemService(PowerManager.class).getCurrentThermalStatus();
    }

    static String thermalName(int status) {
        String[] names = {"normal", "leve", "moderado", "severo", "crítico", "emergência", "desligando"};
        return status >= 0 && status < names.length ? names[status] : "indisponível";
    }

    /** Quanto falta para o limite térmico severo: 1.0 = no limite. Nem todo aparelho informa. */
    float headroom() {
        float h = context.getSystemService(PowerManager.class).getThermalHeadroom(10);
        return Float.isNaN(h) ? -1 : h;
    }

    ActivityManager.MemoryInfo memory() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        context.getSystemService(ActivityManager.class).getMemoryInfo(m);
        return m;
    }

    /** Uso total de CPU desde a chamada anterior (%). Só com Shizuku. */
    int cpuUsage() {
        if (!Shell.allowed()) return -1;
        Shell.Result r = Shell.run("head -n 1 /proc/stat");
        String[] p = r.out.trim().split("\\s+");
        if (!r.ok() || p.length < 8 || !p[0].equals("cpu")) return -1;
        long total = 0;
        for (int i = 1; i < 8; i++) total += Long.parseLong(p[i]);
        long idle = Long.parseLong(p[4]) + Long.parseLong(p[5]);
        long dt = total - lastTotal, di = idle - lastIdle;
        boolean first = lastTotal == 0;
        lastTotal = total;
        lastIdle = idle;
        return first || dt <= 0 ? -1 : (int) Math.round(100.0 * (dt - di) / dt);
    }

    /** Frequência do núcleo mais rápido agora (MHz). */
    static int cpuMhz() {
        int best = -1;
        for (int i = 0; i < Runtime.getRuntime().availableProcessors(); i++) {
            try (BufferedReader r = new BufferedReader(new FileReader(
                    "/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq"))) {
                best = Math.max(best, Integer.parseInt(r.readLine().trim()) / 1000);
            } catch (Exception ignored) {
            }
        }
        return best > 0 ? best : -1;
    }

    /** Sensores de temperatura do sistema (só com Shizuku). */
    static String sensors() {
        if (!Shell.allowed()) return "";
        Shell.Result r = Shell.run("dumpsys thermalservice");
        if (!r.ok()) return "";
        int from = r.out.indexOf("Current temperatures from HAL");
        String text = from < 0 ? r.out : r.out.substring(from);
        int to = text.indexOf("Current cooling devices");
        if (to > 0) text = text.substring(0, to);
        Matcher m = Pattern.compile("Temperature\\{mValue=([-0-9.]+), mType=\\d+, mName=([^,}]+)").matcher(text);
        StringBuilder out = new StringBuilder();
        for (int n = 0; m.find() && n < 12; n++) out.append(m.group(2)).append(": ").append(m.group(1)).append(" °C\n");
        return out.toString().trim();
    }
}
