package com.neh.nexora;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Uma partida gravada. Fica num arquivo JSON dentro do app. */
final class Session {
    String pkg = "", profile = "", method = "";
    long start, seconds;
    double fps, p50, p90, p99, stability;
    int frames, stutters, maxThermal, minRamMb = -1, limit;
    int dropsHeat, dropsRam, dropsOther;
    float maxTemp;
    /** Bateria no começo e no fim (%), -1 sem leitura; ping médio em ms, 0 sem leitura. */
    int batteryStart = -1, batteryEnd = -1, ping;
    boolean charged;
    final List<Integer> series = new ArrayList<>(); // FPS a cada segundo
    File file;

    /** 1% mais lento, em FPS. */
    double low1() {
        return p99 > 0 ? 1000 / p99 : 0;
    }

    String when() {
        return new SimpleDateFormat("dd/MM HH:mm", new Locale("pt", "BR")).format(new Date(start));
    }

    String duration() {
        return seconds < 60 ? seconds + " s" : (seconds / 60) + " min";
    }

    /** "5% (80% → 75%)", ou null se não deu para medir. */
    String batteryUsed() {
        if (batteryStart < 0 || batteryEnd < 0 || charged || batteryEnd > batteryStart) return null;
        return (batteryStart - batteryEnd) + "% (" + batteryStart + "% → " + batteryEnd + "%)";
    }

    String headline() {
        String f = fps > 0 ? Math.round(fps) + " FPS" : "sem FPS";
        return when() + " · " + duration() + " · " + f;
    }

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "sessions");
        d.mkdirs();
        return d;
    }

    void save(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("pkg", pkg).put("profile", profile).put("method", method).put("start", start)
                    .put("seconds", seconds).put("fps", fps).put("p50", p50).put("p90", p90).put("p99", p99)
                    .put("stability", stability).put("frames", frames).put("stutters", stutters)
                    .put("maxThermal", maxThermal).put("minRamMb", minRamMb).put("limit", limit)
                    .put("dropsHeat", dropsHeat).put("dropsRam", dropsRam).put("dropsOther", dropsOther)
                    .put("maxTemp", maxTemp).put("series", new JSONArray(series))
                    .put("batteryStart", batteryStart).put("batteryEnd", batteryEnd).put("ping", ping)
                    .put("charged", charged);
            File f = new File(dir(c), start + ".json");
            Files.write(f.toPath(), o.toString().getBytes(StandardCharsets.UTF_8));
            // Guarda só as 60 mais recentes.
            File[] all = dir(c).listFiles();
            if (all != null && all.length > 60) {
                Arrays.sort(all);
                for (int i = 0; i < all.length - 60; i++) all[i].delete();
            }
        } catch (Exception ignored) {
        }
    }

    private static Session read(File f) {
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            Session s = new Session();
            s.file = f;
            s.pkg = o.getString("pkg");
            s.profile = o.optString("profile");
            s.method = o.optString("method");
            s.start = o.getLong("start");
            s.seconds = o.optLong("seconds");
            s.fps = o.optDouble("fps");
            s.p50 = o.optDouble("p50");
            s.p90 = o.optDouble("p90");
            s.p99 = o.optDouble("p99");
            s.stability = o.optDouble("stability");
            s.batteryStart = o.optInt("batteryStart", -1);
            s.batteryEnd = o.optInt("batteryEnd", -1);
            s.ping = o.optInt("ping");
            s.charged = o.optBoolean("charged");
            s.frames = o.optInt("frames");
            s.stutters = o.optInt("stutters");
            s.maxThermal = o.optInt("maxThermal");
            s.minRamMb = o.optInt("minRamMb", -1);
            s.limit = o.optInt("limit");
            s.dropsHeat = o.optInt("dropsHeat");
            s.dropsRam = o.optInt("dropsRam");
            s.dropsOther = o.optInt("dropsOther");
            s.maxTemp = (float) o.optDouble("maxTemp");
            JSONArray a = o.optJSONArray("series");
            for (int i = 0; a != null && i < a.length(); i++) s.series.add(a.getInt(i));
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    /** Partidas do jogo, da mais nova para a mais antiga. */
    static List<Session> list(Context c, String pkg) {
        List<Session> out = new ArrayList<>();
        File[] all = dir(c).listFiles();
        if (all == null) return out;
        Arrays.sort(all);
        for (int i = all.length - 1; i >= 0; i--) {
            Session s = read(all[i]);
            if (s != null && s.pkg.equals(pkg)) out.add(s);
        }
        return out;
    }
}
